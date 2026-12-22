/*
 * Copyright (c) 2026 CleanroomMC contributors
 * SPDX-License-Identifier: LGPL-3.0-only
 */
package com.example.ae2craftableplus.client.layout;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

/** Draw multiple regions of one 256x256 AE2 GUI texture with a single submission. */
final class TextureBatch implements AutoCloseable {

    private final Tessellator tessellator = Tessellator.getInstance();
    private final BufferBuilder buffer = tessellator.getBuffer();

    TextureBatch(ResourceLocation texture) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
    }

    void region(int x, int y, int u, int v, int width, int height) {
        vertex(x, y + height, u, v + height);
        vertex(x + width, y + height, u + width, v + height);
        vertex(x + width, y, u + width, v);
        vertex(x, y, u, v);
    }

    private void vertex(int x, int y, int u, int v) {
        buffer.pos(x, y, 0).tex(u / 256.0, v / 256.0).endVertex();
    }

    @Override
    public void close() {
        tessellator.draw();
    }

}
