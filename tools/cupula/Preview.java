import dev.rptag.escudo.client.CupulaGeometry;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * Prévia da cúpula do Escudo usando o MESMO CupulaGeometry do jogo (mistura aditiva, sem profundidade).
 *   javac -d /tmp/cup src/main/java/dev/rptag/escudo/client/CupulaGeometry.java tools/cupula/Preview.java
 *   java -cp /tmp/cup Preview saida.png camX camY camZ tempo vida [golpeIdade] [sumir]
 */
public class Preview {
    static final int W = 960, H = 540;
    static float[] buf = new float[W * H * 3];
    static double ex, ey, ez, fx, fy, fz, rx, ry, rz, ux, uy, uz, foc;

    public static void main(String[] a) throws Exception {
        float cx = Float.parseFloat(a[1]), cy = Float.parseFloat(a[2]), cz = Float.parseFloat(a[3]);
        CupulaGeometry.Frame f = new CupulaGeometry.Frame();
        f.t = Float.parseFloat(a[4]);
        f.vida = Float.parseFloat(a[5]);
        f.camX = cx; f.camY = cy; f.camZ = cz;
        if (a.length > 6 && Float.parseFloat(a[6]) >= 0) {
            float[] d = {0.55f, 0.35f, 0.76f};
            float l = (float) Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
            f.golpes = new float[][]{{d[0] / l, d[1] / l, d[2] / l, Float.parseFloat(a[6])}};
        }
        if (a.length > 7) { f.sumir = Float.parseFloat(a[7]); f.quebrou = true; }
        // câmera olhando para (0, 1.3, 0)
        ex = cx; ey = cy; ez = cz;
        fx = -cx; fy = 1.3 - cy; fz = -cz;
        double l = Math.sqrt(fx * fx + fy * fy + fz * fz); fx /= l; fy /= l; fz /= l;
        rx = -fz; ry = 0; rz = fx; l = Math.sqrt(rx * rx + rz * rz); rx /= l; rz /= l;
        ux = ry * fz - rz * fy; uy = rz * fx - rx * fz; uz = rx * fy - ry * fx;
        foc = (H / 2.0) / Math.tan(Math.toRadians(35));
        fundo();
        caixa(-0.9, 0, -0.3, 0.6, 1.8, 0x3A5A8C);   // "jogador" dentro
        caixa(0.8, 0, 0.6, 0.6, 1.8, 0x8C5A3A);
        caixa(5.5, 0, 1.0, 0.6, 1.8, 0x4A7A3A);    // "jogador" de fora
        java.util.List<float[]> vs = new java.util.ArrayList<>();
        CupulaGeometry.build(f, (x, y, z, c) -> vs.add(new float[]{x, y, z, Float.intBitsToFloat(c)}));
        for (int i = 0; i + 3 < vs.size(); i += 4) {
            tri(vs.get(i), vs.get(i + 1), vs.get(i + 2));
            tri(vs.get(i), vs.get(i + 2), vs.get(i + 3));
        }
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < W * H; i++)
            img.setRGB(i % W, i / W, (cl(buf[i * 3]) << 16) | (cl(buf[i * 3 + 1]) << 8) | cl(buf[i * 3 + 2]));
        ImageIO.write(img, "png", new File(a[0]));
        System.out.println("quads=" + vs.size() / 4);
    }

    static int cl(float v) { return Math.max(0, Math.min(255, Math.round(v * 255))); }

    static double[] proj(double x, double y, double z) {
        double dx = x - ex, dy = y - ey, dz = z - ez;
        double cx = dx * rx + dy * ry + dz * rz, cy = dx * ux + dy * uy + dz * uz, cz = dx * fx + dy * fy + dz * fz;
        return new double[]{W / 2.0 + cx / cz * foc, H / 2.0 - cy / cz * foc, cz};
    }

    static void fundo() {
        for (int y = 0; y < H; y++)
            for (int x = 0; x < W; x++) {
                double px = (x + 0.5 - W / 2.0) / foc, py = -(y + 0.5 - H / 2.0) / foc;
                double dx = fx + rx * px + ux * py, dy = fy + ry * px + uy * py, dz = fz + rz * px + uz * py;
                int i = (y * W + x) * 3;
                if (dy >= 0) { buf[i] = 0.45f; buf[i + 1] = 0.62f; buf[i + 2] = 0.9f; continue; }
                double t = -ey / dy, gx = ex + dx * t, gz = ez + dz * t;
                boolean xa = (((int) Math.floor(gx) + (int) Math.floor(gz)) & 1) == 0;
                double neb = Math.min(1, Math.max(0, (t - 12) / 40));
                float g = xa ? 0.36f : 0.33f;
                buf[i] = (float) (0.2 * (1 - neb) + 0.45 * neb); buf[i + 1] = (float) (g * (1 - neb) + 0.62 * neb); buf[i + 2] = (float) (0.12 * (1 - neb) + 0.9 * neb);
            }
    }

    /** caixa sólida simples (só a face da frente e a de cima, pintor). */
    static void caixa(double x, double y, double z, double w, double h, int cor) {
        double[][] p = {{x - w / 2, y, z + w / 2}, {x + w / 2, y, z + w / 2}, {x + w / 2, y + h, z + w / 2}, {x - w / 2, y + h, z + w / 2}};
        int c = 0xFF000000 | cor;
        float cf = Float.intBitsToFloat(c);
        float[][] v = new float[4][];
        for (int k = 0; k < 4; k++) v[k] = new float[]{(float) p[k][0], (float) p[k][1], (float) p[k][2], cf};
        solido = true;
        tri(v[0], v[1], v[2]);
        tri(v[0], v[2], v[3]);
        solido = false;
    }

    static boolean solido;

    static void tri(float[] a, float[] b, float[] c) {
        double[] pa = proj(a[0], a[1], a[2]), pb = proj(b[0], b[1], b[2]), pc = proj(c[0], c[1], c[2]);
        if (pa[2] < 0.2 || pb[2] < 0.2 || pc[2] < 0.2) return;
        double area = (pb[0] - pa[0]) * (pc[1] - pa[1]) - (pb[1] - pa[1]) * (pc[0] - pa[0]);
        if (Math.abs(area) < 1e-9) return;
        int x0 = (int) Math.max(0, Math.floor(Math.min(pa[0], Math.min(pb[0], pc[0]))));
        int x1 = (int) Math.min(W - 1, Math.ceil(Math.max(pa[0], Math.max(pb[0], pc[0]))));
        int y0 = (int) Math.max(0, Math.floor(Math.min(pa[1], Math.min(pb[1], pc[1]))));
        int y1 = (int) Math.min(H - 1, Math.ceil(Math.max(pa[1], Math.max(pb[1], pc[1]))));
        int ca = Float.floatToRawIntBits(a[3]), cb = Float.floatToRawIntBits(b[3]), cc = Float.floatToRawIntBits(c[3]);
        for (int y = y0; y <= y1; y++)
            for (int x = x0; x <= x1; x++) {
                double px = x + .5, py = y + .5;
                double w0 = ((pb[0] - px) * (pc[1] - py) - (pb[1] - py) * (pc[0] - px)) / area;
                double w1 = ((pc[0] - px) * (pa[1] - py) - (pc[1] - py) * (pa[0] - px)) / area;
                double w2 = 1 - w0 - w1;
                if (w0 < -1e-6 || w1 < -1e-6 || w2 < -1e-6) continue;
                double al = ch(ca, 24) * w0 + ch(cb, 24) * w1 + ch(cc, 24) * w2;
                int i = (y * W + x) * 3;
                for (int k = 0; k < 3; k++) {
                    int sh = 16 - 8 * k;
                    double v = ch(ca, sh) * w0 + ch(cb, sh) * w1 + ch(cc, sh) * w2;
                    buf[i + k] = solido ? (float) v : (float) (buf[i + k] * (1 - al) + v * al); // translúcido normal, como no jogo
                }
            }
    }

    static double ch(int c, int sh) { return ((c >>> sh) & 255) / 255.0; }
}
