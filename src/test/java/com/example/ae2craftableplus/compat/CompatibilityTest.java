/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.compat;

import org.junit.jupiter.api.Test;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CompatibilityTest {

    @Test
    void optionalGroupsStayTogetherAndNeverDisableGridIsolation() {
        for (String name : List.of("TerminalGridMixin", "GridTitleMixin", "PinScrollMixin")) {
            assertThat(MixinFeature.forMixin("mixin.orders." + name)).isEqualTo(MixinFeature.LAYOUT);
        }
        for (String name : List.of("OrderSubmitMixin", "OrderFinishMixin")) {
            assertThat(MixinFeature.forMixin("mixin.orders." + name)).isEqualTo(MixinFeature.ORDERS);
        }
        assertThat(MixinFeature.forMixin("mixin.grid.CraftingGridMixin")).isNull();
        assertThat(MixinFeature.forMixin("mixin.restock.WindowClickMixin")).isNull();
        assertThat(MixinFeature.forMixin("mixin.restock.PatternShiftMixin")).isNull();
    }

    private List<MethodInsnNode> calls(String type, String... names) throws Exception {
        ClassNode node = new ClassNode();
        try (var stream = getClass().getResourceAsStream("/appeng/" + type + ".class")) {
            assertThat(stream).isNotNull();
            new ClassReader(stream).accept(node, ClassReader.SKIP_DEBUG);
        }
        var method = node.methods.stream().filter(m -> List.of(names).contains(m.name)).findFirst().orElseThrow();
        List<MethodInsnNode> calls = new ArrayList<>();
        for (var instruction : method.instructions) {
            if (instruction instanceof MethodInsnNode call) {
                calls.add(call);
            }
        }
        return calls;
    }

    @Test
    void patternCounterTargetsOnlyTheDisplayStackSection() throws Exception {
        var calls = calls("client/gui/AEBaseGui", "drawSlot", "func_146977_a");
        var anchor = calls.stream()
            .filter(c -> c.owner.equals("appeng/container/slot/AppEngSlot") && c.name.equals("getDisplayStack"))
            .findFirst()
            .orElseThrow();
        assertThat(calls.stream()
                .skip(calls.indexOf(anchor) + 1L)
                .filter(c -> c.owner.equals("appeng/client/render/StackSizeRenderer") &&
                    c.name.equals("renderStackSize"))
                .count()
        ).isEqualTo(1);
    }

    @Test
    void ae2HasDedicatedScrollAndOrderCalls() throws Exception {
        assertThat(calls("client/gui/implementations/GuiMEMonitorable", "setScrollBar")
                .stream()
                .filter(c -> c.owner.equals("appeng/client/gui/widgets/GuiScrollbar") &&
                    c.name.equals("setRange") &&
                    c.desc.equals("(III)V"))
                .count()
        ).isEqualTo(1);
        assertThat(calls("container/implementations/ContainerCraftConfirm", "startJob")
                .stream()
                .filter(c -> c.owner.equals("appeng/api/networking/crafting/ICraftingGrid") &&
                    c.name.equals("submitJob") &&
                    c.desc.endsWith(")Lappeng/api/networking/crafting/ICraftingLink;"))
                .count()
        ).isEqualTo(1);
    }

}
