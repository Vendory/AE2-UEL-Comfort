/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.compat;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HeiAccessTest {

    @Test
    void cachesInheritedAndUnrelatedMembersSeparately() {
        Child first = new Child();
        Other second = new Other();
        assertThat(HeiAccess.call(first, "open")).isNull();
        assertThat(HeiAccess.field(first, "value")).isEqualTo(3);
        assertThat(HeiAccess.call(second, "open")).isEqualTo("different");
        assertThat(HeiAccess.field(second, "value")).isEqualTo("different");
        assertThat(HeiAccess.call(first, "open")).isNull();
        assertThat(HeiAccess.field(first, "value")).isEqualTo(4);
    }

    @Test
    void distinguishesMissingMethodFromSuccessfulVoidCall() {
        assertThat(HeiAccess.call(new Base(), "absent")).isSameAs(HeiAccess.NO_METHOD);
        assertThat(HeiAccess.call(new Base(), "open")).isNull();
    }

    private static class Base {

        private int value = 2;

        private void open() {
            value++;
        }

    }

    private static final class Child extends Base { }

    private static final class Other {

        private String value = "different";

        private String open() {
            return value;
        }

    }

}
