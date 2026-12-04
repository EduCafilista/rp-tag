package dev.rptag.bastao.client;

/**
 * (5.78.26) Raios do Bastão Tecnológico — geometria pura (sem classes do Minecraft), para o jogo e a prévia
 * ({@code tools/bastao/Preview.java}) usarem o MESMO código. Desenha com mistura ADITIVA, sem cull (ChoqueRenderType):
 * cada raio = fita larga roxa fraca (brilho) + fita fina quase branca (miolo), sempre virada para a câmera.
 * Coordenadas no espaço do mundo relativo à câmera (a câmera está na origem).
 */
public final class ChoqueGeometry {
    private ChoqueGeometry() {}

    public interface Sink {
        void v(float x, float y, float z, int argb);
    }

    static final int ROXO = 0x9B5CFF, CIANO = 0x7FE8FF, MIOLO = 0xF4EEFF;

    /**
     * Raios andando pelo corpo (caixa x0..x1, y0..y1, z0..z1 relativa à câmera).
     * @param seed muda ~12x por segundo (os raios "pulam" de lugar)
     * @param forca 0..1 (some no fim)
     * @param n quantidade de raios
     */
    public static void corpo(Sink s, float x0, float y0, float z0, float x1, float y1, float z1, long seed, float forca, int n) {
        if (forca <= 0.01f) return;
        long r = seed * 0x9E3779B97F4A7C15L + 1;
        float w = x1 - x0, h = y1 - y0, d = z1 - z0;
        for (int k = 0; k < n; k++) {
            // começa num ponto da superfície e anda em zigue-zague grudado nela
            r = mix(r);
            float px = x0 + w * u(r), py = y0 + h * u(r >>> 8), pz = z0 + d * u(r >>> 16);
            int face = (int) ((r >>> 24) & 3);
            if (face == 0) px = x0 - 0.04f; else if (face == 1) px = x1 + 0.04f; else if (face == 2) pz = z0 - 0.04f; else pz = z1 + 0.04f;
            int segs = 5 + (int) ((r >>> 30) & 3);
            float[] xs = new float[segs + 1], ys = new float[segs + 1], zs = new float[segs + 1];
            xs[0] = px; ys[0] = py; zs[0] = pz;
            for (int i = 1; i <= segs; i++) {
                r = mix(r);
                px += (u(r) - 0.5f) * 0.45f;
                py += (u(r >>> 10) - 0.5f) * 0.55f;
                pz += (u(r >>> 20) - 0.5f) * 0.45f;
                // mantém perto da pele (até 6 cm fora da caixa)
                px = clampFora(px, x0, x1); pz = clampFora(pz, z0, z1);
                py = Math.max(y0, Math.min(y1, py));
                xs[i] = px; ys[i] = py; zs[i] = pz;
            }
            int cor = (k % 3 == 0) ? CIANO : ROXO;
            raio(s, xs, ys, zs, 0.06f, 0.018f, forca, cor);
        }
    }

    /** Raio entre dois pontos (com zigue-zague) — da pancada até cada alvo, ou do bastão. */
    public static void arco(Sink s, float ax, float ay, float az, float bx, float by, float bz, long seed, float forca, float amp) {
        if (forca <= 0.01f) return;
        int segs = 9;
        float[] xs = new float[segs + 1], ys = new float[segs + 1], zs = new float[segs + 1];
        long r = seed * 0x9E3779B97F4A7C15L + 7;
        for (int i = 0; i <= segs; i++) {
            float k = i / (float) segs;
            r = mix(r);
            float meio = (float) Math.sin(Math.PI * k) * amp;
            xs[i] = ax + (bx - ax) * k + (u(r) - 0.5f) * meio;
            ys[i] = ay + (by - ay) * k + (u(r >>> 12) - 0.5f) * meio;
            zs[i] = az + (bz - az) * k + (u(r >>> 24) - 0.5f) * meio;
        }
        raio(s, xs, ys, zs, 0.09f, 0.025f, forca, ROXO);
    }

    /** Anel elétrico no chão (centro relativo à câmera), raio atual r, com dentes de raio. */
    public static void anel(Sink s, float cx, float cy, float cz, float raio, long seed, float forca) {
        if (forca <= 0.01f || raio <= 0.05f) return;
        int n = 48;
        float[] xs = new float[n + 1], ys = new float[n + 1], zs = new float[n + 1];
        long r = seed * 31 + 3;
        for (int i = 0; i <= n; i++) {
            double a = Math.PI * 2 * i / n;
            r = mix(r);
            float rr = raio + (i == n ? 0 : (u(r) - 0.5f) * 0.35f);
            xs[i] = cx + (float) Math.cos(a) * rr;
            ys[i] = cy + 0.08f + (i == n ? 0 : u(r >>> 16) * 0.12f);
            zs[i] = cz + (float) Math.sin(a) * rr;
        }
        xs[n] = xs[0]; ys[n] = ys[0]; zs[n] = zs[0];
        raio(s, xs, ys, zs, 0.16f, 0.04f, forca, ROXO);
        // clarão no chão (disco aditivo)
        int seg = 32;
        int centro = argb(0.55f * forca, ROXO), borda = argb(0f, ROXO);
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
            quad(s, cx, cy + 0.05f, cz, cx, cy + 0.05f, cz,
                    cx + (float) Math.cos(a1) * raio, cy + 0.05f, cz + (float) Math.sin(a1) * raio,
                    cx + (float) Math.cos(a0) * raio, cy + 0.05f, cz + (float) Math.sin(a0) * raio, centro, centro, borda, borda);
        }
    }

    // ---------------------------------------------------------------- fita virada para a câmera (origem)
    private static void raio(Sink s, float[] xs, float[] ys, float[] zs, float largBrilho, float largMiolo, float forca, int cor) {
        for (int i = 0; i + 1 < xs.length; i++) {
            fita(s, xs[i], ys[i], zs[i], xs[i + 1], ys[i + 1], zs[i + 1], largBrilho, argb(0.55f * forca, cor));
            fita(s, xs[i], ys[i], zs[i], xs[i + 1], ys[i + 1], zs[i + 1], largMiolo, argb(1f * forca, MIOLO));
        }
    }

    private static void fita(Sink s, float ax, float ay, float az, float bx, float by, float bz, float w, int cor) {
        float dx = bx - ax, dy = by - ay, dz = bz - az;
        float mx = (ax + bx) * 0.5f, my = (ay + by) * 0.5f, mz = (az + bz) * 0.5f; // vetor até a câmera = -m
        float px = dy * (-mz) - dz * (-my), py = dz * (-mx) - dx * (-mz), pz = dx * (-my) - dy * (-mx);
        float l = (float) Math.sqrt(px * px + py * py + pz * pz);
        if (l < 1e-6f) return;
        px *= w / l; py *= w / l; pz *= w / l;
        int zero = cor & 0x00FFFFFF;
        quad(s, ax - px, ay - py, az - pz, bx - px, by - py, bz - pz, bx, by, bz, ax, ay, az, zero, zero, cor, cor);
        quad(s, ax, ay, az, bx, by, bz, bx + px, by + py, bz + pz, ax + px, ay + py, az + pz, cor, cor, zero, zero);
    }

    private static void quad(Sink s, float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3, int c0, int c1, int c2, int c3) {
        s.v(x0, y0, z0, c0); s.v(x1, y1, z1, c1); s.v(x2, y2, z2, c2); s.v(x3, y3, z3, c3);
    }

    private static float clampFora(float v, float a, float b) { return Math.max(a - 0.06f, Math.min(b + 0.06f, v)); }
    private static long mix(long x) { x ^= x >>> 33; x *= 0xff51afd7ed558ccdL; x ^= x >>> 33; x *= 0xc4ceb9fe1a85ec53L; x ^= x >>> 33; return x; }
    private static float u(long x) { return (x & 0xFFFFFF) / (float) 0x1000000; }

    static int argb(float a, int rgb) {
        int al = Math.round(Math.max(0f, Math.min(1f, a)) * 255f);
        return (al << 24) | (rgb & 0xFFFFFF);
    }
}
