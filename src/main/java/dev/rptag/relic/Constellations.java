package dev.rptag.relic;

/**
 * Constelação de cada runa: estrelas em coordenadas 0..1 (y para baixo), ligadas na ordem do vetor.
 * Origem = sol (octógono), Sangue = gota, Orgulho = coroa, Memória = olho, Conflito = raio,
 * Sacrifício = cruz, Eternidade = estrela {8/3}.
 */
public final class Constellations {
    public static final float[][][] POINTS = new float[7][][];
    public static final boolean[] CLOSED = {true, true, true, true, false, true, true};

    static {
        POINTS[0] = polygon(8, 0.38f, -Math.PI / 2, 1);
        POINTS[1] = new float[][]{{.50f, .07f}, {.68f, .38f}, {.77f, .60f}, {.66f, .83f}, {.50f, .93f}, {.34f, .83f}, {.23f, .60f}, {.32f, .38f}};
        POINTS[2] = new float[][]{{.12f, .78f}, {.12f, .32f}, {.32f, .55f}, {.50f, .18f}, {.68f, .55f}, {.88f, .32f}, {.88f, .78f}};
        POINTS[3] = new float[][]{{.07f, .50f}, {.28f, .30f}, {.50f, .23f}, {.72f, .30f}, {.93f, .50f}, {.72f, .70f}, {.50f, .77f}, {.28f, .70f}};
        POINTS[4] = new float[][]{{.62f, .05f}, {.30f, .50f}, {.52f, .52f}, {.36f, .95f}, {.74f, .42f}, {.52f, .40f}};
        POINTS[5] = new float[][]{{.42f, .08f}, {.58f, .08f}, {.58f, .36f}, {.90f, .36f}, {.90f, .52f}, {.58f, .52f}, {.58f, .92f}, {.42f, .92f}, {.42f, .52f}, {.10f, .52f}, {.10f, .36f}, {.42f, .36f}};
        POINTS[6] = polygon(8, 0.42f, -Math.PI / 2, 3);
    }

    /** n pontos num círculo, visitados de "step" em "step" (step 3 em 8 pontos = estrela {8/3}). */
    private static float[][] polygon(int n, float r, double start, int step) {
        float[][] p = new float[n][2];
        for (int i = 0; i < n; i++) {
            double a = start + Math.PI * 2 * ((i * step) % n) / n;
            p[i][0] = 0.5f + (float) Math.cos(a) * r;
            p[i][1] = 0.5f + (float) Math.sin(a) * r;
        }
        return p;
    }

    private Constellations() {}
}
