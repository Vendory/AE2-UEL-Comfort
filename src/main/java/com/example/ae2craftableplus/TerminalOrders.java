/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.storage.channels.IItemStorageChannel;
import appeng.api.storage.data.IAEItemStack;
import appeng.container.AEBaseContainer;
import appeng.container.implementations.ContainerCraftConfirm;
import appeng.helpers.WirelessTerminalGuiObject;
import appeng.util.Platform;
import com.example.ae2craftableplus.compat.MixinFeature;
import com.example.ae2craftableplus.orders.OrderBook;
import com.example.ae2craftableplus.orders.OrderNetwork;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.items.wrapper.InvWrapper;

/** Связь между заказами AE2 и панелью текущей МЭ-сети. */
@Mod.EventBusSubscriber(modid = CraftablePlus.MODID)
public final class TerminalOrders {

    static final int LIMIT = OrderBook.LIMIT;

    private TerminalOrders() { }

    public static void submitted(ContainerCraftConfirm screen, ICraftingLink link, IAEItemStack output) {
        if (!(screen.getInventoryPlayer().player instanceof EntityPlayerMP owner) ||
            link == null ||
            !link.isStandalone() ||
            output == null ||
            output.getStackSize() <= 0) {
            return;
        }
        String network = OrderNetwork.of(screen.getTarget());
        if (network == null) {
            return;
        }
        ItemStack icon = output.asItemStackRepresentation().copy();
        if (icon.isEmpty()) {
            return;
        }
        icon.setCount(1);
        OrderBook.get(owner.getServer())
            .submit(link.getCraftingID(), owner.getUniqueID(), network, icon.writeToNBT(new NBTTagCompound()),
                output.getStackSize()
            );
    }

    public static void finish(ICraftingLink link, boolean completed) {
        if (!link.isStandalone()) {
            return;
        }
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null) {
            return;
        }
        String id = link.getCraftingID();
        if (!server.isCallingFromMinecraftThread()) {
            server.addScheduledTask(() -> finish(server, id, completed));
            return;
        }
        finish(server, id, completed);
    }

    private static void finish(MinecraftServer server, String id, boolean completed) {
        OrderBook book = OrderBook.get(server);
        var owner = book.finish(id, completed);
        if (owner == null) {
            return;
        }
        EntityPlayerMP player = server.getPlayerList().getPlayerByUUID(owner);
        if (player == null) {
            return;
        }
        String network = networkOf(player.openContainer);
        if (network != null) {
            sync(player, player.openContainer, book.recent(owner, network));
        }
    }

    @SubscribeEvent
    public static void opened(PlayerContainerEvent.Open event) {
        if (!Cfg.enabled(MixinFeature.ORDERS) || !(event.getEntityPlayer() instanceof EntityPlayerMP player)) {
            return;
        }
        String network = networkOf(event.getContainer());
        if (network == null) {
            return;
        }
        OrderBook book = OrderBook.get(player.getServer());
        book.opened(player.getUniqueID(), network);
        sync(player, event.getContainer(), book.recent(player.getUniqueID(), network));
    }

    private static String networkOf(Container c) {
        int tab = UniversalTerminalItem.tabOfContainer(c);
        if ((tab == UniversalTerminalItem.TAB_CRAFTING ||
                tab == UniversalTerminalItem.TAB_PATTERNS ||
                tab == UniversalTerminalItem.TAB_STORAGE) &&
            c instanceof AEBaseContainer terminal &&
            terminal.getTarget() instanceof WirelessTerminalGuiObject host &&
            host.getItemStack().getItem() instanceof UniversalTerminalItem) {
            return OrderNetwork.of(host);
        }
        return null;
    }

    private static void sync(EntityPlayerMP player, Container window, NBTTagList recent) {
        if (CpuSync.net != null) {
            CpuSync.net.sendTo(new PacketOrderPins(window.windowId, recent), player);
        }
    }

    static void handle(EntityPlayerMP player, int window, long[] ids, int action) {
        if (!Cfg.enabled(MixinFeature.ORDERS) || player.openContainer.windowId != window) {
            return;
        }
        String network = networkOf(player.openContainer);
        if (network == null) {
            return;
        }
        OrderBook book = OrderBook.get(player.getServer());
        NBTTagList recent = book.recent(player.getUniqueID(), network);
        for (int i = 0; i < recent.tagCount(); i++) {
            NBTTagCompound entry = recent.getCompoundTagAt(i);
            for (long id : ids) {
                if (entry.getLong("pinId") != id) {
                    continue;
                }
                entry.setBoolean("seen", true);
                book.markDirty();
                if (action != PacketPinAction.SEEN) {
                    withdraw(player, (AEBaseContainer) player.openContainer, entry, action);
                    if (entry.getLong("amount") <= 0) {
                        recent.removeTag(i);
                    }
                    sync(player, player.openContainer, recent);
                    return;
                }
                break;
            }
        }
    }

    private static void withdraw(EntityPlayerMP player, AEBaseContainer terminal, NBTTagCompound entry, int action) {
        if (!player.isEntityAlive() ||
            player.isSpectator() ||
            !terminal.isValidContainer() ||
            (action != PacketPinAction.SINGLE && !player.inventory.getItemStack().isEmpty()) ||
            !(terminal.getTarget() instanceof WirelessTerminalGuiObject host) ||
            !host.rangeCheck()) {
            return;
        }
        ItemStack item = new ItemStack(entry.getCompoundTag("item"));
        long remaining = entry.getLong("amount");
        var network = terminal.getCellInventory();
        var power = terminal.getPowerSource();
        if (item.isEmpty() || remaining <= 0 || network == null || power == null) {
            return;
        }
        var channel = AEApi.instance().storage().getStorageChannel(IItemStorageChannel.class);
        var request = channel.createStack(item);
        if (request == null) {
            return;
        }
        // Синхронизируем контейнер один раз после выдачи, а не при каждой пробной вставке.
        var inventory = new InvWrapper(player.inventory);
        var source = terminal.getActionSource();
        long before = remaining;
        long limit = Math.min(remaining, item.getMaxStackSize());
        if (action != PacketPinAction.INVENTORY) {
            ItemStack held = player.inventory.getItemStack();
            if (!held.isEmpty() &&
                (!net.minecraftforge.items.ItemHandlerHelper.canItemStacksStack(held, item) ||
                    held.getCount() >= held.getMaxStackSize())) {
                return;
            }
            if (action == PacketPinAction.HALF) {
                // Делим только то, что сейчас доступно в сети и ещё числится за заказом.
                var available = network.extractItems(request.copy().setStackSize(limit), Actionable.SIMULATE, source);
                limit = available == null ? 0 : (Math.min(limit, available.getStackSize()) + 1) / 2;
            } else if (action == PacketPinAction.SINGLE) {
                limit = 1;
            }
            IAEItemStack got = limit <= 0
                ? null
                : Platform.poweredExtraction(power, network, request.copy().setStackSize(limit), source);
            if (got == null || got.getStackSize() <= 0) {
                player.sendStatusMessage(new TextComponentTranslation("ae2craftableplus.pins.unavailable"), true);
                return;
            }
            if (held.isEmpty()) {
                player.inventory.setItemStack(got.createItemStack());
            } else {
                held.grow((int) got.getStackSize());
            }
            entry.setLong("amount", remaining - got.getStackSize());
            player.connection.sendPacket(new net.minecraft.network.play.server.SPacketSetSlot(-1, -1,
                player.inventory.getItemStack()
            ));
            return;
        }
        // Сначала дополняем неполные стаки, затем занимаем пустые слоты. Предмет и лимит берём с сервера.
        outer:
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < player.inventory.mainInventory.size() && before - remaining < limit; i++) {
                if (inventory.getStackInSlot(i).isEmpty() != (pass == 1)) {
                    continue;
                }
                ItemStack probe = item.copy();
                probe.setCount((int) (limit - (before - remaining)));
                int room = probe.getCount() - inventory.insertItem(i, probe, true).getCount();
                if (room <= 0) {
                    continue;
                }
                IAEItemStack got = Platform.poweredExtraction(power, network, request.copy().setStackSize(room), source
                );
                if (got == null || got.getStackSize() <= 0) {
                    break outer;
                }
                ItemStack rest = inventory.insertItem(i, got.createItemStack(), false);
                remaining -= got.getStackSize() - rest.getCount();
                if (!rest.isEmpty()) {
                    var left = network.injectItems(got.copy().setStackSize(rest.getCount()), Actionable.MODULATE, source
                    );
                    if (left != null && left.getStackSize() > 0) {
                        player.entityDropItem(left.createItemStack(), 0.0F);
                        remaining -= left.getStackSize();
                    }
                }
                entry.setLong("amount", remaining);
            }
        }
        if (before == remaining) {
            player.sendStatusMessage(new TextComponentTranslation("ae2craftableplus.pins.unavailable"), true);
        } else {
            player.inventory.markDirty();
            terminal.detectAndSendChanges();
        }
    }

}
