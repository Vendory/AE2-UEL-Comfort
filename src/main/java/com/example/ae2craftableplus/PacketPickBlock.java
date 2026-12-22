/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import appeng.api.AEApi;
import appeng.api.storage.channels.IItemStorageChannel;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import appeng.container.implementations.ContainerCraftAmount;
import appeng.core.sync.GuiBridge;
import appeng.helpers.WirelessTerminalGuiObject;
import appeng.util.Platform;
import com.example.ae2craftableplus.hotbar.RestockTransfer;
import com.example.ae2craftableplus.terminal.TerminalSelector;
import io.netty.buffer.ByteBuf;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.SPacketHeldItemChange;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

/** Клиент передаёт точку прицела. Блок, доступность сети и свободное место проверяет сервер. */
public final class PacketPickBlock implements IMessage {

    private Vec3d point;
    private boolean offer;

    public PacketPickBlock() { }

    PacketPickBlock(Vec3d point, boolean offer) {
        this.point = point;
        this.offer = offer;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        point = new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble());
        offer = buf.readBoolean();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeDouble(point.x).writeDouble(point.y).writeDouble(point.z).writeBoolean(offer);
    }

    private void pick(EntityPlayerMP p) {
        if (!p.isEntityAlive() || p.isCreative() || p.isSpectator() || p.openContainer != p.inventoryContainer) {
            return;
        }
        Vec3d eye = p.getPositionEyes(1.0F);
        double reach = p.getEntityAttribute(EntityPlayerMP.REACH_DISTANCE).getAttributeValue();
        if (!(eye.squareDistanceTo(point) <= reach * reach)) {
            return;
        }
        // Продлеваем луч чуть за грань, иначе он может закончиться ровно на границе блока.
        RayTraceResult hit = p.world.rayTraceBlocks(eye, point.add(point.subtract(eye).normalize().scale(0.01)), false,
            false, false
        );
        if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK || hit.hitVec.squareDistanceTo(point) > 0.01) {
            return;
        }
        BlockPos pos = hit.getBlockPos();
        IBlockState state = p.world.getBlockState(pos);
        ItemStack stack = state.getBlock().getPickBlock(state, hit, p.world, pos, p);
        if (!Restock.restockable(stack) || p.inventory.getSlotFor(stack) >= 0) {
            return;
        }
        var selected = TerminalSelector.find(p, false);
        if (selected == null) {
            return;
        }
        WirelessTerminalGuiObject obj = selected.host();
        IItemStorageChannel channel = AEApi.instance().storage().getStorageChannel(IItemStorageChannel.class);
        IAEItemStack request = channel.createStack(stack);
        IItemList<IAEItemStack> list = obj.getStorageList();
        IAEItemStack match = request == null || list == null ? null : list.findPrecise(request);
        if (match == null) {
            return;
        }
        if (match.getStackSize() <= 0) {
            if (offer && match.isCraftable()) {
                // Как в PacketInventoryAction AE2: окно количества, без запуска крафта.
                Platform.openGUI(p, obj.getInventorySlot(), GuiBridge.GUI_CRAFTING_AMOUNT, obj.isBaubleSlot());
                if (p.openContainer instanceof ContainerCraftAmount amount) {
                    amount.getCraftingItem().putStack(request.asItemStackRepresentation());
                    amount.setItemToCraft(request);
                    amount.detectAndSendChanges();
                }
            }
            return;
        }
        int slot = p.inventory.getFirstEmptyStack();
        if (slot < 0) {
            p.sendStatusMessage(new TextComponentTranslation("ae2craftableplus.pick.full"), true);
            return;
        }
        RestockTransfer.transfer(p, slot, stack, stack.getMaxStackSize(), obj);
        ItemStack result = p.inventory.getStackInSlot(slot);
        if (!ItemStack.areItemsEqual(stack, result) || !ItemStack.areItemStackTagsEqual(stack, result)) {
            return;
        }
        if (slot < 9) {
            p.inventory.currentItem = slot;
        } else {
            // Сначала получили блок в свободное место, теперь безопасно меняем два слота местами.
            p.inventory.pickItem(slot);
        }
        p.inventory.markDirty();
        p.inventoryContainer.detectAndSendChanges();
        p.connection.sendPacket(new SPacketHeldItemChange(p.inventory.currentItem));
        HotbarCounts.requestUpdate(p.getUniqueID());
    }

    public static final class Handler implements IMessageHandler<PacketPickBlock, IMessage> {

        @Override
        public IMessage onMessage(PacketPickBlock msg, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> msg.pick(player));
            return null;
        }

    }

}
