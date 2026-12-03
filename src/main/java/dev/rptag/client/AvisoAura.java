package dev.rptag.client;

/**
 * (5.78.24) Aura em volta da caixa do aviso clássico, para dois avisos especiais do
 * {@code /rp admin avisar}:
 * <ul>
 *   <li><b>EUFRATES</b> ({@code Eufrates: ...}, estilo 40): brilho fino e suave em volta da caixa, com as cores
 *       do arco-íris passando devagar. Discreto: poucas camadas, alfa baixo.</li>
 *   <li><b>?????</b> ({@code ?????: ...}, estilo 41): sombra escura em volta + fiapos de fumaça preta subindo
 *       devagar das bordas.</li>
 * </ul>
 * Java puro (só retângulos), para a prévia em {@code tools/avisos-aura} usar o MESMO código.
 */
public final class AvisoAura {
    private AvisoAura() {}

    public static final int EUFRATES = 40, SOMBRA = 41;

    /** Quem desenha os retângulos (no jogo: GuiGraphics.fill). */
    public interface Filler {
        void fill(int x0, int y0, int x1, int y1, int argb);
    }

    /** Estilo pelo começo do texto (null se não for um dos dois). */
    public static int estiloDoTexto(String texto) {
        if (texto == null) return 0;
        String t = texto.replaceAll("§.", "").trim().toLowerCase(java.util.Locale.ROOT);
        if (t.startsWith("eufrates:") || t.startsWith("eufrates :")) return EUFRATES;
        if (t.startsWith("?????:") || t.startsWith("????? :")) return SOMBRA;
        return 0;
    }

    /** Cor da barrinha e do nome (antes do ":"). */
    public static int corNome(int estilo, long ms) {
        if (estilo == EUFRATES) return 0xFF000000 | hsv((ms % 9000L) / 9000f, 0.45f, 1f);
        if (estilo == SOMBRA) {
            float pisca = 0.85f + 0.15f * (float) Math.sin(ms / 420.0);
            int v = (int) (150 * pisca);
            return 0xFF000000 | (v << 16) | (v << 8) | Math.min(255, v + 14);
        }
        return 0xFF8C9EFF;
    }

    /** Desenha a aura (chame ANTES da caixa, no mesmo pose). */
    public static void desenha(Filler f, int estilo, int x, int y, int w, int h, float vis, long ms) {
        if (vis <= 0f) return;
        if (estilo == EUFRATES) eufrates(f, x, y, w, h, vis, ms);
        else if (estilo == SOMBRA) sombra(f, x, y, w, h, vis, ms);
    }

    // ------------------------------------------------------------------ Eufrates
    private static void eufrates(Filler f, int x, int y, int w, int h, float vis, long ms) {
        float tempo = (ms % 9000L) / 9000f;                  // uma volta de cor a cada 9 s
        float resp = 0.85f + 0.15f * (float) Math.sin(ms / 900.0); // respiração bem leve
        int camadas = 7, seg = 2;
        int per = 2 * (w + h);
        for (int k = camadas; k >= 1; k--) {
            float q = 1f - (k - 1) / (float) camadas;
            int alfa = (int) (vis * resp * 95f * q * q);
            if (alfa <= 0) continue;
            int ox = x - k, oy = y - k, ow = w + 2 * k, oh = h + 2 * k;
            int operi = 2 * (ow + oh);
            for (int d = 0; d < operi; d += seg) {
                float pos = d / (float) operi;
                int cor = hsv((pos + tempo) % 1f, 0.65f, 1f);
                ponto(f, ox, oy, ow, oh, d, seg, (alfa << 24) | cor);
            }
        }
        // fio de 1 px colado na caixa, um pouco mais visível
        int alfa = (int) (vis * 210f);
        for (int d = 0; d < per; d += seg) {
            float pos = d / (float) per;
            ponto(f, x - 1, y - 1, w + 2, h + 2, d * (w + h + 4) / (w + h), seg, (alfa << 24) | hsv((pos + tempo) % 1f, 0.6f, 1f));
        }
    }

    // ------------------------------------------------------------------ ?????
    private static void sombra(Filler f, int x, int y, int w, int h, float vis, long ms) {
        // sombra escura em volta (aura negra)
        for (int k = 10; k >= 1; k--) {
            float q = 1f - (k - 1) / 10f;
            int alfa = (int) (vis * 140f * q * q);
            borda(f, x - k, y - k, w + 2 * k, h + 2 * k, (alfa << 24) | 0x05040A);
        }
        // fiapos de fumaça subindo das bordas
        int per = 2 * (w + h);
        float t = ms / 1000f;
        int n = Math.max(40, per / 7);
        for (int i = 0; i < n; i++) {
            float fase = frac(t * 0.28f + hash(i * 7 + 3));
            float onde = hash(i * 7 + 1);
            float[] p = noPerimetro(x, y, w, h, onde);
            float sobe = fase * 7f + (p[3] < 0 ? fase * 3f : 0f);
            float sai = 1f + fase * 4f;
            float balanca = (float) Math.sin(t * 1.3f + i) * 2.5f * fase;
            float cx = p[0] + p[2] * sai + balanca;
            float cy = p[1] + p[3] * sai - sobe;
            float tam = 3f + fase * 5.5f;
            float a = (float) Math.sin(Math.PI * fase) * vis;
            int cor = (i % 3 == 0) ? 0x0E0B16 : 0x050507;
            fofo(f, cx, cy, tam, (int) (a * 75f), cor);
        }
    }

    /** "Bolinha" macia feita de 3 quadrados (miolo mais escuro, borda mais clara). */
    private static void fofo(Filler f, float cx, float cy, float tam, int alfa, int cor) {
        if (alfa <= 2) return;
        int x = Math.round(cx), y = Math.round(cy);
        // 5 camadas: cruz arredondada (largura cheia x altura menor e vice-versa) = borda macia
        for (int k = 0; k < 5; k++) {
            float r = tam * (1f - k * 0.18f);
            int a = Math.min(255, alfa * (k + 1) / 9);
            int rl = Math.round(r), rc = Math.round(r * 0.62f);
            f.fill(x - rl, y - rc, x + rl, y + rc, (a << 24) | cor);
            f.fill(x - rc, y - rl, x - (-rc), y + rl, (a << 24) | cor);
        }
    }

    // ------------------------------------------------------------------ auxiliares
    /** Pedaço do contorno do retângulo (x,y,w,h) começando na distância d, sentido horário. */
    private static void ponto(Filler f, int x, int y, int w, int h, int d, int seg, int argb) {
        if (d < w) { f.fill(x + d, y, Math.min(x + w, x + d + seg), y + 1, argb); return; }
        d -= w;
        if (d < h) { f.fill(x + w - 1, y + d, x + w, Math.min(y + h, y + d + seg), argb); return; }
        d -= h;
        if (d < w) { f.fill(Math.max(x, x + w - d - seg), y + h - 1, x + w - d, y + h, argb); return; }
        d -= w;
        if (d < h) f.fill(x, Math.max(y, y + h - d - seg), x + 1, y + h - d, argb);
    }

    private static void borda(Filler f, int x, int y, int w, int h, int argb) {
        f.fill(x, y, x + w, y + 1, argb);
        f.fill(x, y + h - 1, x + w, y + h, argb);
        f.fill(x, y + 1, x + 1, y + h - 1, argb);
        f.fill(x + w - 1, y + 1, x + w, y + h - 1, argb);
    }

    /** Ponto no contorno (0..1, sentido horário a partir do canto de cima à esquerda) + normal para fora. */
    private static float[] noPerimetro(int x, int y, int w, int h, float u) {
        float d = u * 2 * (w + h);
        if (d < w) return new float[]{x + d, y, 0, -1};
        d -= w;
        if (d < h) return new float[]{x + w, y + d, 1, 0};
        d -= h;
        if (d < w) return new float[]{x + w - d, y + h, 0, 1};
        d -= w;
        return new float[]{x, y + h - d, -1, 0};
    }

    static int hsv(float hh, float s, float v) {
        float r, g, b;
        float hf = (hh - (float) Math.floor(hh)) * 6f;
        int i = (int) hf;
        float fr = hf - i, p = v * (1 - s), q = v * (1 - s * fr), t = v * (1 - s * (1 - fr));
        switch (i) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return ((int) (r * 255) << 16) | ((int) (g * 255) << 8) | (int) (b * 255);
    }

    private static float frac(float v) { return v - (float) Math.floor(v); }

    private static float hash(int n) {
        int x = n * 0x27d4eb2d;
        x ^= x >>> 15;
        x *= 0x85ebca6b;
        x ^= x >>> 13;
        return (x >>> 8) / (float) (1 << 24);
    }
}
