/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.recipes;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TransferTicketTest {

    private final TransferTicket ticket = new TransferTicket(17, 100, 4, true, "network");

    @Test
    void onlyAcceptsExpectedReplyBeforeDeadline() {
        assertThat(ticket.matches(17, 7, 7, 4, true, "network", 101)).isTrue();
        assertThat(ticket.matches(16, 7, 7, 4, true, "network", 101)).isFalse();
        assertThat(ticket.matches(17, 7, 7, 4, true, "network", 10_000_000_100L)).isFalse();
    }

    @Test
    void rejectsOtherWindowSlotBaubleAndNetwork() {
        assertThat(ticket.matches(17, 7, 8, 4, true, "network", 101)).isFalse();
        assertThat(ticket.matches(17, 7, 7, 5, true, "network", 101)).isFalse();
        assertThat(ticket.matches(17, 7, 7, 4, false, "network", 101)).isFalse();
        assertThat(ticket.matches(17, 7, 7, 4, true, "other", 101)).isFalse();
    }

}
