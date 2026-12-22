/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.orders;

import org.junit.jupiter.api.Test;

import net.minecraft.nbt.NBTTagCompound;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class OrderBookTest {

    private final UUID owner = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();
    private final OrderBook book = new OrderBook("test");

    private OrderBook reload(OrderBook source) {
        OrderBook restored = new OrderBook("test");
        restored.readFromNBT(source.writeToNBT(new NBTTagCompound()).copy());
        return restored;
    }

    @Test
    void offlineCompletionSurvivesRestartAndIsIdempotent() {
        book.submit("job", owner, "A", new NBTTagCompound(), 4000000000L);
        OrderBook restored = reload(book);
        assertThat(restored.finish("job", true)).isEqualTo(owner);
        assertThat(restored.finish("job", true)).isNull();
        OrderBook saved = reload(restored);
        var pins = saved.recent(owner, "A");
        assertThat(pins.tagCount()).isEqualTo(1);
        assertThat(pins.getCompoundTagAt(0).getLong("amount")).isEqualTo(4000000000L);
        assertThat(saved.recent(owner, "B").isEmpty()).isTrue();
        assertThat(saved.recent(other, "A").isEmpty()).isTrue();
    }

    @Test
    void cancellationAndSeenAreScoped() {
        for (String id : new String[] { "A", "B", "cancel" }) {
            book.submit(id, owner, id, new NBTTagCompound(), 1);
            book.finish(id, !id.equals("cancel"));
        }
        assertThat(book.finish("cancel", true)).isNull();
        assertThat(book.recent(owner, "cancel").isEmpty()).isTrue();
        book.recent(owner, "A").getCompoundTagAt(0).setBoolean("seen", true);
        var restored = reload(book);
        restored.opened(owner, "B");
        assertThat(restored.recent(owner, "A").tagCount()).isEqualTo(1);
        restored.opened(owner, "A");
        assertThat(restored.recent(owner, "A").isEmpty()).isTrue();
        assertThat(restored.recent(owner, "B").tagCount()).isEqualTo(1);
    }

    @Test
    void historyLimitAndSequenceSurviveReload() {
        for (int i = 0; i <= OrderBook.LIMIT; i++) {
            book.submit("job" + i, owner, "A", new NBTTagCompound(), i + 1);
            book.finish("job" + i, true);
        }
        var list = book.recent(owner, "A");
        assertThat(list.tagCount()).isEqualTo(OrderBook.LIMIT);
        assertThat(list.getCompoundTagAt(0).getLong("amount")).isEqualTo(2);
        var restored = reload(book);
        restored.submit("new", owner, "B", new NBTTagCompound(), 1);
        restored.finish("new", true);
        assertThat(restored.recent(owner, "B").getCompoundTagAt(0).getLong("pinId")).isEqualTo(OrderBook.LIMIT + 2);
    }

}
