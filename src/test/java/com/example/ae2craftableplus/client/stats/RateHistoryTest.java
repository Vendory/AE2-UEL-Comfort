/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.client.stats;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class RateHistoryTest {

    @Test
    void sparseSamplesMatchFullSnapshotsIncludingGapsAndReopens() {
        int window = 6;
        var history = new RateHistory<Integer>(window);
        var random = new Random(571);
        var live = new HashMap<Integer, Long>();
        List<Map<Integer, Long>> snapshots = new ArrayList<>();
        Map<Integer, Integer> firstSeen = new HashMap<>();
        Map<Integer, Integer> lastSeen = new HashMap<>();
        for (int tick = 0; tick < 500; tick++) {
            var changed = new HashMap<Integer, Long>();
            for (int i = 0; i < 5; i++) {
                int key = random.nextInt(12);
                Long count = random.nextBoolean() ? null : Long.valueOf(random.nextInt(2000));
                if (count == null) {
                    live.remove(key);
                } else {
                    live.put(key, count);
                }
                changed.put(key, count);
            }
            snapshots.add(Map.copyOf(live));
            if (tick % 17 == 0) {
                history.reconcile(live, tick * 1000L);
            } else {
                history.sample(changed, tick * 1000L);
            }
            for (int k = 0; k < 12; k++) {
                if (live.containsKey(k)) {
                    firstSeen.putIfAbsent(k, tick);
                    lastSeen.put(k, tick);
                }
                if (!lastSeen.containsKey(k) || tick - lastSeen.get(k) > window) {
                    firstSeen.remove(k);
                    assertThat(history.read(k)).isNull();
                    continue;
                }
                int from = Math.max(firstSeen.get(k), tick - window);
                long delta = live.getOrDefault(k, 0L) - snapshots.get(from).getOrDefault(k, 0L);
                assertThat(history.read(k))
                    .as("sample " + tick + ", key " + k)
                    .isEqualTo(new RateHistory.Reading(delta, (tick - from) * 1000L));
            }
        }
    }

    @Test
    void countsSteadyStockAndKeepsCraftableZeroDistinctFromMissing() {
        var history = new RateHistory<String>(60);
        history.reconcile(Map.of("a", 15L, "b", 0L), 0);
        for (int i = 1; i <= 85; i++) {
            history.sample(Map.of(), i * 1000L);
        }
        assertThat(history.read("b")).isEqualTo(new RateHistory.Reading(0, 60_000));
        assertThat(history.similar(Map.of("a", 15L, "b", 0L))).isTrue();
        assertThat(history.similar(Map.of("c", 1L))).isFalse();
        history.clear();
        assertThat(history.read("a")).isNull();
    }

}
