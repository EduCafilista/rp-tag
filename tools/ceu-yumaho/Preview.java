import dev.rptag.yumaho.client.YuSkyGeometry;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Prévia do céu da Dimensão Branca usando o MESMO YuSkyGeometry do jogo.
 * Uso (a partir da raiz do projeto):
 *   javac -d /tmp/ceu src/main/java/dev/rptag/yumaho/client/YuSkyGeometry.java tools/ceu-yumaho/Preview.java
 *   java -Djava.awt.headless=true -cp /tmp/ceu Preview saida.png [yawGraus] [pitchGraus] [tempoTicks]
 */
public class Preview {
    static final int W = 960, H = 540;
    static final double FOV = Math.toRadians(70);
    static float[] cor = new float[W * H * 3];
    static double cy, sy, cp, sp, f;

    public static void main(String[] a) throws Exception {
        String out = a.length > 0 ? a[0] : "ceu.png";
        double yaw = Math.toRadians(a.length > 1 ? Double.parseDouble(a[1]) : 0);
        double pitch = Math.toRadians(a.length > 2 ? Double.parseDouble(a[2]) : 12);
        float t = a.length > 3 ? Float.parseFloat(a[3]) : 0f;
        cy = Math.cos(yaw); sy = Math.sin(yaw); cp = Math.cos(pitch); sp = Math.sin(pitch);
        f = (H / 2.0) / Math.tan(FOV / 2);

        List<float[]> vs = new ArrayList<>();
        YuSkyGeometry.build(t, (x, y, z, argb) -> vs.add(new float[]{x, y, z, Float.intBitsToFloat(argb)}));
        for (int i = 0; i + 3 < vs.size(); i += 4) {
            tri(vs.get(i), vs.get(i + 1), vs.get(i + 2));
            tri(vs.get(i), vs.get(i + 2), vs.get(i + 3));
        }
        chao();

        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < W * H; i++) {
            int r = clamp(cor[i * 3]), g = clamp(cor[i * 3 + 1]), b = clamp(cor[i * 3 + 2]);
            img.setRGB(i % W, i / W, (r << 16) | (g << 8) | b);
        }
        ImageIO.write(img, "png", new File(out));
        System.out.println("ok " + out + " (" + vs.size() / 4 + " quads)");
    }

    static int clamp(float v) { return Math.max(0, Math.min(255, Math.round(v * 255))); }

    /** mundo -> câmera (olhando para -Z, yaw gira para a direita, pitch para cima) */
    static double[] cam(double x, double y, double z) {
        double x1 = x * cy + z * sy, z1 = -x * sy + z * cy;          // yaw
        double y2 = y * cp + z1 * sp, z2 = -y * sp + z1 * cp;        // pitch
        return new double[]{x1, y2, -z2};                           // profundidade positiva para frente
    }

    static void tri(float[] a, float[] b, float[] c) {
        double[] pa = cam(a[0], a[1], a[2]), pb = cam(b[0], b[1], b[2]), pc = cam(c[0], c[1], c[2]);
        if (pa[2] < 0.5 || pb[2] < 0.5 || pc[2] < 0.5) return;
        double ax = W / 2.0 + pa[0] / pa[2] * f, ay = H / 2.0 - pa[1] / pa[2] * f;
        double bx = W / 2.0 + pb[0] / pb[2] * f, by = H / 2.0 - pb[1] / pb[2] * f;
        double cx = W / 2.0 + pc[0] / pc[2] * f, cyy = H / 2.0 - pc[1] / pc[2] * f;
        double area = (bx - ax) * (cyy - ay) - (by - ay) * (cx - ax);
        if (Math.abs(area) < 1e-9) return;
        int x0 = (int) Math.max(0, Math.floor(Math.min(ax, Math.min(bx, cx))));
        int x1 = (int) Math.min(W - 1, Math.ceil(Math.max(ax, Math.max(bx, cx))));
        int y0 = (int) Math.max(0, Math.floor(Math.min(ay, Math.min(by, cyy))));
        int y1 = (int) Math.min(H - 1, Math.ceil(Math.max(ay, Math.max(by, cyy))));
        int ca = Float.floatToRawIntBits(a[3]), cb = Float.floatToRawIntBits(b[3]), cc = Float.floatToRawIntBits(c[3]);
        for (int y = y0; y <= y1; y++)
            for (int x = x0; x <= x1; x++) {
                double px = x + 0.5, py = y + 0.5;
                double w0 = ((bx - px) * (cyy - py) - (by - py) * (cx - px)) / area;
                double w1 = ((cx - px) * (ay - py) - (cyy - py) * (ax - px)) / area;
                double w2 = 1 - w0 - w1;
                if (w0 < -1e-6 || w1 < -1e-6 || w2 < -1e-6) continue;
                blend(x, y, ca, cb, cc, w0, w1, w2);
            }
    }

    static void blend(int x, int y, int ca, int cb, int cc, double w0, double w1, double w2) {
        double al = (ch(ca, 24) * w0 + ch(cb, 24) * w1 + ch(cc, 24) * w2);
        if (al <= 0) return;
        int i = (y * W + x) * 3;
        for (int k = 0; k < 3; k++) {
            int sh = 16 - 8 * k;
            double v = ch(ca, sh) * w0 + ch(cb, sh) * w1 + ch(cc, sh) * w2;
            cor[i + k] = (float) (cor[i + k] * (1 - al) + v * al);
        }
    }

    static double ch(int argb, int sh) { return ((argb >>> sh) & 255) / 255.0; }

    /** chão de concreto amarelo (como a camada de cima da dimensão), com névoa amarela na distância */
    static void chao() {
        int nevoa = YuSkyGeometry.NEVOA;
        for (int y = 0; y < H; y++)
            for (int x = 0; x < W; x++) {
                double dx = (x + 0.5 - W / 2.0) / f, dy = -(y + 0.5 - H / 2.0) / f;
                // raio da câmera -> mundo (inverso de cam)
                double rz = -1;
                double y2 = dy * cp - rz * sp, z1 = dy * sp + rz * cp;    // desfaz pitch
                double wx = dx * cy - z1 * sy, wz = dx * sy + z1 * cy;    // desfaz yaw
                if (y2 >= -1e-4) continue;
                double tt = -1.62 / y2;                                   // olho a 1,62 do chão
                double px = wx * tt, pz = wz * tt, dist = Math.sqrt(px * px + pz * pz + 1.62 * 1.62);
                int bx = (int) Math.floor(px), bz = (int) Math.floor(pz);
                int base = ((bx + bz) & 1) == 0 ? 0xF7D31C : 0xF0C61A;
                double neb = Math.min(1, Math.max(0, (dist - 20) / 90));
                int i = (y * W + x) * 3;
                for (int k = 0; k < 3; k++) {
                    int sh = 16 - 8 * k;
                    cor[i + k] = (float) (((base >> sh) & 255) / 255.0 * (1 - neb) + ((nevoa >> sh) & 255) / 255.0 * neb);
                }
            }
    }
}
