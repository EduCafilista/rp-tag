package dev.rptag.yumaho.client;

/**
 * (5.78.20) Céu da Dimensão Branca do Yu-Maho — geometria pura (sem classes do Minecraft).
 *
 * <p>Uma "aura" amarela e lisa: degradê de creme-branco no horizonte até dourado no alto, com manchas suaves
 * de outros tons de amarelo que se movem devagar, véus de luz ondulando, um brilho branco-dourado e nuvens
 * fofas. Gera quads (4 vértices, cor por vértice; 2 vértices iguais = triângulo) no espaço do céu: câmera na
 * origem, Y para cima, sem translação. O {@link YuWhiteEffects} manda os vértices para um BufferBuilder
 * POSITION_COLOR; {@code tools/ceu-yumaho/Preview.java} usa a MESMA função para gerar a prévia em PNG.
 * Tudo dentro de um raio de 50 blocos (abaixo do plano distante mesmo com 2 chunks).
 */
public final class YuSkyGeometry {
    private YuSkyGeometry() {}

    /** Recebe um vértice. A cada 4 vértices fecha um quad. */
    public interface Sink {
        void v(float x, float y, float z, int argb);
    }

    // ---------------- paleta
    static final int HORIZONTE = 0xFFF3C4;   // creme quase branco
    static final int MEIO = 0xFFE45A;        // amarelo
    static final int ALTO = 0xFFD21F;        // dourado
    static final int LIMAO = 0xFFF07A, AMBAR = 0xFFC83C, BRANCO = 0xFFFFFF, CREME = 0xFFF8DC;
    /** Cor da névoa = cor do horizonte (o bioma usa a mesma). */
    public static final int NEVOA = HORIZONTE;

    static final float R = 50f;
    static final float[] SOL = norm(0.25f, 0.5f, -1f);

    /** @param t tempo em ticks (com fração do partialTick) */
    public static void build(float t, Sink s) {
        abobada(t, s);
        veus(t, s);
        brilho(t, s);
        nuvens(t, s);
    }

    // =====================================================================================
    // 1. Abóbada lisa (esfera com cor por vértice)
    // =====================================================================================
    static final int LAT = 28, LON = 64;

    private static void abobada(float t, Sink s) {
        for (int i = 0; i < LAT; i++) {
            float e0 = elev(i), e1 = elev(i + 1);
            for (int j = 0; j < LON; j++) {
                float a0 = (float) (j * Math.PI * 2 / LON), a1 = (float) ((j + 1) * Math.PI * 2 / LON);
                ponto(s, e0, a0, t);
                ponto(s, e0, a1, t);
                ponto(s, e1, a1, t);
                ponto(s, e1, a0, t);
            }
        }
    }

    /** de -30° (abaixo do horizonte) até 90°; mais faixas perto do horizonte */
    private static float elev(int i) {
        float k = i / (float) LAT;
        return (float) Math.toRadians(-30 + 120 * Math.pow(k, 1.35));
    }

    private static void ponto(Sink s, float e, float a, float t) {
        float[] d = dirDe(e, a);
        s.v(d[0] * R, d[1] * R, d[2] * R, 0xFF000000 | corCeu(d, a, t));
    }

    /** Cor da aura numa direção. */
    static int corCeu(float[] d, float a, float t) {
        float y = d[1];
        // degradê base: horizonte creme -> amarelo -> dourado no alto
        int c;
        if (y <= 0) c = HORIZONTE;
        else if (y < 0.45f) c = mix(HORIZONTE, MEIO, liso(y / 0.45f));
        else c = mix(MEIO, ALTO, liso((y - 0.45f) / 0.55f));
        // manchas suaves de outros amarelos (ruído de senos, movendo devagar)
        // (calculado pela direção 3D, não pelo ângulo: assim não "espreme" no topo do céu)
        float dx = d[0], dz = d[2];
        float n1 = (float) (Math.sin(dx * 3.1 + dz * 1.7 + y * 2 + t * 0.003) * Math.sin(dz * 2.6 - dx * 1.3 - y * 3.5 - t * 0.002));
        float n2 = (float) Math.sin(dx * 4.3 - dz * 3.7 + y * 3 - t * 0.004 + Math.sin(dz * 2.2 + dx + t * 0.001) * 2);
        if (y > -0.05f) {
            float k = Math.min(1f, Math.max(0f, y + 0.05f) * 1.4f);
            c = n1 > 0 ? mix(c, LIMAO, n1 * 0.35f * k) : mix(c, AMBAR, -n1 * 0.22f * k);
            if (n2 > 0.4f) c = mix(c, BRANCO, (n2 - 0.4f) * 0.4f * k);
        }
        // o núcleo de luz clareia o céu em volta
        float sol = Math.max(0f, dot(d, SOL));
        c = mix(c, BRANCO, 0.75f * (float) Math.pow(sol, 10) + 0.25f * (float) Math.pow(sol, 3));
        return c;
    }

    // =====================================================================================
    // 2. Véus de luz (cortinas suaves ondulando, branco -> limão)
    // =====================================================================================
    static final int VEUS = 3, SEG = 96;

    private static void veus(float t, Sink s) {
        float[][] p0 = new float[4][3], p1 = new float[4][3];
        int[] c0 = new int[4], c1 = new int[4];
        for (int k = 0; k < VEUS; k++) {
            float fase = k * 2.1f;
            colunaVeu((float) 0, t, fase, k, p0, c0);
            for (int i = 0; i < SEG; i++) {
                float a1 = (float) ((i + 1) * Math.PI * 2 / SEG);
                colunaVeu(a1, t, fase, k, p1, c1);
                for (int f = 0; f < 3; f++) quad(s, p0[f], p1[f], p1[f + 1], p0[f + 1], c0[f], c1[f], c1[f + 1], c0[f + 1]);
                for (int f = 0; f < 4; f++) { p0[f] = p1[f].clone(); c0[f] = c1[f]; }
            }
        }
    }

    /** 4 pontos de uma coluna do véu (de baixo para cima) e suas cores. */
    private static void colunaVeu(float a, float t, float fase, int k, float[][] pos, int[] cor) {
        float centro = (float) Math.toRadians(30 + 8 * k
                + 9 * Math.sin(2 * a + t * 0.004 + fase) + 4 * Math.sin(5 * a - t * 0.006 + fase * 1.7));
        float altura = (float) Math.toRadians(12 + 6 * Math.sin(3 * a + t * 0.005 + fase));
        float forca = 0.5f + 0.5f * (float) Math.sin(a * 2 + fase - t * 0.003);
        forca = forca * forca * (k == 0 ? 0.42f : 0.3f);
        float[] e = {centro - altura * 0.5f, centro - altura * 0.15f, centro + altura * 0.2f, centro + altura * 0.5f};
        cor[0] = argb(0, BRANCO);
        cor[1] = argb(forca, BRANCO);
        cor[2] = argb(forca * 0.6f, LIMAO);
        cor[3] = argb(0, LIMAO);
        float r = R * 0.96f;
        for (int i = 0; i < 4; i++) pos[i] = scale(dirDe(e[i], a), r);
    }

    // =====================================================================================
    // 3. Brilho branco-dourado
    // =====================================================================================
    private static void brilho(float t, Sink s) {
        float[] c = scale(SOL, 46f);
        float[][] b = base(SOL);
        float[] u = b[0], w = b[1];
        float resp = 1f + 0.04f * (float) Math.sin(t * 0.03f);
        leque(s, c, u, w, 26f * resp, argb(0.55f, BRANCO), argb(0.25f, CREME), argb(0f, LIMAO), 48);
        leque(s, c, u, w, 9f * resp, argb(1f, BRANCO), argb(0.8f, BRANCO), argb(0f, CREME), 40);
        // raios longos e bem suaves
        int raios = 12;
        for (int k = 0; k < raios; k++) {
            float ang = t * 0.0015f + k * (float) (Math.PI * 2 / raios);
            float comp = (k % 2 == 0 ? 30f : 20f) * (0.9f + 0.1f * (float) Math.sin(t * 0.03f + k));
            float[] q0 = add(c, scale(dir2(u, w, ang - 0.09f), 4f)), q1 = add(c, scale(dir2(u, w, ang + 0.09f), 4f));
            float[] ponta = add(c, scale(dir2(u, w, ang), comp));
            quad(s, q0, q1, ponta, ponta, argb(0.28f, BRANCO), argb(0.28f, BRANCO), argb(0f, LIMAO), argb(0f, LIMAO));
        }
    }

    // =====================================================================================
    // 4. Nuvens fofas
    // =====================================================================================
    static final int N_NUVENS = 11;

    private static void nuvens(float t, Sink s) {
        java.util.List<float[]> ordem = new java.util.ArrayList<>();
        for (int n = 0; n < N_NUVENS; n++) ordem.add(new float[]{n, 34f + 10f * hash(n * 7 + 503)});
        ordem.sort((a, b) -> Float.compare(b[1], a[1]));        // mais longe primeiro
        float deriva = t * 0.0004f;
        for (float[] o : ordem) {
            int n = (int) o[0];
            float dist = o[1];
            float yaw = hash(n * 7 + 501) * (float) (Math.PI * 2) + deriva;
            float el = (float) Math.toRadians(9 + 40 * hash(n * 7 + 502));
            float[] d = dirDe(el, yaw);
            float[] c = scale(d, dist);
            float[][] b = base(d);
            float[] u = b[0], w = b[1];
            float larg = 5f + 5f * hash(n * 7 + 504), alt = 2.2f + 1.4f * hash(n * 7 + 505);
            // base achatada (fileira de bolas) + bolos maiores em cima, no meio
            java.util.List<float[]> bolas = new java.util.ArrayList<>();
            int nb = 7 + (int) (hash(n * 7 + 506) * 4);
            for (int i = 0; i < nb; i++) {
                float x = i / (float) (nb - 1) * 2 - 1, h = hash(n * 131 + i * 17);
                bolas.add(new float[]{x * larg, alt * 0.1f * h, alt * (0.7f + 0.25f * h) * (1f - 0.3f * Math.abs(x))});
            }
            int nt = 3 + (int) (hash(n * 7 + 507) * 3);
            for (int i = 0; i < nt; i++) {
                float h = hash(n * 211 + i * 29), x = (i / (float) Math.max(1, nt - 1) * 2 - 1) * 0.55f + (h - 0.5f) * 0.2f;
                bolas.add(new float[]{x * larg, alt * (0.55f + 0.45f * h) * (1f - Math.abs(x)), alt * (0.95f + 0.5f * h) * (1f - 0.45f * Math.abs(x))});
            }
            // sombra creme-amarelada embaixo, depois o corpo branco por cima
            for (float[] bo : bolas) {
                float[] p = add(c, add(scale(u, bo[0]), scale(w, bo[1] - bo[2] * 0.3f)));
                leque(s, p, u, w, bo[2], argb(0.95f, 0xFFF0C0), argb(0.85f, 0xFFF0C0), argb(0f, 0xFFE9A0), 22);
            }
            for (float[] bo : bolas) {
                float[] p = add(c, add(scale(u, bo[0]), scale(w, bo[1] + bo[2] * 0.06f)));
                leque(s, p, u, w, bo[2] * 0.93f, argb(1f, BRANCO), argb(0.92f, 0xFFFEF8), argb(0f, CREME), 22);
            }
        }
    }

    // =====================================================================================
    // auxiliares
    // =====================================================================================
    /** Leque com anel do meio (65% do raio): centro -> meio -> borda. */
    private static void leque(Sink s, float[] c, float[] u, float[] w, float raio, int centro, int meio, int borda, int segs) {
        for (int k = 0; k < segs; k++) {
            float a0 = k * (float) (Math.PI * 2 / segs), a1 = (k + 1) * (float) (Math.PI * 2 / segs);
            float[] d0 = dir2(u, w, a0), d1 = dir2(u, w, a1);
            float[] m0 = add(c, scale(d0, raio * 0.65f)), m1 = add(c, scale(d1, raio * 0.65f));
            float[] q0 = add(c, scale(d0, raio)), q1 = add(c, scale(d1, raio));
            quad(s, c, c, m0, m1, centro, centro, meio, meio);
            quad(s, m0, m1, q1, q0, meio, meio, borda, borda);
        }
    }

    private static void quad(Sink s, float[] a, float[] b, float[] c, float[] d, int ca, int cb, int cc, int cd) {
        s.v(a[0], a[1], a[2], ca);
        s.v(b[0], b[1], b[2], cb);
        s.v(c[0], c[1], c[2], cc);
        s.v(d[0], d[1], d[2], cd);
    }

    /** direção a partir de elevação e ângulo (ângulo 0 = -Z, gira para +X) */
    static float[] dirDe(float e, float a) {
        float ce = (float) Math.cos(e);
        return new float[]{ce * (float) Math.sin(a), (float) Math.sin(e), -ce * (float) Math.cos(a)};
    }

    /** Base (u, w) perpendicular a d, com u horizontal. */
    static float[][] base(float[] d) {
        float[] u = cross(d, new float[]{0, 1, 0});
        if (dot(u, u) < 1e-4f) u = new float[]{1, 0, 0};
        u = norm(u[0], u[1], u[2]);
        float[] w = cross(u, d);
        return new float[][]{u, w};
    }

    private static float liso(float k) {
        k = Math.max(0f, Math.min(1f, k));
        return k * k * (3 - 2 * k);
    }

    private static float[] dir2(float[] u, float[] w, float ang) {
        float c = (float) Math.cos(ang), s = (float) Math.sin(ang);
        return new float[]{u[0] * c + w[0] * s, u[1] * c + w[1] * s, u[2] * c + w[2] * s};
    }

    private static float[] add(float[] a, float[] b) { return new float[]{a[0] + b[0], a[1] + b[1], a[2] + b[2]}; }
    private static float[] scale(float[] a, float k) { return new float[]{a[0] * k, a[1] * k, a[2] * k}; }
    private static float dot(float[] a, float[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
    private static float[] cross(float[] a, float[] b) {
        return new float[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }
    static float[] norm(float x, float y, float z) {
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        return new float[]{x / l, y / l, z / l};
    }

    static int argb(float a, int rgb) {
        int al = Math.round(Math.max(0f, Math.min(1f, a)) * 255f);
        return (al << 24) | (rgb & 0xFFFFFF);
    }

    static int mix(int a, int b, float k) {
        k = Math.max(0f, Math.min(1f, k));
        int r = Math.round(((a >> 16) & 255) * (1 - k) + ((b >> 16) & 255) * k);
        int g = Math.round(((a >> 8) & 255) * (1 - k) + ((b >> 8) & 255) * k);
        int bl = Math.round((a & 255) * (1 - k) + (b & 255) * k);
        return (r << 16) | (g << 8) | bl;
    }

    /** Hash determinístico em [0,1). */
    static float hash(int n) {
        int x = n * 0x27d4eb2d;
        x ^= x >>> 15;
        x *= 0x85ebca6b;
        x ^= x >>> 13;
        x *= 0xc2b2ae35;
        x ^= x >>> 16;
        return (x >>> 8) / (float) (1 << 24);
    }
}
