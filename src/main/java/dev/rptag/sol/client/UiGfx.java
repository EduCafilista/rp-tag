package dev.rptag.sol.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

/** Formas 2D para as telas de aviso (polígonos, discos, anéis, fitas), com mistura normal ou aditiva (brilho). */
final class UiGfx {
    static void begin(boolean additive) {
        RenderSystem.enableBlend();
        if (additive) RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        else RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
    }

    static void end() { RenderSystem.defaultBlendFunc(); RenderSystem.disableBlend(); }

    static int argb(float a, float r, float g, float b) {
        return ((int) (Math.max(0, Math.min(1, a)) * 255) << 24) | ((int) (Math.max(0, Math.min(1, r)) * 255) << 16)
                | ((int) (Math.max(0, Math.min(1, g)) * 255) << 8) | (int) (Math.max(0, Math.min(1, b)) * 255);
    }

    private static void c(BufferBuilder bb, Matrix4f m, float x, float y, int argb) {
        bb.addVertex(m, x, y, 0).setColor(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24 & 255);
    }

    /** Polígono CONVEXO (leque a partir do primeiro ponto). xy = x0,y0,x1,y1,... */
    static void poly(Matrix4f m, float[] xy, int argb) {
        if (xy.length < 6 || (argb >>> 24) == 0) return;
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i + 1 < xy.length; i += 2) c(bb, m, xy[i], xy[i + 1], argb);
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    static void tri(Matrix4f m, float x0, float y0, float x1, float y1, float x2, float y2, int argb) {
        poly(m, new float[]{x0, y0, x1, y1, x2, y2}, argb);
    }

    static void gradDisc(Matrix4f m, float cx, float cy, float rx, float ry, int centerArgb, int edgeArgb) {
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        c(bb, m, cx, cy, centerArgb);
        for (int i = 0; i <= 36; i++) {
            double a = Math.PI * 2 * i / 36;
            c(bb, m, cx + (float) Math.cos(a) * rx, cy + (float) Math.sin(a) * ry, edgeArgb);
        }
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    static void disc(Matrix4f m, float cx, float cy, float r, int argb) { gradDisc(m, cx, cy, r, r, argb, argb); }

    static void ellipse(Matrix4f m, float cx, float cy, float rx, float ry, int argb) { gradDisc(m, cx, cy, rx, ry, argb, argb); }

    static void ring(Matrix4f m, float cx, float cy, float r0, float r1, int argb) {
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= 40; i++) {
            double a = Math.PI * 2 * i / 40;
            c(bb, m, cx + (float) Math.cos(a) * r1, cy + (float) Math.sin(a) * r1, argb);
            c(bb, m, cx + (float) Math.cos(a) * r0, cy + (float) Math.sin(a) * r0, argb);
        }
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    /** Fita ao longo de uma linha poligonal, largura por ponto. */
    static void strip(Matrix4f m, float[] xs, float[] ys, float[] ws, int argb, int tipArgb) {
        int n = xs.length;
        if (n < 2) return;
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < n; i++) {
            float dx = (i < n - 1 ? xs[i + 1] : xs[i]) - (i > 0 ? xs[i - 1] : xs[i]);
            float dy = (i < n - 1 ? ys[i + 1] : ys[i]) - (i > 0 ? ys[i - 1] : ys[i]);
            float l = (float) Math.sqrt(dx * dx + dy * dy);
            if (l < 1e-4f) { dx = 1; dy = 0; l = 1; }
            float nx = -dy / l * ws[i] * 0.5f, ny = dx / l * ws[i] * 0.5f;
            int col = tipArgb == argb ? argb : lerp(argb, tipArgb, (float) i / (n - 1));
            c(bb, m, xs[i] + nx, ys[i] + ny, col);
            c(bb, m, xs[i] - nx, ys[i] - ny, col);
        }
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    static int lerp(int a, int b, float t) {
        int aa = (int) ((a >>> 24) + ((b >>> 24) - (a >>> 24)) * t), rr = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int gg = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t), bb = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return (aa << 24) | (rr << 16) | (gg << 8) | bb;
    }

    private UiGfx() {}
}
