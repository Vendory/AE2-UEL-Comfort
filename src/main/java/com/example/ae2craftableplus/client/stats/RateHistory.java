/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.client.stats;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/** Sparse sliding window. A steady item costs one baseline, regardless of the number of samples. */
public final class RateHistory<K> {

    private final Map<K, Series> series = new HashMap<>();
    private final ArrayDeque<Sample<K>> samples = new ArrayDeque<>();
    private final int window;

    private long sequence;

    public RateHistory(int window) {
        if (window < 1) {
            throw new IllegalArgumentException("Invalid rate window");
        }
        this.window = window;
    }

    public void clear() {
        series.clear();
        samples.clear();
    }

    public boolean similar(Map<K, Long> stock) {
        if (stock.isEmpty()) {
            return false;
        }
        int common = 0;
        int exact = 0;
        for (var entry : stock.entrySet()) {
            Series prior = series.get(entry.getKey());
            if (prior == null || !prior.present) {
                continue;
            }
            common++;
            if (prior.current == entry.getValue()) {
                exact++;
            }
        }
        return common * 5L >= stock.size() * 4L && exact * 2L >= common;
    }

    public void reconcile(Map<K, Long> stock, long time) {
        Map<K, Long> changes = new HashMap<>();
        for (var entry : series.entrySet()) {
            if (entry.getValue().present && !stock.containsKey(entry.getKey())) {
                update(entry.getKey(), null, time, changes);
            }
        }
        stock.forEach((key, value) -> update(key, value, time, changes));
        append(time, changes);
    }

    /**
     * null means absent. A craftable item at zero is still present.
     *
     * @param updates changed counts by item key
     * @param time sample time in milliseconds
     */
    public void sample(Map<K, Long> updates, long time) {
        Map<K, Long> changes = new HashMap<>();
        updates.forEach((key, value) -> update(key, value, time, changes));
        append(time, changes);
    }

    private void update(K key, Long value, long time, Map<K, Long> changes) {
        Series previous = series.get(key);
        if (previous == null) {
            if (value != null) {
                series.put(key, new Series(time, value));
            }
        } else if (value == null ? previous.present : !previous.present || previous.current != value) {
            previous.present = value != null;
            if (value == null) {
                previous.removedAt = sequence;
            }
            previous.current = value == null ? 0 : value;
            changes.put(key, value);
        }
    }

    private void append(long time, Map<K, Long> changes) {
        long oldest = sequence++ - window;
        samples.addLast(new Sample<>(time, changes));
        if (samples.size() <= window + 1) {
            return;
        }
        samples.removeFirst();
        Sample<K> start = samples.getFirst();
        start.changes.forEach((key, value) -> {
            Series s = series.get(key);
            if (value == null && !s.present && s.removedAt == oldest) {
                series.remove(key);
            } else {
                s.base = value == null ? 0 : value;
            }
        });
    }

    public Reading read(K key) {
        Series s = series.get(key);
        if (s == null || samples.isEmpty()) {
            return null;
        }
        long start = Math.max(s.firstTime, samples.getFirst().time);
        return new Reading((s.present ? s.current : 0) - s.base, samples.getLast().time - start);
    }

    public record Reading(long delta, long elapsed) { }

    private record Sample<K>(long time, Map<K, Long> changes) { }

    private static final class Series {

        long firstTime;
        long base;
        long current;
        long removedAt;
        boolean present;

        Series(long time, long value) {
            firstTime = time;
            base = current = value;
            present = true;
        }

    }

}
