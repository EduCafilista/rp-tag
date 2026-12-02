package dev.rptag.sol.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import java.util.List;

import static dev.rptag.sol.client.UiGfx.*;

/**
 * Avisos em tela cheia (desenhados em código, sem imagens):
 * 0 SOL: o sol nasce, o Oozaru se ergue e o devora; 1 SCULK: tentáculos de sculk seguram a mensagem; 2 LIBERTAÇÃO: inundação dourada, correntes quebram.
 */
public final class AnnounceClient {
    private static int style = -1, age, life;
    private static String text = "";

    public static void start(int s, String t, int duration) { style = s; text = t; age = 0; life = Math.max(60, duration); }
    public static void tick() { if (style >= 0 && ++age > life) style = -1; }

    private static float hash(int n) { float s = Mth.sin(n * 12.9898f + 78.233f) * 43758.5453f; return s - (float) Math.floor(s); }
    private static float sm(float a, float b, float x) { float t = Mth.clamp((x - a) / (b - a), 0f, 1f); return t * t * (3 - 2 * t); }

    public static void render(GuiGraphics g, float pt) {
        if (style < 0) return;
        float t = age + pt, u = Mth.clamp(t / life, 0f, 1f);
        float env = Math.min(sm(0f, 0.08f, u), 1f - sm(0.88f, 1f, u));
        int w = g.guiWidth(), h = g.guiHeight();
        Matrix4f m = g.pose().last().pose();
        switch (style) {
            case 0 -> sol(g, m, w, h, u, t, env);
            case 1 -> sculk(g, m, w, h, u, t, env);
            default -> liberation(g, m, w, h, u, t, env);
        }
    }

    // ------------------------------------------------------------------ texto
    private static void title(GuiGraphics g, String s, int cx, int y, float scale, int rgb, float a) {
        if (a <= 0.02f) return;
        Font f = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(cx, y, 0);
        g.pose().scale(scale, scale, 1);
        int col = ((int) (Mth.clamp(a, 0, 1) * 255) << 24) | rgb;
        g.drawString(f, s, -f.width(s) / 2 + 1, 1, ((int) (Mth.clamp(a, 0, 1) * 200) << 24), false);
        g.drawString(f, s, -f.width(s) / 2, 0, col, false);
        g.pose().popPose();
    }

    private static void wrapped(GuiGraphics g, String s, int cx, int cy, int maxW, float scale, int rgb, float a) {
        Font f = Minecraft.getInstance().font;
        List<net.minecraft.util.FormattedCharSequence> lines = f.split(net.minecraft.network.chat.Component.literal(s), (int) (maxW / scale));
        int lh = (int) (10 * scale), y = cy - lines.size() * lh / 2;
        for (var l : lines) {
            g.pose().pushPose();
            g.pose().translate(cx, y, 0);
            g.pose().scale(scale, scale, 1);
            int col = ((int) (Mth.clamp(a, 0, 1) * 255) << 24) | rgb;
            g.drawString(f, l, -f.width(l) / 2, 0, col, true);
            g.pose().popPose();
            y += lh;
        }
    }

    // ------------------------------------------------------------------ 0: sol devorado pelo Oozaru
    private static void sol(GuiGraphics g, Matrix4f m, int w, int h, float u, float t, float env) {
        float cx = w / 2f, S = Math.min(w, h);
        begin(false);
        // céu: do crepúsculo vermelho-escuro para o negro quando o sol é devorado
        float dark = sm(0.45f, 0.85f, u);
        int top = argb(0.92f * env, 0.05f + 0.1f * (1 - dark), 0.0f, 0.04f), bot = argb(0.92f * env, 0.55f * (1 - dark) + 0.05f, 0.18f * (1 - dark), 0.02f);
        float[] sky = {0, 0, w, 0, w, h, 0, h};
        {   // gradiente vertical simples (duas faixas)
            poly(m, new float[]{0, 0, w, 0, w, h * 0.55f, 0, h * 0.55f}, top);
            poly(m, new float[]{0, h * 0.55f, w, h * 0.55f, w, h, 0, h}, lerp(top, bot, 0.85f));
        }
        // sol: nasce (0..0.4), cai na boca (0.45..0.78)
        float rise = sm(0f, 0.4f, u), fall = sm(0.45f, 0.78f, u);
        float sunR = S * 0.17f * (1f - 0.75f * fall);
        float sx = cx, sy = h * (0.95f - 0.58f * rise) + fall * h * 0.30f;
        if (fall < 0.99f) {
            begin(true);
            gradDisc(m, sx, sy, sunR * 4.5f, sunR * 4.5f, argb(0.5f * env, 1f, 0.7f, 0.2f), argb(0f, 1f, 0.6f, 0.1f));
            for (int i = 0; i < 20; i++) {
                float a = i * 0.314159f + t * 0.01f, l = sunR * (1.7f + 0.9f * (i % 2) + 0.2f * Mth.sin(t * 0.2f + i));
                float wd = 0.07f;
                tri(m, sx + Mth.cos(a - wd) * sunR, sy + Mth.sin(a - wd) * sunR, sx + Mth.cos(a + wd) * sunR, sy + Mth.sin(a + wd) * sunR,
                        sx + Mth.cos(a) * l, sy + Mth.sin(a) * l, argb(0.75f * env * (1f - fall), 1f, 0.8f, 0.25f));
            }
            begin(false);
            disc(m, sx, sy, sunR, argb(env, 1f, 0.78f, 0.18f));
            disc(m, sx, sy, sunR * 0.72f, argb(env, 1f, 0.93f, 0.55f));
            ring(m, sx, sy, sunR * 0.95f, sunR * 1.04f, argb(env, 1f, 0.5f, 0.05f));
        }
        // horizonte de montanhas
        poly(m, new float[]{0, h, 0, h * 0.82f, w * 0.18f, h * 0.74f, w * 0.34f, h * 0.84f, w * 0.5f, h * 0.78f, w * 0.7f, h * 0.86f, w * 0.85f, h * 0.76f, w, h * 0.83f, w, h}, argb(env, 0.02f, 0f, 0.02f));
        // Oozaru: sobe de baixo (0.3..0.62), abre a boca (0.55..0.78), ruge (0.8+)
        float up = sm(0.28f, 0.62f, u), jaw = sm(0.5f, 0.76f, u) * (1f - 0.25f * sm(0.85f, 1f, u));
        float roar = sm(0.78f, 0.9f, u);
        if (up > 0) oozaru(m, cx, h + S * 0.55f * (1f - up) + S * 0.1f, S, jaw, roar, t, env);
        // luz dourada saindo do Oozaru ao rugir
        if (roar > 0) {
            begin(true);
            float my = h + S * 0.1f - S * 0.07f;
            gradDisc(m, cx, my, S * 0.9f * roar, S * 0.9f * roar, argb(0.35f * roar * env, 1f, 0.75f, 0.2f), argb(0f, 1f, 0.6f, 0.1f));
            for (int i = 0; i < 14; i++) {
                float a = -Mth.PI / 2 + (hash(i) - 0.5f) * 2.4f;
                float l = S * (0.5f + hash(i + 5)) * roar;
                tri(m, cx + Mth.cos(a + 0.03f) * S * 0.05f, my + Mth.sin(a) * S * 0.05f, cx + Mth.cos(a - 0.03f) * S * 0.05f, my + Mth.sin(a) * S * 0.05f,
                        cx + Mth.cos(a) * l, my + Mth.sin(a) * l, argb(0.6f * roar * env, 1f, 0.85f, 0.3f));
            }
        }
        // faíscas douradas subindo
        begin(true);
        for (int i = 0; i < 40; i++) {
            float px = hash(i * 3) * w, sp = 0.4f + hash(i + 7) * 1.1f;
            float py = h - ((t * sp * 2 + hash(i + 2) * h) % h);
            disc(m, px, py, 1.2f + hash(i + 11) * 1.8f, argb(0.7f * env * (py / h), 1f, 0.8f, 0.3f));
        }
        end();
        title(g, "☀", (int) cx, (int) (h * 0.09f), 3f, 0xFFC832, env * sm(0.78f, 0.9f, u));
        if (!text.isEmpty()) wrapped(g, text, (int) cx, (int) (h * 0.2f), (int) (w * 0.7f), 2.2f, 0xFFD24A, env * sm(0.8f, 0.92f, u));
    }

    /** Silhueta do Oozaru: cabeça, testa, focinho, mandíbula que abre, presas, olhos, ombros e punhos. oy = linha da boca-base. */
    private static void oozaru(Matrix4f m, float cx, float oy, float S, float jaw, float roar, float t, float env) {
        int body = argb(env, 0.04f, 0.02f, 0.03f), fur = argb(env, 0.09f, 0.05f, 0.05f);
        float shake = roar * Mth.sin(t * 2.3f) * 2f;
        cx += shake;
        // ombros e braços
        poly(m, new float[]{cx - S * 0.75f, oy + S * 0.7f, cx - S * 0.62f, oy - S * 0.05f, cx - S * 0.38f, oy - S * 0.2f, cx - S * 0.2f, oy + S * 0.7f}, body);
        poly(m, new float[]{cx + S * 0.75f, oy + S * 0.7f, cx + S * 0.62f, oy - S * 0.05f, cx + S * 0.38f, oy - S * 0.2f, cx + S * 0.2f, oy + S * 0.7f}, body);
        disc(m, cx - S * 0.66f, oy - S * 0.02f, S * 0.11f, fur);                          // punhos
        disc(m, cx + S * 0.66f, oy - S * 0.02f, S * 0.11f, fur);
        // cabeça
        ellipse(m, cx, oy - S * 0.38f, S * 0.36f, S * 0.4f, body);
        ellipse(m, cx, oy - S * 0.42f, S * 0.33f, S * 0.34f, fur);
        // testa/brow
        poly(m, new float[]{cx - S * 0.3f, oy - S * 0.5f, cx, oy - S * 0.58f, cx + S * 0.3f, oy - S * 0.5f, cx + S * 0.26f, oy - S * 0.42f, cx - S * 0.26f, oy - S * 0.42f}, body);
        // mandíbula inferior (desce com jaw) e interior da boca
        float jd = S * 0.2f * jaw;
        poly(m, new float[]{cx - S * 0.24f, oy - S * 0.2f, cx + S * 0.24f, oy - S * 0.2f, cx + S * 0.2f, oy - S * 0.2f + jd + S * 0.08f, cx - S * 0.2f, oy - S * 0.2f + jd + S * 0.08f}, argb(env, 0.35f + 0.5f * roar, 0.07f + 0.35f * roar, 0.02f));
        poly(m, new float[]{cx - S * 0.22f, oy - S * 0.12f + jd, cx + S * 0.22f, oy - S * 0.12f + jd, cx + S * 0.28f, oy - S * 0.02f + jd, cx - S * 0.28f, oy - S * 0.02f + jd}, fur);
        // presas
        int fang = argb(env, 0.95f, 0.92f, 0.8f);
        for (int i = -2; i <= 2; i++) {
            float fx = cx + i * S * 0.075f, big = (i == 0 ? 0.6f : (Math.abs(i) == 1 ? 1f : 0.7f));
            tri(m, fx - S * 0.022f, oy - S * 0.2f, fx + S * 0.022f, oy - S * 0.2f, fx, oy - S * 0.2f + S * 0.09f * big * (0.5f + jaw), fang);
            tri(m, fx - S * 0.022f, oy - S * 0.2f + jd + S * 0.08f, fx + S * 0.022f, oy - S * 0.2f + jd + S * 0.08f, fx, oy - S * 0.2f + jd + S * 0.08f - S * 0.07f * big * (0.5f + jaw), fang);
        }
        // focinho / narinas
        poly(m, new float[]{cx - S * 0.2f, oy - S * 0.34f, cx + S * 0.2f, oy - S * 0.34f, cx + S * 0.24f, oy - S * 0.2f, cx - S * 0.24f, oy - S * 0.2f}, body);
        disc(m, cx - S * 0.05f, oy - S * 0.3f, S * 0.012f, argb(env, 0f, 0f, 0f));
        disc(m, cx + S * 0.05f, oy - S * 0.3f, S * 0.012f, argb(env, 0f, 0f, 0f));
        // olhos brilhantes
        begin(true);
        for (int s = -1; s <= 1; s += 2) {
            float ex = cx + s * S * 0.13f, ey = oy - S * 0.46f;
            gradDisc(m, ex, ey, S * 0.07f, S * 0.05f, argb(0.7f * env, 1f, 0.35f + 0.4f * roar, 0.05f), argb(0f, 1f, 0.2f, 0f));
            tri(m, ex - s * S * 0.06f, ey - S * 0.02f, ex + s * S * 0.05f, ey + S * 0.012f, ex - s * S * 0.04f, ey + S * 0.025f, argb(env, 1f, 0.85f, 0.3f));
        }
        begin(false);
    }

    // ------------------------------------------------------------------ 1: infecção de sculk
    private static void tentacle(Matrix4f m, float x0, float y0, float x1, float y1, int seed, float thick, float t, float grow, float env) {
        int n = 28, k = Math.max(2, (int) (n * grow));
        float[] xs = new float[k], ys = new float[k], ws = new float[k];
        float dx = x1 - x0, dy = y1 - y0, len = (float) Math.sqrt(dx * dx + dy * dy);
        float nx = -dy / len, ny = dx / len;
        for (int i = 0; i < k; i++) {
            float p = (float) i / (n - 1);
            float sway = Mth.sin(p * 7f + t * 0.08f + seed * 1.7f) * len * 0.05f * (0.4f + p) + Mth.sin(p * 3f - seed) * len * 0.08f;
            xs[i] = x0 + dx * p + nx * sway;
            ys[i] = y0 + dy * p + ny * sway;
            ws[i] = thick * (1f - 0.88f * p);
        }
        begin(true);
        float[] wg = new float[k];
        for (int i = 0; i < k; i++) wg[i] = ws[i] * 1.5f;
        strip(m, xs, ys, wg, argb(0.35f * env, 0.1f, 0.9f, 0.95f), argb(0.0f, 0.1f, 0.9f, 0.95f));
        begin(false);
        strip(m, xs, ys, ws, argb(env, 0.02f, 0.1f, 0.13f), argb(env, 0.03f, 0.2f, 0.25f));
        for (int i = 2; i < k; i += 3) {                                           // ventosas luminosas
            float pulse = 0.5f + 0.5f * Mth.sin(t * 0.15f + i + seed);
            disc(m, xs[i] + nx * ws[i] * 0.18f, ys[i] + ny * ws[i] * 0.18f, ws[i] * 0.16f, argb(env * (0.5f + 0.5f * pulse), 0.1f, 0.85f + 0.1f * pulse, 0.95f));
        }
        if (k >= n) {                                                              // ponta enrolada
            float[] cxp = new float[10], cyp = new float[10], cw = new float[10];
            for (int i = 0; i < 10; i++) {
                float a = i * 0.55f + seed, r = thick * 0.9f * (1f - i / 10f);
                cxp[i] = xs[k - 1] + Mth.cos(a) * r; cyp[i] = ys[k - 1] + Mth.sin(a) * r; cw[i] = ws[k - 1] * (1f - i / 12f) + 1;
            }
            strip(m, cxp, cyp, cw, argb(env, 0.03f, 0.2f, 0.25f), argb(env, 0.1f, 0.8f, 0.9f));
        }
    }

    private static void sculk(GuiGraphics g, Matrix4f m, int w, int h, float u, float t, float env) {
        begin(false);
        float grow = sm(0.02f, 0.4f, u);
        poly(m, new float[]{0, 0, w, 0, w, h, 0, h}, argb(0.78f * env, 0f, 0.04f, 0.06f));
        begin(true);                                                               // vinheta ciano pulsante nas bordas
        float pul = 0.5f + 0.5f * Mth.sin(t * 0.1f);
        gradDisc(m, w / 2f, h / 2f, w * 0.75f, h * 0.85f, argb(0f, 0.1f, 0.9f, 0.95f), argb(0.35f * env * (0.6f + 0.4f * pul), 0.05f, 0.7f, 0.8f));
        // tentáculos: das bordas e cantos até o centro, segurando o painel
        float cx = w / 2f, cy = h / 2f, pw = w * 0.34f, ph = h * 0.14f;
        float[][] roots = {{-20, -20}, {w + 20, -20}, {-20, h + 20}, {w + 20, h + 20}, {w * 0.5f, -30}, {w * 0.5f, h + 30}, {-30, h * 0.5f}, {w + 30, h * 0.5f},
                {w * 0.2f, -30}, {w * 0.8f, h + 30}, {-30, h * 0.8f}, {w + 30, h * 0.2f}};
        float[][] tips = {{cx - pw, cy - ph}, {cx + pw, cy - ph}, {cx - pw, cy + ph}, {cx + pw, cy + ph}, {cx, cy - ph * 1.4f}, {cx, cy + ph * 1.4f}, {cx - pw * 1.1f, cy}, {cx + pw * 1.1f, cy},
                {cx - pw * 0.5f, cy - ph * 1.2f}, {cx + pw * 0.5f, cy + ph * 1.2f}, {cx - pw * 0.8f, cy + ph * 1.1f}, {cx + pw * 0.8f, cy - ph * 1.1f}};
        for (int i = 0; i < roots.length; i++) {
            float gi = Mth.clamp(grow * 1.4f - i * 0.04f, 0f, 1f);
            if (gi > 0) tentacle(m, roots[i][0], roots[i][1], tips[i][0], tips[i][1], i + 1, Math.min(w, h) * 0.085f, t, gi, env);
        }
        // painel de sculk que segura a mensagem
        begin(false);
        float pa = sm(0.25f, 0.5f, u) * env;
        poly(m, new float[]{cx - pw, cy - ph, cx + pw, cy - ph, cx + pw, cy + ph, cx - pw, cy + ph}, argb(0.92f * pa, 0.01f, 0.06f, 0.08f));
        poly(m, new float[]{cx - pw, cy - ph, cx + pw, cy - ph, cx + pw, cy - ph + 3, cx - pw, cy - ph + 3}, argb(pa, 0.1f, 0.85f, 0.95f));
        poly(m, new float[]{cx - pw, cy + ph - 3, cx + pw, cy + ph - 3, cx + pw, cy + ph, cx - pw, cy + ph}, argb(pa, 0.1f, 0.85f, 0.95f));
        end();
        title(g, net.minecraft.client.resources.language.I18n.get("announce.sculk.title"), (int) cx, (int) (cy - ph - 26), 1.6f, 0x2FE6F2, sm(0.3f, 0.5f, u) * env);
        wrapped(g, text, (int) cx, (int) cy, (int) (pw * 1.8f), 1.6f, 0xB8FBFF, sm(0.35f, 0.55f, u) * env);
    }

    // ------------------------------------------------------------------ 2: libertação completa
    private static void liberation(GuiGraphics g, Matrix4f m, int w, int h, float u, float t, float env) {
        float cx = w / 2f, cy = h / 2f, S = Math.min(w, h);
        float flood = sm(0.18f, 0.5f, u), flash = Mth.clamp(1f - Math.abs(u - 0.2f) / 0.06f, 0f, 1f);
        begin(false);
        poly(m, new float[]{0, 0, w, 0, w, h, 0, h}, argb(0.55f * env, 0.07f, 0.04f, 0.0f));
        begin(true);
        gradDisc(m, cx, cy, w * 0.8f * (0.3f + flood), h * 0.8f * (0.3f + flood), argb(0.85f * flood * env, 1f, 0.85f, 0.35f), argb(0.15f * flood * env, 1f, 0.6f, 0.1f));
        for (int i = 0; i < 24; i++) {                                              // raios dourados girando
            float a = i * 0.2618f + t * 0.006f, wd = 0.05f + 0.03f * (i % 3), l = S * (0.9f + 0.4f * hash(i));
            tri(m, cx + Mth.cos(a - wd) * S * 0.08f, cy + Mth.sin(a - wd) * S * 0.08f, cx + Mth.cos(a + wd) * S * 0.08f, cy + Mth.sin(a + wd) * S * 0.08f,
                    cx + Mth.cos(a) * l, cy + Mth.sin(a) * l, argb(0.5f * flood * env, 1f, 0.82f, 0.3f));
        }
        // o sol renascendo
        float sr = S * 0.12f * (0.5f + 0.9f * flood);
        disc(m, cx, cy, sr, argb(env, 1f, 0.9f, 0.5f));
        ring(m, cx, cy, sr * 1.15f, sr * 1.22f, argb(env * flood, 1f, 0.7f, 0.15f));
        // correntes que se rompem e caem
        begin(false);
        float brk = sm(0.15f, 0.4f, u);
        for (int c = 0; c < 6; c++) {
            float side = (c % 2 == 0) ? -1 : 1, ang = 0.35f + 0.18f * (c / 2), base = cx + side * (S * 0.25f + c * 8);
            for (int k = 0; k < 14; k++) {
                float fall = brk * brk * (200 + 300 * hash(c * 20 + k)) * (k / 14f + 0.2f);
                float lx = base + side * k * 14f * brk + Mth.sin(k * 0.9f + c) * 6f, ly = (-20 + k * 24f) + fall - (1 - brk) * 0;
                float rot = (k % 2 == 0 ? 0f : 1.57f) + brk * (hash(k + c) - 0.5f) * 4f;
                float l = 12f, th = 4f;
                float ca = Mth.cos(rot), sa = Mth.sin(rot);
                poly(m, new float[]{lx - ca * l - sa * th, ly - sa * l + ca * th, lx + ca * l - sa * th, ly + sa * l + ca * th, lx + ca * l + sa * th, ly + sa * l - ca * th, lx - ca * l + sa * th, ly - sa * l - ca * th},
                        argb(env * (1f - sm(0.4f, 0.7f, u)), 0.45f, 0.4f, 0.3f));
            }
        }
        // clarão do rompimento
        begin(true);
        poly(m, new float[]{0, 0, w, 0, w, h, 0, h}, argb(0.85f * flash * env, 1f, 0.95f, 0.8f));
        end();
        title(g, net.minecraft.client.resources.language.I18n.get("announce.liberation.title"), (int) cx, (int) (cy - S * 0.32f), 3f, 0xFFF1B0, sm(0.35f, 0.55f, u) * env);
        if (!text.isEmpty()) wrapped(g, text, (int) cx, (int) (cy + S * 0.3f), (int) (w * 0.7f), 1.6f, 0xFFE9A0, sm(0.45f, 0.65f, u) * env);
    }

    private AnnounceClient() {}
}
