package dev.rptag.relic.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.rptag.relic.Constellations;
import dev.rptag.relic.Rune;
import dev.rptag.relic.RuneResearchPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Pesquisa da runa: um céu escuro com estrelas cintilantes. O contorno da constelação aparece
 * bem fraquinho; clique nas estrelas dela na ordem do contorno (constelações fechadas terminam
 * voltando à primeira). Clicar numa estrela errada recomeça. O servidor confere a sequência.
 */
public final class ConstellationScreen extends Screen {
    private final Rune rune;
    private final float[][] pts;
    private final boolean closed;
    private final List<float[]> decoys = new ArrayList<>();
    private final List<Integer> chain = new ArrayList<>();
    private int tick, flash, doneAt = -1, lastClick;

    public ConstellationScreen(Rune rune) {
        super(Component.translatable("screen.rune.research", Component.translatable(rune.key())));
        this.rune = rune;
        this.pts = Constellations.POINTS[rune.ordinal()];
        this.closed = Constellations.CLOSED[rune.ordinal()];
        Random rnd = new Random(rune.ordinal() * 7919L + 13);
        int guard = 0;
        while (decoys.size() < 34 && guard++ < 2500) {
            float x = 0.02f + rnd.nextFloat() * 0.96f, y = 0.02f + rnd.nextFloat() * 0.96f;
            if (tooClose(x, y)) continue;
            decoys.add(new float[]{x, y, rnd.nextFloat() * 6.28f});
        }
    }

    private boolean tooClose(float x, float y) {
        for (float[] p : pts) if (Math.hypot(p[0] - x, p[1] - y) < 0.10) return true;
        int n = closed ? pts.length : pts.length - 1;
        for (int i = 0; i < n; i++) {
            float[] a = pts[i], b = pts[(i + 1) % pts.length];
            if (segDist(x, y, a[0], a[1], b[0], b[1]) < 0.05f) return true;
        }
        for (float[] d : decoys) if (Math.hypot(d[0] - x, d[1] - y) < 0.065) return true;
        return false;
    }

    private static float segDist(float px, float py, float ax, float ay, float bx, float by) {
        float vx = bx - ax, vy = by - ay, l = vx * vx + vy * vy;
        float t = l == 0 ? 0 : Mth.clamp(((px - ax) * vx + (py - ay) * vy) / l, 0f, 1f);
        return (float) Math.hypot(px - (ax + t * vx), py - (ay + t * vy));
    }

    private int side() { return (int) (Math.min(width, height) * 0.70f); }
    private float sx(float x) { return (width - side()) / 2f + x * side(); }
    private float sy(float y) { return (height - side()) / 2f + y * side() + 8; }

    @Override public boolean isPauseScreen() { return false; }

    private static int argb(float a, float[] c) {
        return ((int) (Mth.clamp(a, 0f, 1f) * 255) << 24) | ((int) (c[0] * 255) << 16) | ((int) (c[1] * 255) << 8) | (int) (c[2] * 255);
    }

    @Override
    public void tick() {
        tick++;
        if (flash > 0) flash--;
        if (doneAt >= 0 && tick - doneAt > 42) onClose();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fillGradient(0, 0, width, height, 0xFF03050C, 0xFF0B122C);
        float t = tick + pt;
        float[] c = rune.col;

        // Nebulosa suave central com a cor da runa
        int cx0 = width / 2, cy0 = height / 2 + 8;
        int nebR = (int) (side() * 0.55f);
        g.fill(cx0 - nebR, cy0 - nebR, cx0 + nebR, cy0 + nebR, argb(0.04f, c));
        g.fill(cx0 - nebR / 2, cy0 - nebR / 2, cx0 + nebR / 2, cy0 + nebR / 2, argb(0.05f, c));

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        // contorno fantasma
        int n = closed ? pts.length : pts.length - 1;
        for (int i = 0; i < n; i++) {
            float[] a = pts[i], b = pts[(i + 1) % pts.length];
            line(g, sx(a[0]), sy(a[1]), sx(b[0]), sy(b[1]), doneAt >= 0 ? 3.2f : 1.3f, argb(doneAt >= 0 ? 0.92f : 0.16f, c));
        }
        // ligações feitas
        for (int i = 1; i < chain.size(); i++) {
            float[] a = pts[chain.get(i - 1)], b = pts[chain.get(i)];
            line(g, sx(a[0]), sy(a[1]), sx(b[0]), sy(b[1]), 5.5f, argb(0.28f, c));
            line(g, sx(a[0]), sy(a[1]), sx(b[0]), sy(b[1]), 1.9f, argb(1f, new float[]{1f, 0.97f, 0.85f}));
        }
        if (!chain.isEmpty() && doneAt < 0) {
            float[] a = pts[chain.get(chain.size() - 1)];
            line(g, sx(a[0]), sy(a[1]), mx, my, 1.3f, argb(0.50f, c));
        }
        RenderSystem.disableBlend();

        // estrelas de fundo (falsas)
        for (int i = 0; i < decoys.size(); i++) {
            float[] d = decoys.get(i);
            float a = 0.30f + 0.28f * Mth.sin(t * 0.08f + d[2] * 3f);
            star(g, sx(d[0]), sy(d[1]), 2, new float[]{0.8f, 0.85f, 1f}, a);
        }

        // estrelas da constelação
        int next = chain.isEmpty() ? 0 : (chain.size() < pts.length ? chain.size() : 0);
        boolean hint = (chain.isEmpty() && tick > 25) || (tick - lastClick > 110 && doneAt < 0);
        for (int i = 0; i < pts.length; i++) {
            float x = sx(pts[i][0]), y = sy(pts[i][1]);
            boolean lit = chain.contains(i) || doneAt >= 0;
            boolean hov = Math.hypot(mx - x, my - y) < 13 && doneAt < 0;
            float a = lit ? 1f : (hov ? 0.98f : 0.62f + 0.28f * Mth.sin(t * 0.08f + i));
            star(g, x, y, lit ? 5 : (hov ? 4 : 3), lit ? c : new float[]{0.92f, 0.95f, 1f}, a);
            if ((hint && i == next) || (i == 0 && chain.isEmpty() && doneAt < 0)) {
                star(g, x, y, 6 + (int) (2 * Mth.sin(t * 0.2f)), c, 0.55f);
            }
        }
        if (flash > 0) g.fill(0, 0, width, height, ((int) (flash * 5) << 24) | 0xAA0000);

        g.drawCenteredString(font, Component.translatable(rune.key() + ".title"), width / 2, 12, argb(1f, c) | 0xFF000000);
        g.drawCenteredString(font, Component.translatable("screen.rune.research.hint"), width / 2, 26, 0xBBBBBB);
        g.drawCenteredString(font, Component.translatable(rune.key() + ".quote"), width / 2, height - 32, 0x777788);
        int total = pts.length + (closed ? 1 : 0);
        g.drawCenteredString(font, Component.literal("✦ " + chain.size() + " / " + total + " ✦"), width / 2, height - 18, 0xFFE9A0);
        if (doneAt >= 0) g.drawCenteredString(font, Component.translatable("msg.rune.done"), width / 2, height / 2, 0xFFFFEE);
    }

    private void star(GuiGraphics g, float x, float y, int r, float[] c, float a) {
        int cx = Math.round(x), cy = Math.round(y);
        g.fill(cx - r - 2, cy - r - 2, cx + r + 3, cy + r + 3, argb(a * 0.10f, c));
        g.fill(cx - r, cy - r, cx + r + 1, cy + r + 1, argb(a * 0.22f, c));
        g.fill(cx - r - 3, cy, cx + r + 4, cy + 1, argb(a * 0.8f, c));
        g.fill(cx, cy - r - 3, cx + 1, cy + r + 4, argb(a * 0.8f, c));
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, argb(a, new float[]{1f, 1f, 1f}));
    }

    private static void line(GuiGraphics g, float x0, float y0, float x1, float y1, float w, int argb) {
        float dx = x1 - x0, dy = y1 - y0, len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 0.5f) return;
        float nx = -dy / len * w * 0.5f, ny = dx / len * w * 0.5f;
        Matrix4f m = g.pose().last().pose();
        int a = argb >>> 24 & 255, r = argb >> 16 & 255, gr = argb >> 8 & 255, b = argb & 255;
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        bb.addVertex(m, x0 + nx, y0 + ny, 0).setColor(r, gr, b, a);
        bb.addVertex(m, x0 - nx, y0 - ny, 0).setColor(r, gr, b, a);
        bb.addVertex(m, x1 - nx, y1 - ny, 0).setColor(r, gr, b, a);
        bb.addVertex(m, x1 + nx, y1 + ny, 0).setColor(r, gr, b, a);
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0 || doneAt >= 0) return super.mouseClicked(mx, my, button);
        int hit = -1;
        for (int i = 0; i < pts.length; i++) if (Math.hypot(mx - sx(pts[i][0]), my - sy(pts[i][1])) < 14) { hit = i; break; }
        boolean decoy = false;
        if (hit < 0) for (float[] d : decoys) if (Math.hypot(mx - sx(d[0]), my - sy(d[1])) < 9) { decoy = true; break; }
        if (hit < 0 && !decoy) return true;
        lastClick = tick;
        int expected = chain.size() < pts.length ? chain.size() : 0;
        if (hit >= 0 && !chain.isEmpty() && chain.size() <= pts.length && hit == chain.get(chain.size() - 1)) return true;
        if (hit == expected && (chain.size() < pts.length || closed)) {
            chain.add(hit);
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f + 0.07f * chain.size()));
            int total = pts.length + (closed ? 1 : 0);
            if (chain.size() >= total) {
                doneAt = tick;
                PacketDistributor.sendToServer(new RuneResearchPayload(rune.ordinal(), new ArrayList<>(chain)));
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.4f));
            }
        } else {
            chain.clear();
            flash = 10;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS.value(), 0.6f));
        }
        return true;
    }
}
