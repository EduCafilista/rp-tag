package dev.rptag.yumaho.client;

/**
 * (5.78.20) Céu da Dimensão Branca do Yu-Maho — geometria pura (sem classes do Minecraft).
 *
 * <p>Gera quads (4 vértices cada, cor por vértice) no espaço do céu: câmera na origem, Y para cima,
 * sem translação. O {@link YuWhiteEffects} manda esses vértices para um BufferBuilder POSITION_COLOR;
 * {@code tools/ceu-yumaho/Preview.java} usa a MESMA função para gerar a prévia em PNG.
 *
 * <p>Camadas, de trás para frente (o céu é desenhado sem teste de profundidade):
 * <ol>
 *   <li>Abóbada de blocos: um cubo em volta da câmera, cada face em ladrilhos de tons de amarelo.</li>
 *   <li>Núcleo de luz: brilho branco-dourado com raios girando devagar.</li>
 *   <li>Estrelas douradas: "X" de pontas com contorno de ouro escuro, cintilando.</li>
 *   <li>Nuvens de blocos brancos, derivando devagar.</li>
 * </ol>
 * Tudo cabe num raio de ~87 blocos (cantos do cubo), abaixo do plano distante mesmo com 2 chunks.
 */
public final class YuSkyGeometry {
    private YuSkyGeometry() {}

    /** Recebe um vértice. A cada 4 vértices fecha um quad (2 vértices iguais = triângulo). */
    public interface Sink {
        void v(float x, float y, float z, int argb);
    }

    // ---------------- paleta (amarelo da imagem; o vermelho foi ignorado de propósito)
    static final int AMARELO = 0xFFE52A, CLARO = 0xFFF07A, OURO = 0xF5C518, CREME = 0xFFF8CC;
    static final int OURO_ESCURO = 0xB27A0E, OURO_ESTRELA = 0xFFC93A, BRILHO = 0xFFF6BE, BRANCO = 0xFFFFFF;
    /** Cor da névoa/horizonte (o bioma usa a mesma: 0xFFEB7A). */
    public static final int NEVOA = 0xFFEB7A;

    static final float R = 50f;        // meia-aresta do cubo da abóbada
    static final int LADRILHOS = 10;   // ladrilhos por aresta de face
    static final float[] SOL = norm(0.25f, 0.55f, -1f);

    /** @param t tempo em ticks (com fração do partialTick) */
    public static void build(float t, Sink s) {
        abobada(t, s);
        nucleo(t, s);
        estrelas(t, s);
        nuvens(t, s);
    }

    // =====================================================================================
    // 1. Abóbada de blocos
    // =====================================================================================
    private static final float[][][] FACES = {
            // normal, eixo u, eixo v
            {{0, 1, 0}, {1, 0, 0}, {0, 0, 1}},
            {{0, -1, 0}, {1, 0, 0}, {0, 0, -1}},
            {{1, 0, 0}, {0, 0, 1}, {0, 1, 0}},
            {{-1, 0, 0}, {0, 0, -1}, {0, 1, 0}},
            {{0, 0, 1}, {-1, 0, 0}, {0, 1, 0}},
            {{0, 0, -1}, {1, 0, 0}, {0, 1, 0}},
    };

    private static void abobada(float t, Sink s) {
        int n = LADRILHOS;
        float passo = 2f * R / n;
        for (int f = 0; f < FACES.length; f++) {
            float[] no = FACES[f][0], u = FACES[f][1], w = FACES[f][2];
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    float a0 = -R + i * passo, a1 = a0 + passo, b0 = -R + j * passo, b1 = b0 + passo;
                    float cx = no[0] * R + u[0] * (a0 + a1) / 2 + w[0] * (b0 + b1) / 2;
                    float cy = no[1] * R + u[1] * (a0 + a1) / 2 + w[1] * (b0 + b1) / 2;
                    float cz = no[2] * R + u[2] * (a0 + a1) / 2 + w[2] * (b0 + b1) / 2;
                    int cor = corLadrilho(f * 1000 + i * 37 + j, cx, cy, cz, t);
                    canto(s, no, u, w, a0, b0, cor);
                    canto(s, no, u, w, a1, b0, cor);
                    canto(s, no, u, w, a1, b1, cor);
                    canto(s, no, u, w, a0, b1, cor);
                }
            }
        }
    }

    private static void canto(Sink s, float[] no, float[] u, float[] w, float a, float b, int cor) {
        s.v(no[0] * R + u[0] * a + w[0] * b, no[1] * R + u[1] * a + w[1] * b, no[2] * R + u[2] * a + w[2] * b, cor);
    }

    static int corLadrilho(int id, float x, float y, float z, float t) {
        float h = hash(id);
        int base = h < 0.55f ? AMARELO : h < 0.75f ? CLARO : h < 0.92f ? OURO : CREME;
        float len = (float) Math.sqrt(x * x + y * y + z * z);
        float dx = x / len, dy = y / len, dz = z / len;
        // perto do núcleo de luz o mosaico clareia
        float sol = Math.max(0f, dx * SOL[0] + dy * SOL[1] + dz * SOL[2]);
        int c = mix(base, BRANCO, 0.45f * (float) Math.pow(sol, 5));
        // abaixo do horizonte puxa para o ouro
        if (dy < 0) c = mix(c, OURO, Math.min(1f, -dy * 1.5f) * 0.45f);
        // pulsar lento, ladrilho a ladrilho
        float pulso = 0.045f * (float) Math.sin(t * 0.05f + h * 40f);
        c = pulso > 0 ? mix(c, BRANCO, pulso) : mix(c, OURO, -pulso * 1.6f);
        return 0xFF000000 | c;
    }

    // =====================================================================================
    // 2. Núcleo de luz
    // =====================================================================================
    private static void nucleo(float t, Sink s) {
        float[] c = scale(SOL, 46f);
        float[][] b = base(SOL);
        float[] u = b[0], w = b[1];
        // halo grande e halo pequeno (leque: centro opaco -> borda transparente)
        leque(s, c, u, w, 17f, argb(0.85f, BRANCO), argb(0f, CLARO), 40);
        leque(s, c, u, w, 7.5f, argb(1f, BRANCO), argb(0f, BRANCO), 32);
        // raios
        int raios = 16;
        float giro = t * 0.0025f;
        for (int k = 0; k < raios; k++) {
            float ang = giro + k * (float) (Math.PI * 2 / raios);
            float comp = (k % 2 == 0 ? 22f : 14f) * (0.92f + 0.08f * (float) Math.sin(t * 0.04f + k));
            float larg = 0.13f;
            float[] d0 = dir2(u, w, ang - larg), d1 = dir2(u, w, ang + larg), dm = dir2(u, w, ang);
            float[] p0 = add(c, scale(d0, 3f)), p1 = add(c, scale(d1, 3f)), ponta = add(c, scale(dm, comp));
            int forte = argb(0.55f, BRANCO), zero = argb(0f, CLARO);
            quad(s, p0, p1, ponta, ponta, forte, forte, zero, zero);
        }
        // miolo em bloco (quadrado branco + quadrado girado creme)
        quadrado(s, c, u, w, 2.2f, 0.785f, argb(1f, CREME));
        quadrado(s, c, u, w, 1.7f, 0f, argb(1f, BRANCO));
    }

    // =====================================================================================
    // 3. Estrelas douradas
    // =====================================================================================
    static final int N_ESTRELAS = 46;

    private static void estrelas(float t, Sink s) {
        for (int i = 0; i < N_ESTRELAS; i++) {
            float yaw = hash(i * 3 + 101) * (float) (Math.PI * 2);
            float elev = (float) Math.toRadians(-4 + 86 * Math.pow(hash(i * 3 + 102), 0.8));
            float[] d = norm((float) (Math.cos(elev) * Math.sin(yaw)), (float) Math.sin(elev), (float) (-Math.cos(elev) * Math.cos(yaw)));
            if (dot(d, SOL) > 0.93f) continue; // não cobre o núcleo de luz
            float tam = 1.1f + 1.5f * hash(i * 3 + 103);
            float fase = hash(i + 900) * 20f;
            float pisca = 0.82f + 0.22f * (float) Math.sin(t * 0.08f + fase);
            float giro = (float) Math.toRadians(45) + 0.25f * (float) Math.sin(t * 0.01f + fase);
            estrela(s, scale(d, 44f), base(d), tam * pisca, giro);
        }
    }

    /** Estrela de 8 pontas: 4 longas em X, 4 curtas em +, contorno escuro, ouro, brilho no meio. */
    static void estrela(Sink s, float[] c, float[][] b, float tam, float giro) {
        float[] u = b[0], w = b[1];
        for (int passe = 0; passe < 3; passe++) {
            float esc = passe == 0 ? 1.2f : passe == 1 ? 1f : 0.55f;
            float lar = passe == 0 ? 0.3f : passe == 1 ? 0.2f : 0.09f;
            int cor = passe == 0 ? argb(1f, OURO_ESCURO) : passe == 1 ? argb(1f, OURO_ESTRELA) : argb(1f, BRILHO);
            for (int k = 0; k < 8; k++) {
                float ang = giro + k * (float) (Math.PI / 4);
                float comp = (k % 2 == 0 ? 1f : 0.5f) * tam * esc;
                float[] d = dir2(u, w, ang), p = dir2(u, w, ang + (float) (Math.PI / 2));
                float l = lar * tam;
                float[] a = add(c, scale(p, l)), ponta = add(c, scale(d, comp)), e = add(c, scale(p, -l)), tras = add(c, scale(d, -l));
                quad(s, a, ponta, e, tras, cor, cor, cor, cor);
            }
        }
    }

    // =====================================================================================
    // 4. Nuvens de blocos brancos
    // =====================================================================================
    static final int N_NUVENS = 12;
    private static final int TOPO = BRANCO, LADO_X = 0xFFFDF4, LADO_Z = 0xFAF6E6, BAIXO = 0xF4EFDA;

    private static void nuvens(float t, Sink s) {
        // junta todos os blocos para desenhar do mais longe ao mais perto
        java.util.List<float[]> blocos = new java.util.ArrayList<>();
        float deriva = t * 0.00045f;
        for (int n = 0; n < N_NUVENS; n++) {
            float yaw = hash(n * 7 + 501) * (float) (Math.PI * 2) + deriva;
            float elev = (float) Math.toRadians(14 + 52 * hash(n * 7 + 502));
            float dist = 38f + 6f * hash(n * 7 + 503);
            float cx = (float) (Math.cos(elev) * Math.sin(yaw)) * dist;
            float cy = (float) Math.sin(elev) * dist;
            float cz = (float) (-Math.cos(elev) * Math.cos(yaw)) * dist;
            float lado = 2.2f + 0.8f * hash(n * 7 + 504);
            int largX = 3 + (int) (hash(n * 7 + 505) * 3), largZ = 1 + (int) (hash(n * 7 + 506) * 2);
            for (int x = -largX; x <= largX; x++)
                for (int z = -largZ; z <= largZ; z++)
                    for (int y = 0; y <= 1; y++) {
                        float r = (x * x) / (float) (largX * largX + 1) + (z * z) / (float) (largZ * largZ + 1) + y * 0.55f;
                        if (hash(n * 9973 + x * 131 + z * 17 + y * 7) > 1.15f - r) continue;
                        if (y == 1 && Math.abs(x) > largX - 1) continue;
                        blocos.add(new float[]{cx + x * lado, cy + y * lado, cz + z * lado, lado});
                    }
        }
        blocos.sort((a, b) -> Float.compare(b[0] * b[0] + b[1] * b[1] + b[2] * b[2], a[0] * a[0] + a[1] * a[1] + a[2] * a[2]));
        for (float[] bl : blocos) cubo(s, bl[0], bl[1], bl[2], bl[3] / 2f);
    }

    /** Cubo alinhado aos eixos; só as faces viradas para a câmera (origem). */
    static void cubo(Sink s, float x, float y, float z, float h) {
        float x0 = x - h, x1 = x + h, y0 = y - h, y1 = y + h, z0 = z - h, z1 = z + h;
        if (y1 < 0) quad(s, v(x0, y1, z0), v(x1, y1, z0), v(x1, y1, z1), v(x0, y1, z1), TOPO);           // topo (visto de baixo só se a nuvem está abaixo)
        if (y0 > 0) quad(s, v(x0, y0, z0), v(x0, y0, z1), v(x1, y0, z1), v(x1, y0, z0), BAIXO);          // base
        if (x0 > 0) quad(s, v(x0, y0, z0), v(x0, y1, z0), v(x0, y1, z1), v(x0, y0, z1), LADO_X);
        if (x1 < 0) quad(s, v(x1, y0, z0), v(x1, y0, z1), v(x1, y1, z1), v(x1, y1, z0), LADO_X);
        if (z0 > 0) quad(s, v(x0, y0, z0), v(x1, y0, z0), v(x1, y1, z0), v(x0, y1, z0), LADO_Z);
        if (z1 < 0) quad(s, v(x0, y0, z1), v(x0, y1, z1), v(x1, y1, z1), v(x1, y0, z1), LADO_Z);
        // borda clara no topo de cada bloco (contorno do bloco, fica "pixelado" como na imagem)
        if (y1 > 0 && y1 < 60) {
            float e = h * 0.12f;
            if (z0 > 0) quad(s, v(x0, y1 - e, z0), v(x1, y1 - e, z0), v(x1, y1, z0), v(x0, y1, z0), TOPO);
            if (z1 < 0) quad(s, v(x0, y1 - e, z1), v(x0, y1, z1), v(x1, y1, z1), v(x1, y1 - e, z1), TOPO);
            if (x0 > 0) quad(s, v(x0, y1 - e, z0), v(x0, y1, z0), v(x0, y1, z1), v(x0, y1 - e, z1), TOPO);
            if (x1 < 0) quad(s, v(x1, y1 - e, z0), v(x1, y1 - e, z1), v(x1, y1, z1), v(x1, y1, z0), TOPO);
        }
    }

    // =====================================================================================
    // auxiliares
    // =====================================================================================
    private static void leque(Sink s, float[] c, float[] u, float[] w, float raio, int centro, int borda, int segs) {
        for (int k = 0; k < segs; k++) {
            float a0 = k * (float) (Math.PI * 2 / segs), a1 = (k + 1) * (float) (Math.PI * 2 / segs);
            float[] p0 = add(c, scale(dir2(u, w, a0), raio)), p1 = add(c, scale(dir2(u, w, a1), raio));
            quad(s, c, c, p0, p1, centro, centro, borda, borda);
        }
    }

    private static void quadrado(Sink s, float[] c, float[] u, float[] w, float r, float giro, int cor) {
        float[][] p = new float[4][];
        for (int k = 0; k < 4; k++) p[k] = add(c, scale(dir2(u, w, giro + (float) Math.PI / 4 + k * (float) Math.PI / 2), r));
        quad(s, p[0], p[1], p[2], p[3], cor, cor, cor, cor);
    }

    private static void quad(Sink s, float[] a, float[] b, float[] c, float[] d, int rgb) {
        int cor = 0xFF000000 | rgb;
        quad(s, a, b, c, d, cor, cor, cor, cor);
    }

    private static void quad(Sink s, float[] a, float[] b, float[] c, float[] d, int ca, int cb, int cc, int cd) {
        s.v(a[0], a[1], a[2], ca);
        s.v(b[0], b[1], b[2], cb);
        s.v(c[0], c[1], c[2], cc);
        s.v(d[0], d[1], d[2], cd);
    }

    /** Base (u, w) perpendicular a d, com u horizontal. */
    static float[][] base(float[] d) {
        float[] u = cross(d, new float[]{0, 1, 0});
        if (dot(u, u) < 1e-4f) u = new float[]{1, 0, 0};
        u = norm(u[0], u[1], u[2]);
        float[] w = cross(u, d);
        return new float[][]{u, w};
    }

    private static float[] dir2(float[] u, float[] w, float ang) {
        float c = (float) Math.cos(ang), s = (float) Math.sin(ang);
        return new float[]{u[0] * c + w[0] * s, u[1] * c + w[1] * s, u[2] * c + w[2] * s};
    }

    private static float[] v(float x, float y, float z) { return new float[]{x, y, z}; }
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
