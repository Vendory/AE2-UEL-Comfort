/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import com.example.ae2craftableplus.tree.StockBudget;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

class CraftTreeTest {

    private static CraftTree.Node node(CraftTree.Result result, String key) {
        return result.nodes.stream().filter(n -> key.equals(n.key)).findFirst().orElseThrow();
    }

    @Test
    void exactAndWildcardShareOnlyUnreservedStock() {
        World w = new World();
        w.stock = new StockBudget(Map.of("wood@0", 8L, "wood@1", 2L, "wood#1@1", 99L), Map.of("wood@0", 3L));
        w.recipes.put("table",
            new CraftTree.Lookup().card(new CraftTree.Recipe("table").out("table", 1).in("wood@*", 5).in("wood@0", 4))
        );
        for (int repeat = 0; repeat < 2; repeat++) {
            var result = CraftTree.compute(Map.of("table", 1L), w, null);
            assertThat(node(result, "wood@*").need).isEqualTo(2);
            assertThat(node(result, "wood@*").fromStock).isEqualTo(3);
        }
    }

    @Test
    void missingRootDoesNotConsumeAvailableStockAgain() {
        World w = new World();
        w.stock = new StockBudget(Map.of("wood@0", 3L), Map.of());
        w.recipe("table", "wood@*");
        var result = CraftTree.compute(Map.of("table", 4L, "wood@0", 2L), w, null);
        assertThat(node(result, "wood@0").fromStock).isEqualTo(0);
        assertThat(node(result, "wood@*").need).isEqualTo(1);
    }

    @Test
    void shortestPathWinsRegardlessOfRootOrder() {
        World w = new World();
        w.recipe("long", "middle");
        w.recipe("middle", "shared");
        w.recipe("short", "shared");
        w.recipe("shared", "leaf");
        var options = new CraftTree.Options();
        options.maxDepth = 2;
        var roots = new LinkedHashMap<String, Long>();
        roots.put("long", 2L);
        roots.put("short", 3L);
        for (var order : java.util.List.of(roots, roots.reversed())) {
            var result = CraftTree.compute(order, w, options);
            assertThat(node(result, "shared").depth).isEqualTo(1);
            assertThat(node(result, "leaf").need).isEqualTo(5);
        }
    }

    @Test
    void cyclesAreCutBeforeSummingDemand() {
        World w = new World();
        w.recipe("a", "b");
        w.recipe("b", "a");
        var result = CraftTree.compute(Map.of("a", 3L), w, null);
        assertThat(result.cycles.size()).isEqualTo(1);
        assertThat(node(result, "b").need).isEqualTo(3);
        assertThat(result.complete()).isTrue();
    }

    @Test
    void cursorCanYieldAndResumeWithoutRepeatingCompletedLookups() {
        World w = new World() {

            @Override
            public Supplier<CraftTree.Lookup> begin(String key) {
                int[] calls = { 0 };
                return () -> ++calls[0] == 3 ? new CraftTree.Lookup() : null;
            }

        };
        w.recipe("a", "b");
        var job = new CraftTreeJob(Map.of("a", 1L), w);
        CraftTree.Result result = null;
        for (int i = 0; i < 10 && result == null; i++) {
            result = job.tick();
        }
        assertThat(result).isNotNull();
        assertThat(result.complete()).isTrue();
        assertThat(node(result, "b").stop).isEqualTo(CraftTree.NO_RECIPE);
        assertThat(job.truncated).isFalse();
    }

    private static class World implements CraftTreeJob.Source {

        final Map<String, CraftTree.Lookup> recipes = new HashMap<>();

        StockBudget stock = new StockBudget(Map.of(), Map.of());

        void recipe(String result, String input) {
            recipes.put(result, new CraftTree.Lookup().card(new CraftTree.Recipe(result).out(result, 1).in(input, 1)));
        }

        public long available(String key) {
            return stock.available(key);
        }

        public boolean craftable(String key) {
            return false;
        }

        public CraftTree.Choice choice(String key) {
            var lookup = recipes.get(key);
            return lookup == null ? null : CraftTree.choose(key, lookup);
        }

        public String name(String key) {
            return key;
        }

        public Supplier<CraftTree.Lookup> begin(String key) {
            return CraftTree.Lookup::new;
        }

        public void resolved(String key, CraftTree.Lookup result) {
            recipes.put(key, result);
        }

    }

}
