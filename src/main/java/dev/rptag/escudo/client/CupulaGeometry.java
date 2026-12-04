package dev.rptag.escudo.client;

/**
 * (5.78.25) Cúpula vermelha do Escudo — geometria pura (sem classes do Minecraft).
 *
 * <p>Gera quads (4 vértices, cor ARGB por vértice) relativos ao CENTRO da cúpula (no chão). O cliente desenha
 * com um render type aditivo, sem cull e sem gravar profundidade ({@code CupulaRenderType}); a prévia em
 * {@code tools/cupula/Preview.java} usa esta MESMA classe.
 *
 * <p>Camadas: véu com "fresnel" (mais forte na borda vista de lado), malha de energia girando, anéis que sobem,
 * anel no chão, ondas onde a cúpula foi atingida, piscar quando está fraca, estouro ao quebrar.
 * Malha da esfera pré-calculada uma vez (só multiplicações por frame).
 */
public final class CupulaGeometry {
    private CupulaGeometry() {}

    public interface Sink {
        void v(float x, float y, float z, int argb);
    }

    /** Estado de um frame. Ângulos/direções em espaço local (centro da cúpula no chão = origem). */
    public static final class Frame {
        public float raio = 3.5f;
        public float t;                 // segundos desde que nasceu
        public float nascer = 1f;       // 0..1 (cresce do chão)
        public float vida = 1f;         // hp / max
        public float sumir = 0f;        // 0..1 (estouro ao quebrar / sumiço ao expirar)
        public boolean quebrou;
        public float camX, camY = 1.6f, camZ = 8f; // câmera relativa ao centro
        /** golpes: {dx, dy, dz, idade em s} (direção unitária a partir do centro). */
        public float[][] golpes = new float[0][];
    }

    static final int LAT = 14, LON = 44;
    private static final float[][] UX = new float[LAT + 1][LON + 1], UY = new float[LAT + 1][LON + 1], UZ = new float[LAT + 1][LON + 1];

    static {
        for (int i = 0; i <= LAT; i++) {
            double el = Math.PI / 2 * i / LAT;
            for (int j = 0; j <= LON; j++) {
                double az = Math.PI * 2 * j / LON;
                UX[i][j] = (float) (Math.cos(el) * Math.cos(az));
                UY[i][j] = (float) Math.sin(el);
                UZ[i][j] = (float) (Math.cos(el) * Math.sin(az));
            }
        }
    }

    // paleta (vermelho; aditivo: o alfa multiplica a cor)
    static final int VERMELHO = 0xFF2238, ESCURO = 0xB0101E, CLARO = 0xFF8A8A, BRANCO = 0xFFE6E6;

    public static void build(Frame f, Sink s) {
        float k = ease(Math.min(1f, f.nascer));
        float r = f.raio * (1f + (f.quebrou ? 0.22f : 0.04f) * f.sumir);
        float alfaGeral = (1f - f.sumir) * (0.35f + 0.65f * k);
        if (alfaGeral <= 0.003f) return;
        float fraca = f.vida < 0.35f ? (0.72f + 0.28f * (float) Math.sin(f.t * 23.0) * (float) Math.sin(f.t * 7.3 + 1)) : 1f;
        alfaGeral *= fraca;
        int base = f.vida < 0.35f ? mix(ESCURO, VERMELHO, f.vida / 0.35f) : VERMELHO;
        if (f.quebrou && f.sumir > 0) base = mix(base, BRANCO, Math.min(1f, f.sumir * 2.5f) * (1f - f.sumir));

        veu(f, s, r, k, alfaGeral, base);
        malha(f, s, r, k, alfaGeral, base);
        aneisSubindo(f, s, r, k, alfaGeral, base);
        anelChao(f, s, r, alfaGeral, base);
    }

    // ---------------------------------------------------------------- véu
    private static void veu(Frame f, Sink s, float r, float k, float ag, int base) {
        for (int i = 0; i < LAT; i++)
            for (int j = 0; j < LON; j++) {
                vVeu(f, s, r, k, ag, base, i, j);
                vVeu(f, s, r, k, ag, base, i, j + 1);
                vVeu(f, s, r, k, ag, base, i + 1, j + 1);
                vVeu(f, s, r, k, ag, base, i + 1, j);
            }
    }

    private static void vVeu(Frame f, Sink s, float r, float k, float ag, int base, int i, int j) {
        float nx = UX[i][j], ny = UY[i][j], nz = UZ[i][j];
        float x = nx * r, y = ny * r * k, z = nz * r;
        float fr = fresnel(f, x, y, z, nx, ny, nz);
        float a = (0.05f + 0.42f * fr * fr * fr) * ag;
        a += golpe(f, nx, ny, nz) * 0.75f * ag;
        // a base (perto do chão) um pouco mais forte
        a += (1f - ny) * (1f - ny) * 0.06f * ag;
        s.v(x, y, z, argb(a, golpe(f, nx, ny, nz) > 0.3f ? mix(base, CLARO, 0.6f) : base));
    }

    // ---------------------------------------------------------------- malha (losangos girando)
    private static void malha(Frame f, Sink s, float r, float k, float ag, int base) {
        float giro = f.t * 0.18f;
        int meridianos = 18;
        float larg = 0.035f * r;
        float r2 = r * 1.002f;
        // meridianos inclinados para os dois lados = trama de losangos
        for (int lado = -1; lado <= 1; lado += 2)
            for (int m = 0; m < meridianos; m++) {
                float az0 = (float) (m * Math.PI * 2 / meridianos) + giro * lado;
                float px = 0, py = 0, pz = 0;
                boolean primeiro = true;
                for (int i = 0; i <= 10; i++) {
                    float el = (float) (Math.PI / 2 * 0.92 * i / 10);
                    float az = az0 + lado * el * 0.9f;
                    float cx = (float) (Math.cos(el) * Math.cos(az)), cy = (float) Math.sin(el), cz = (float) (Math.cos(el) * Math.sin(az));
                    float x = cx * r2, y = cy * r2 * k, z = cz * r2;
                    if (!primeiro) {
                        float fr = fresnel(f, x, y, z, cx, cy, cz);
                        float a = (0.10f + 0.30f * fr) * ag * (1f - cy * 0.55f) + golpe(f, cx, cy, cz) * 0.6f * ag;
                        fita(s, px, py, pz, x, y, z, cx, cy, cz, larg, argb(a, mix(base, CLARO, 0.25f)));
                    }
                    px = x; py = y; pz = z;
                    primeiro = false;
                }
            }
    }

    // ---------------------------------------------------------------- anéis que sobem
    private static void aneisSubindo(Frame f, Sink s, float r, float k, float ag, int base) {
        for (int n = 0; n < 3; n++) {
            float h = frac(f.t * 0.32f + n / 3f);
            float el = (float) Math.asin(h * 0.96f);
            float ce = (float) Math.cos(el), se = (float) Math.sin(el);
            float a = (float) Math.sin(Math.PI * h) * 0.55f * ag;
            float esp = 0.05f * r;
            for (int j = 0; j < LON; j++) {
                float a0 = (float) (j * Math.PI * 2 / LON), a1 = (float) ((j + 1) * Math.PI * 2 / LON);
                float rr = r * 1.004f;
                float x0 = ce * (float) Math.cos(a0) * rr, z0 = ce * (float) Math.sin(a0) * rr;
                float x1 = ce * (float) Math.cos(a1) * rr, z1 = ce * (float) Math.sin(a1) * rr;
                float y = se * rr * k;
                int c = argb(a, mix(base, CLARO, 0.45f)), c0 = argb(0, base);
                quad(s, x0, y - esp, z0, x1, y - esp, z1, x1, y, z1, x0, y, z0, c0, c0, c, c);
                quad(s, x0, y, z0, x1, y, z1, x1, y + esp, z1, x0, y + esp, z0, c, c, c0, c0);
            }
        }
    }

    // ---------------------------------------------------------------- anel no chão
    private static void anelChao(Frame f, Sink s, float r, float ag, int base) {
        float pulso = 0.75f + 0.25f * (float) Math.sin(f.t * 3.0);
        float y = 0.03f;
        for (int j = 0; j < LON; j++) {
            float a0 = (float) (j * Math.PI * 2 / LON), a1 = (float) ((j + 1) * Math.PI * 2 / LON);
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            int forte = argb(0.85f * pulso * ag, mix(base, CLARO, 0.35f)), zero = argb(0, base), fraco = argb(0.10f * ag, base);
            float ri = r - 0.45f, rm = r - 0.06f, re = r + 0.12f;
            quad(s, c0 * ri, y, s0 * ri, c1 * ri, y, s1 * ri, c1 * rm, y, s1 * rm, c0 * rm, y, s0 * rm, zero, zero, forte, forte);
            quad(s, c0 * rm, y, s0 * rm, c1 * rm, y, s1 * rm, c1 * re, y, s1 * re, c0 * re, y, s0 * re, forte, forte, zero, zero);
            // chão de dentro levemente tingido
            quad(s, 0, y, 0, 0, y, 0, c1 * ri, y, s1 * ri, c0 * ri, y, s0 * ri, fraco, fraco, zero, zero);
        }
    }

    // ---------------------------------------------------------------- auxiliares
    /** 1 nas bordas (vista de lado), 0 de frente. */
    private static float fresnel(Frame f, float x, float y, float z, float nx, float ny, float nz) {
        float vx = f.camX - x, vy = f.camY - y, vz = f.camZ - z;
        float l = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (l < 1e-4f) return 0f;
        float d = Math.abs((vx * nx + vy * ny + vz * nz) / l);
        return 1f - d;
    }

    /** Brilho das ondas dos golpes neste ponto da superfície. */
    private static float golpe(Frame f, float nx, float ny, float nz) {
        float total = 0f;
        for (float[] g : f.golpes) {
            float idade = g[3];
            if (idade > 0.9f) continue;
            float dot = Math.max(-1f, Math.min(1f, nx * g[0] + ny * g[1] + nz * g[2]));
            float ang = (float) Math.acos(dot);
            float frente = idade * 2.6f;                         // raio da onda (radianos)
            float onda = Math.max(0f, 1f - Math.abs(ang - frente) / 0.22f);
            float clarao = idade < 0.18f ? Math.max(0f, 1f - ang / 0.5f) * (1f - idade / 0.18f) : 0f;
            total += (onda * onda + clarao) * (1f - idade / 0.9f);
        }
        return Math.min(1.5f, total);
    }

    /** Fita fina entre dois pontos, "deitada" na superfície (normal n). */
    private static void fita(Sink s, float ax, float ay, float az, float bx, float by, float bz,
                             float nx, float ny, float nz, float w, int cor) {
        float dx = bx - ax, dy = by - ay, dz = bz - az;
        float px = dy * nz - dz * ny, py = dz * nx - dx * nz, pz = dx * ny - dy * nx;
        float l = (float) Math.sqrt(px * px + py * py + pz * pz);
        if (l < 1e-5f) return;
        px *= w / l; py *= w / l; pz *= w / l;
        int zero = cor & 0x00FFFFFF;
        quad(s, ax - px, ay - py, az - pz, bx - px, by - py, bz - pz, bx, by, bz, ax, ay, az, zero, zero, cor, cor);
        quad(s, ax, ay, az, bx, by, bz, bx + px, by + py, bz + pz, ax + px, ay + py, az + pz, cor, cor, zero, zero);
    }

    private static void quad(Sink s, float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3, int c0, int c1, int c2, int c3) {
        s.v(x0, y0, z0, c0);
        s.v(x1, y1, z1, c1);
        s.v(x2, y2, z2, c2);
        s.v(x3, y3, z3, c3);
    }

    static float ease(float k) { return 1f - (1f - k) * (1f - k) * (1f - k); }
    static float frac(float v) { return v - (float) Math.floor(v); }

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
}
