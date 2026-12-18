package dev.rptag.client;

/** (4.2.0) Junta a cor (JPEG _c) e o alfa (JPEG _a, cinza) no formato do NativeImage (ABGR). */
public final class FxCor {
    private FxCor() {}

    /** rgb = 0xRRGGBB (bits altos ignorados), alfa 0..255 -> 0xAABBGGRR. */
    public static int abgr(int rgb, int alfa) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        return ((alfa & 0xFF) << 24) | (b << 16) | (g << 8) | r;
    }

    /**
     * (4.2.0) Versao RAPIDA direto do raster (sem getRGB, que custava ~35 ms/quadro):
     * bgr = bytes do JPEG de cor (TYPE_3BYTE_BGR), cinza = bytes do JPEG de alfa
     * (TYPE_BYTE_GRAY); saida[i] = ABGR do pixel i.
     */
    public static void abgrDeRaster(byte[] bgr, byte[] cinza, int[] saida) {
        for (int i = 0, j = 0; i < saida.length; i++, j += 3) {
            saida[i] = ((cinza[i] & 0xFF) << 24) | ((bgr[j] & 0xFF) << 16) | ((bgr[j + 1] & 0xFF) << 8) | (bgr[j + 2] & 0xFF);
        }
    }

    /**
     * (5.78.36) Amplia uma máscara em tons de cinza (bilinear, ponto fixo 16.16).
     * Usada pelos vídeos dos avisos: a máscara de alfa vem em meia resolução no jar.
     */
    public static byte[] ampliarCinza(byte[] src, int sw, int sh, int w, int h) {
        byte[] out = new byte[w * h];
        int fx = (int) (((long) (sw - 1) << 16) / Math.max(1, w - 1));
        int fy = (int) (((long) (sh - 1) << 16) / Math.max(1, h - 1));
        for (int y = 0, i = 0; y < h; y++) {
            int sy = y * fy, y0 = sy >>> 16, ty = sy & 0xFFFF, y1 = Math.min(sh - 1, y0 + 1);
            int r0 = y0 * sw, r1 = y1 * sw;
            for (int x = 0; x < w; x++, i++) {
                int sx = x * fx, x0 = sx >>> 16, tx = sx & 0xFFFF, x1 = Math.min(sw - 1, x0 + 1);
                int a = src[r0 + x0] & 0xFF, b = src[r0 + x1] & 0xFF, c = src[r1 + x0] & 0xFF, d = src[r1 + x1] & 0xFF;
                int top = a + (((b - a) * tx) >> 16), bot = c + (((d - c) * tx) >> 16);
                out[i] = (byte) (top + (((bot - top) * ty) >> 16));
            }
        }
        return out;
    }
}
