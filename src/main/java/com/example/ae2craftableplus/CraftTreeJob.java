/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.function.Supplier;

/** Cooperative client-thread solver. Each step reads at most one HEI category or wrapper. */
final class CraftTreeJob {

    private static final long SLICE_NS = 4_000_000L;
    private static final long TOTAL_NS = 1_500_000_000L;

    private final Map<String, Long> roots;
    private final Source source;
    private final ArrayDeque<String> pending = new ArrayDeque<>();

    boolean truncated;
    private Supplier<CraftTree.Lookup> cursor;
    private CraftTree.Result result;
    private long spent;

    CraftTreeJob(Map<String, Long> roots, Source source) {
        this.roots = roots;
        this.source = source;
    }

    CraftTree.Result tick() {
        long start = System.nanoTime();
        try {
            do {
                if (spent + (System.nanoTime() - start) >= TOTAL_NS && result != null) {
                    truncated = true;
                    return CraftTree.compute(roots, source, null);
                }
                if (pending.isEmpty()) {
                    result = CraftTree.compute(roots, source, null);
                    if (result.complete()) {
                        return result;
                    }
                    pending.addAll(result.pending);
                } else {
                    step();
                }
            } while (System.nanoTime() - start < SLICE_NS);
            return null;
        } finally {
            spent += System.nanoTime() - start;
        }
    }

    private void step() {
        String key = pending.element();
        CraftTree.Lookup found;
        try {
            if (cursor == null) {
                cursor = source.begin(key);
                return;
            }
            found = cursor.get();
        } catch (RuntimeException | LinkageError error) {
            found = CraftTree.Lookup.failed(error.toString());
        }
        if (found != null) {
            source.resolved(pending.remove(), found);
            cursor = null;
        }
    }

    interface Source extends CraftTree.World {

        Supplier<CraftTree.Lookup> begin(String key);

        void resolved(String key, CraftTree.Lookup result);

    }

}
