import dev.rptag.bastao.client.ChoqueGeometry;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * Prévia dos raios do Bastão usando o MESMO ChoqueGeometry do jogo (aditivo). Câmera na origem.
 *   javac -d /tmp/bas src/main/java/dev/rptag/bastao/client/ChoqueGeometry.java tools/bastao/Preview.java
 *   java -cp /tmp/bas Preview saida.png corpo|pancada seed
 */
public class Preview {
    static final int W = 960, H = 540;
    static float[] buf = new float[W * H * 3];
    static double pitch;

    public static void main(String[] a) throws Exception {
        String modo = a[1];
        long seed = Long.parseLong(a[2]);
        pitch = modo.equals("corpo") ? 0 : Math.toRadians(35);
        for (int i = 0; i < W * H; i++) { buf[i * 3] = 0.16f; buf[i * 3 + 1] = 0.16f; buf[i * 3 + 2] = 0.2f; }
        java.util.List<float[]> vs = new java.util.ArrayList<>();
        ChoqueGeometry.Sink s = (x, y, z, c) -> vs.add(new float[]{x, y, z, Float.intBitsToFloat(c)});
        if (modo.equals("corpo")) {
            caixa(-0.3, -1.2, -3.0, 0.3, 0.6, -2.4, 0x4A4A55);
            ChoqueGeometry.corpo(s, -0.3f, -1.2f, -3.0f, 0.3f, 0.6f, -2.4f, seed, 1f, 6);
        } else {
            chao(-1.6);
            caixa(1.6, -1.6, -6.0, 2.2, 0.2, -5.4, 0x4A4A55);
            caixa(-2.6, -1.6, -5.0, -2.0, 0.2, -4.4, 0x4A4A55);
            ChoqueGeometry.anel(s, 0f, -1.6f, -5.5f, 3.2f, seed, 1f);
            ChoqueGeometry.arco(s, 0f, -1.4f, -5.5f, 1.9f, -0.6f, -5.7f, seed + 1, 1f, 0.6f);
            ChoqueGeometry.arco(s, 0f, -1.4f, -5.5f, -2.3f, -0.6f, -4.7f, seed + 2, 1f, 0.6f);
            ChoqueGeometry.corpo(s, 1.6f, -1.6f, -6.0f, 2.2f, 0.2f, -5.4f, seed + 3, 1f, 4);
            ChoqueGeometry.corpo(s, -2.6f, -1.6f, -5.0f, -2.0f, 0.2f, -4.4f, seed + 4, 1f, 4);
        }
        for (int i = 0; i + 3 < vs.size(); i += 4) { tri(vs.get(i), vs.get(i + 1), vs.get(i + 2), false); tri(vs.get(i), vs.get(i + 2), vs.get(i + 3), false); }
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < W * H; i++) img.setRGB(i % W, i / W, (cl(buf[i * 3]) << 16) | (cl(buf[i * 3 + 1]) << 8) | cl(buf[i * 3 + 2]));
        ImageIO.write(img, "png", new File(a[0]));
    }

    static int cl(float v) { return Math.max(0, Math.min(255, Math.round(v * 255))); }

    static double[] proj(double x, double y, double z) {
        double y2 = y * Math.cos(pitch) - z * Math.sin(pitch), z2 = y * Math.sin(pitch) + z * Math.cos(pitch);
        double f = (H / 2.0) / Math.tan(Math.toRadians(35));
        return new double[]{W / 2.0 + x / -z2 * f, H / 2.0 - y2 / -z2 * f, -z2};
    }

    static void chao(double y) {
        for (int gx = -8; gx < 8; gx++) for (int gz = -12; gz < 0; gz++) {
            int c = 0xFF000000 | (((gx + gz) & 1) == 0 ? 0x2E3B2A : 0x334230);
            float f = Float.intBitsToFloat(c);
            float[] a = {gx, (float) y, gz, f}, b = {gx + 1, (float) y, gz, f}, cc = {gx + 1, (float) y, gz + 1, f}, d = {gx, (float) y, gz + 1, f};
            tri(a, b, cc, true); tri(a, cc, d, true);
        }
    }

    static void caixa(double x0, double y0, double z0, double x1, double y1, double z1, int cor) {
        float f = Float.intBitsToFloat(0xFF000000 | cor);
        float[] a = {(float) x0, (float) y0, (float) z1, f}, b = {(float) x1, (float) y0, (float) z1, f}, c = {(float) x1, (float) y1, (float) z1, f}, d = {(float) x0, (float) y1, (float) z1, f};
        tri(a, b, c, true); tri(a, c, d, true);
    }

    static void tri(float[] a, float[] b, float[] c, boolean solido) {
        double[] pa = proj(a[0], a[1], a[2]), pb = proj(b[0], b[1], b[2]), pc = proj(c[0], c[1], c[2]);
        if (pa[2] < 0.2 || pb[2] < 0.2 || pc[2] < 0.2) return;
        double area = (pb[0] - pa[0]) * (pc[1] - pa[1]) - (pb[1] - pa[1]) * (pc[0] - pa[0]);
        if (Math.abs(area) < 1e-9) return;
        int x0 = (int) Math.max(0, Math.floor(Math.min(pa[0], Math.min(pb[0], pc[0])))), x1 = (int) Math.min(W - 1, Math.ceil(Math.max(pa[0], Math.max(pb[0], pc[0]))));
        int y0 = (int) Math.max(0, Math.floor(Math.min(pa[1], Math.min(pb[1], pc[1])))), y1 = (int) Math.min(H - 1, Math.ceil(Math.max(pa[1], Math.max(pb[1], pc[1]))));
        int ca = Float.floatToRawIntBits(a[3]), cb = Float.floatToRawIntBits(b[3]), cc = Float.floatToRawIntBits(c[3]);
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) {
            double px = x + .5, py = y + .5;
            double w0 = ((pb[0] - px) * (pc[1] - py) - (pb[1] - py) * (pc[0] - px)) / area, w1 = ((pc[0] - px) * (pa[1] - py) - (pc[1] - py) * (pa[0] - px)) / area, w2 = 1 - w0 - w1;
            if (w0 < -1e-6 || w1 < -1e-6 || w2 < -1e-6) continue;
            double al = ch(ca, 24) * w0 + ch(cb, 24) * w1 + ch(cc, 24) * w2;
            int i = (y * W + x) * 3;
            for (int k = 0; k < 3; k++) {
                int sh = 16 - 8 * k;
                double v = ch(ca, sh) * w0 + ch(cb, sh) * w1 + ch(cc, sh) * w2;
                buf[i + k] = solido ? (float) v : (float) Math.min(1.0, buf[i + k] + v * al);
            }
        }
    }

    static double ch(int c, int sh) { return ((c >>> sh) & 255) / 255.0; }
}
