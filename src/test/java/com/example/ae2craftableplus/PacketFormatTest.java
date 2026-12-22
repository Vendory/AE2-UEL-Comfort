/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PacketFormatTest {

    private static void roundTrip(IMessage original, IMessage copy, ByteBuf expected) {
        ByteBuf buffer = Unpooled.buffer();
        try {
            original.toBytes(buffer);
            assertThat(buffer).isEqualTo(expected);
            copy.fromBytes(buffer);
            assertThat(buffer.isReadable()).isFalse();
            buffer.clear();
            copy.toBytes(buffer);
            assertThat(buffer).isEqualTo(expected);
        } finally {
            buffer.release();
            expected.release();
        }
    }

    @Test
    void distinguishesSimpleTabClicksAndPatternTransfers() {
        long ticket = Long.MAX_VALUE;
        roundTrip(new PacketSwitchTab(3), new PacketSwitchTab(), Unpooled.buffer().writeByte(3));
        roundTrip(new PacketSwitchTab(128, ticket), new PacketSwitchTab(),
            Unpooled.buffer().writeByte(1).writeInt(128).writeLong(ticket)
        );
        roundTrip(new PacketPatternReady(ticket, 129), new PacketPatternReady(),
            Unpooled.buffer().writeLong(ticket).writeInt(129)
        );
    }

    @Test
    void preservesOffhandLargeAmountsAndClearSentinel() {
        roundTrip(new PacketHotbarCounts(List.of(new int[] { 9, 500, 300 }, new int[] { 0, 0, 0 }),
                List.of(Long.MAX_VALUE, -1L)
            ),
            new PacketHotbarCounts(),
            Unpooled.buffer()
                .writeByte(2)
                .writeByte(9)
                .writeLong(Long.MAX_VALUE)
                .writeInt(500)
                .writeInt(300)
                .writeByte(0)
                .writeLong(-1L)
                .writeInt(0)
                .writeInt(0)
        );
    }

}
