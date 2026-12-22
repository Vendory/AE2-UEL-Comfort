/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus;

import com.example.ae2craftableplus.tree.StockBudget;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Дерево закладок под списком «недостающего» окна подтверждения крафта: чего ещё не хватает под каждым
 * недостающим предметом. Чистая логика без Minecraft: ключи предметов непрозрачны, рецепты это количества по
 * ключам, остатки ME, паттерны и рецепты приходят через {@link World}. Перенос BookmarkTree из клиента 1.7.10.
 *
 * <p>Правила:
 * <ul>
 *   <li>недостающий предмет, который сеть не умеет крафтить, раскрывается по рецепту:
 *       crafts = ceil(need / output), каждый вход × crafts;</li>
 *   <li>остаток ME после плана тратится один раз на всё дерево: потребность всех родителей суммируется до
 *       раскрытия предмета (топологический порядок), общий вход не считается и не округляется дважды;</li>
 *   <li>вход, который сеть крафтит (есть паттерн), не раскрывается и в закладки не идёт;</li>
 *   <li>рецептов несколько: в закладки кладётся сам предмет («выбрать рецепт»); рецептов нет: так же,
 *       без раскрытия;</li>
 *   <li>циклы режутся, глубина и число позиций ограничены.</li>
 * </ul>
 * Рецепт, который мир ещё не нашёл ({@link World#choice} вернул null), остаётся в {@link Result#pending}:
 * вызывающий ищет его и считает заново.
 *
 * <p>Отличие от оригинала: в 1.7.10 недостающие предметы плана уже были штатными закладками, и корень
 * докладывался только если дерево требовало больше. В UEL штатных закладок нет, поэтому корень кладётся всегда,
 * с количеством не меньше нехватки плана.
 */
final class CraftTree {

    /** Как предмет идёт дальше: раскрывается по рецепту или почему останавливается. */
    static final String EXPAND = "expand";
    static final String CHOOSE = "choose";
    static final String SKIP = "skip";
    static final String NO_RECIPE = "no-recipe";
    static final String UNREADABLE = "unreadable";
    static final String FAILED = "lookup-failed";
    static final String STOP_DEPTH = "depth";
    static final String STOP_LIMIT = "limit";

    private CraftTree() { }

    static Choice choose(String key, Lookup l) {
        if (l.stop != null) {
            return new Choice(SKIP, null, l.stop, 0);
        }
        if (l.error != null) {
            return new Choice(FAILED, null, l.error, 0);
        }
        List<Recipe> actual = new ArrayList<Recipe>();
        Set<Recipe.Signature> seen = new HashSet<>();
        String skipped = null;
        for (Recipe c : l.cards) {
            if (c == null) {
                continue;
            }
            if (c.skip != null) {
                if (skipped == null) {
                    skipped = c.skip;
                }
                continue;
            }
            if (c.unreadable) {
                actual.add(c);
                continue;
            }
            if (c.output(key) <= 0) {
                continue;
            }
            if (c.in.containsKey(key)) {
                if (skipped == null) {
                    skipped = "рецепт требует сам предмет";
                }
                continue;
            }
            if (seen.add(c.signature())) {
                actual.add(c);
            }
        }
        if (actual.size() == 1) {
            Recipe c = actual.get(0);
            return c.unreadable
                ? new Choice(UNREADABLE, null, "рецепт не читается: " + c.label, 1)
                : new Choice(EXPAND, c, c.label, 1);
        }
        if (actual.size() > 1) {
            return new Choice(CHOOSE, null, "рецептов " + actual.size(), actual.size());
        }
        if (skipped != null) {
            return new Choice(SKIP, null, skipped, 0);
        }
        return new Choice(NO_RECIPE, null, "рецепта нет", 0);
    }

    /**
     * Дерево под {@code roots} (ключ и нехватка по плану, в порядке плана).
     */
    static Result compute(Map<String, Long> roots, World w, Options o) {
        if (o == null) {
            o = new Options();
        }
        Result r = new Result();
        Map<String, Node> nodes = new LinkedHashMap<String, Node>();
        Set<String> rootKeys = new HashSet<String>();
        for (Map.Entry<String, Long> e : roots.entrySet()) {
            if (e.getKey() != null && e.getValue() != null && e.getValue().longValue() > 0) {
                rootKeys.add(e.getKey());
            }
        }
        // Seed all roots before expanding so a longer path cannot hide a shorter one.
        ArrayDeque<Node> queue = new ArrayDeque<>();
        for (String key : roots.keySet()) {
            if (!rootKeys.contains(key)) {
                continue;
            }
            Node node = new Node(key, 0);
            nodes.put(key, node);
            queue.add(node);
        }
        int visited = 0;
        while (!queue.isEmpty()) {
            Node n = queue.remove();
            if (++visited > o.maxNodes) {
                n.limitCut = true;
                continue;
            }
            if (!rootKeys.contains(n.key) && w.craftable(n.key)) {
                n.me = true;
                continue;
            }
            n.choice = w.choice(n.key);
            if (n.choice == null) {
                n.unknown = true;
                continue;
            }
            if (!EXPAND.equals(n.choice.kind)) {
                continue;
            }
            if (n.depth >= o.maxDepth) {
                n.depthCut = true;
                continue;
            }
            for (var input : n.choice.recipe.in.entrySet()) {
                String child = input.getKey();
                if (!nodes.containsKey(child)) {
                    Node next = new Node(child, n.depth + 1);
                    nodes.put(child, next);
                    queue.add(next);
                }
                n.edges.put(child, input.getValue());
            }
        }
        Set<String> seen = new HashSet<>();
        Set<String> path = new HashSet<>();
        for (Node node : nodes.values()) {
            cutCycles(node, nodes, seen, path, r);
        }

        // 2. Количества, родители раньше детей: порядок Кана по обрезанному графу.
        Map<String, Long> demand = new HashMap<String, Long>();
        for (Map.Entry<String, Long> e : roots.entrySet()) {
            if (!rootKeys.contains(e.getKey())) {
                continue;
            }
            r.roots++;
            Node n = nodes.get(e.getKey());
            n.root = true;
            n.rootMissing = sat(n.rootMissing + e.getValue().longValue());
            demand.put(e.getKey(), sat(get(demand, e.getKey()) + e.getValue().longValue()));
        }
        var usage = new StockBudget.Usage();
        for (Node n : topological(nodes)) {
            long d = get(demand, n.key);
            if (d <= 0) {
                continue;
            }
            n.demand = d;
            n.fromStock = usage.take(n.key, d - n.rootMissing, w.available(n.key));
            n.need = d - n.fromStock;
            if (n.need <= 0) {
                continue;
            }
            r.nodes.add(n);
            if (n.me) {
                r.me++;
                continue;
            }
            n.bookmark = true;
            if (!n.root) {
                r.tree++;
            }
            if (n.limitCut) {
                n.stop = STOP_LIMIT;
                n.stopReason = "слишком большое дерево";
                continue;
            }
            if (n.unknown) {
                r.pending.add(n.key);
                continue;
            }
            Choice c = n.choice;
            if (!EXPAND.equals(c.kind)) {
                n.stop = c.kind;
                n.stopReason = c.reason;
                if (CHOOSE.equals(c.kind)) {
                    r.choose++;
                }
                continue;
            }
            if (n.depthCut) {
                n.stop = STOP_DEPTH;
                n.stopReason = "глубина больше " + o.maxDepth;
                continue;
            }
            n.crafts = ceilDiv(n.need, c.recipe.output(n.key));
            for (Map.Entry<String, Long> e : n.edges.entrySet()) {
                demand.put(e.getKey(), sat(get(demand, e.getKey()) + mul(n.crafts, e.getValue().longValue())));
                Node child = nodes.get(e.getKey());
                if (child != null && child.parent == null) {
                    child.parent = n.key;
                }
            }
        }
        return r;
    }

    private static void cutCycles(Node node, Map<String, Node> nodes, Set<String> seen, Set<String> path, Result result
    ) {
        if (!seen.add(node.key)) {
            return;
        }
        path.add(node.key);
        var children = node.edges.keySet().iterator();
        while (children.hasNext()) {
            String child = children.next();
            if (path.contains(child)) {
                children.remove();
                result.cycles.add(new String[] { node.key, child });
            } else {
                cutCycles(nodes.get(child), nodes, seen, path, result);
            }
        }
        path.remove(node.key);
    }

    /** Родители раньше детей; среди готовых порядок, в котором предметы найдены. */
    private static List<Node> topological(Map<String, Node> nodes) {
        Map<String, Integer> indegree = new HashMap<String, Integer>();
        for (Node n : nodes.values()) {
            for (String child : n.edges.keySet()) {
                Integer was = indegree.get(child);
                indegree.put(child, was == null ? 1 : was.intValue() + 1);
            }
        }
        java.util.ArrayDeque<Node> ready = new java.util.ArrayDeque<Node>();
        for (Node n : nodes.values()) {
            if (!indegree.containsKey(n.key)) {
                ready.add(n);
            }
        }
        List<Node> order = new ArrayList<Node>(nodes.size());
        while (!ready.isEmpty()) {
            Node n = ready.poll();
            order.add(n);
            for (String child : n.edges.keySet()) {
                int left = indegree.get(child).intValue() - 1;
                indegree.put(child, left);
                Node c = nodes.get(child);
                if (left == 0 && c != null) {
                    ready.add(c);
                }
            }
        }
        // Wildcard leaves can use only stock left after all exact consumers.
        order.sort(java.util.Comparator.comparing(n -> n.edges.isEmpty() && n.key.endsWith("@*")));
        return order;
    }

    private static long get(Map<String, Long> m, String key) {
        Long v = m.get(key);
        return v == null ? 0 : v.longValue();
    }

    static long ceilDiv(long need, long per) {
        if (per <= 0) {
            return need;
        }
        return need / per + (need % per == 0 ? 0 : 1);
    }

    static long mul(long a, long b) {
        if (a <= 0 || b <= 0) {
            return 0;
        }
        return a > Long.MAX_VALUE / b ? Long.MAX_VALUE : a * b;
    }

    static long sat(long v) {
        return v < 0 ? Long.MAX_VALUE : v;
    }

    interface World {

        /** Остаток в сети после плана (от нуля). */
        long available(String key);

        /** Сеть крафтит предмет (есть паттерн). */
        boolean craftable(String key);

        /** null: ещё не искали. */
        Choice choice(String key);

        String name(String key);

    }

    /** Один рецепт: количества по ключам с обеих сторон. */
    static final class Recipe {

        final String label;
        final Map<String, Long> in = new LinkedHashMap<String, Long>();
        final Map<String, Long> out = new LinkedHashMap<String, Long>();

        /** Почему рецепт не считается; null: настоящий рецепт. */
        String skip;
        /** Карточку не удалось прочитать: её можно выбрать вручную, но раскрыть нельзя. */
        boolean unreadable;

        Recipe(String label) {
            this.label = label == null ? "" : label;
        }

        static Recipe unreadable(String label) {
            Recipe r = new Recipe(label);
            r.unreadable = true;
            return r;
        }

        private static void add(Map<String, Long> side, String key, long amount) {
            if (key == null || amount <= 0) {
                return;
            }
            Long was = side.get(key);
            side.put(key, sat(amount + (was == null ? 0 : was.longValue())));
        }

        Recipe in(String key, long amount) {
            add(in, key, amount);
            return this;
        }

        Recipe out(String key, long amount) {
            add(out, key, amount);
            return this;
        }

        Recipe skip(String why) {
            skip = why;
            return this;
        }

        long output(String key) {
            Long n = out.get(key);
            return n == null ? 0 : n.longValue();
        }

        Signature signature() {
            return new Signature(in, out);
        }

        /** Одни и те же входы и выходы: один рецепт, показанный на нескольких карточках (машины, типы). */
        record Signature(Map<String, Long> inputs, Map<String, Long> outputs) { }

    }

    /** Что мир знает о том, как делается предмет. */
    static final class Lookup {

        final List<Recipe> cards = new ArrayList<Recipe>();

        /** Никогда не раскрывается, решил мир (жидкость, «любой вариант»). */
        String stop;
        /** Поиск не удался или оставлен. */
        String error;

        static Lookup stop(String why) {
            Lookup l = new Lookup();
            l.stop = why;
            return l;
        }

        static Lookup failed(String why) {
            Lookup l = new Lookup();
            l.error = why;
            return l;
        }

        Lookup card(Recipe r) {
            cards.add(r);
            return this;
        }

    }

    static final class Options {

        int maxDepth = 12;
        int maxNodes = 300;

    }

    /** Рецепт предмета по правилам или причина остановки. */
    static final class Choice {

        final String kind;
        final String reason;
        final Recipe recipe;
        final int recipes;

        Choice(String kind, Recipe recipe, String reason, int recipes) {
            this.kind = kind;
            this.recipe = recipe;
            this.reason = reason == null ? "" : reason;
            this.recipes = recipes;
        }

    }

    /** Один предмет дерева. */
    static final class Node {

        final String key;
        final int depth;
        final Map<String, Long> edges = new LinkedHashMap<String, Long>();

        String parent;
        boolean root;
        long rootMissing;
        /** Потребность всех родителей, взятая со склада, и остаток, который надо добыть. */
        long demand;
        long fromStock;
        long need;
        Choice choice;
        long crafts;
        /** Почему не раскрыт (вид выбора или STOP_DEPTH/STOP_LIMIT); null: раскрыт. */
        String stop;
        String stopReason;
        /** Сеть его крафтит: в закладки не идёт. */
        boolean me;
        /** Идёт в закладки. */
        boolean bookmark;
        boolean unknown;
        boolean depthCut;
        boolean limitCut;

        Node(String key, int depth) {
            this.key = key;
            this.depth = depth;
        }

    }

    static final class Result {

        /** Предметы с потребностью, родители раньше детей. */
        final List<Node> nodes = new ArrayList<Node>();
        final List<String[]> cycles = new ArrayList<String[]>();
        final Set<String> pending = new LinkedHashSet<String>();

        /** Недостающие плана, позиции по дереву, «выбрать рецепт», позиции, которые крафтит сеть. */
        int roots;
        int tree;
        int choose;
        int me;

        boolean complete() {
            return pending.isEmpty();
        }

        List<Node> bookmarks() {
            List<Node> out = new ArrayList<Node>();
            for (Node n : nodes) {
                if (n.bookmark) {
                    out.add(n);
                }
            }
            return out;
        }

    }

}
