import dev.rptag.client.AvisoAura;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * Prévia da caixa do /rp admin avisar com as auras Eufrates e ?????, usando o MESMO AvisoAura do jogo.
 * A caixa repete as medidas/cores de ClientEffects.desenhaAvisoCaixa (escala de GUI 3, 1920x1080).
 *   javac -d /tmp/aura src/main/java/dev/rptag/client/AvisoAura.java tools/avisos-aura/Preview.java
 *   java -cp /tmp/aura Preview saida.png "Eufrates: texto" 3000
 */
public class Preview {
    static final int GW = 640, GH = 360, SC = 3;
    static BufferedImage img;

    public static void main(String[] a) throws Exception {
        String texto = a[1];
        long ms = Long.parseLong(a[2]);
        img = new BufferedImage(GW * SC, GH * SC, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        // fundo: céu e grama (só para ver a transparência)
        for (int y = 0; y < GH * SC; y++) {
            float k = y / (float) (GH * SC);
            g.setColor(y < GH * SC * 0.6 ? new Color(0.45f + 0.2f * k, 0.66f + 0.15f * k, 0.98f) : new Color(0.33f, 0.6f, 0.24f));
            g.fillRect(0, y, GW * SC, 1);
        }
        int estilo = AvisoAura.estiloDoTexto(texto);
        Font font = new Font("DejaVu Sans Mono", Font.BOLD, 9);
        FontMetrics fm = g.getFontMetrics(font);
        float escala = 1.25f;
        int maxW = Math.max(120, GW - 48);
        int largura = fm.stringWidth(texto);
        int boxW = Math.min(maxW, Math.round(largura * escala)) + 26;
        int boxH = Math.round(12 * escala) + 12;
        int boxX = (GW - boxW) / 2, boxY = GH - 70 - boxH;
        float vis = 1f;
        AvisoAura.Filler f = Preview::fill;
        AvisoAura.desenha(f, estilo, boxX, boxY, boxW, boxH, vis, ms);
        fill(boxX + 3, boxY + 4, boxX + boxW + 3, boxY + boxH + 4, 90 << 24);
        fill(boxX - 1, boxY - 1, boxX + boxW + 1, boxY + boxH + 1, (200 << 24) | 0x0A0D16);
        fill(boxX, boxY, boxX + boxW, boxY + boxH, (185 << 24) | 0x0B0E15);
        fill(boxX + 2, boxY + 1, boxX + boxW - 2, boxY + 2, (36 << 24) | 0xFFFFFF);
        int accent = AvisoAura.corNome(estilo, ms);
        fill(boxX, boxY, boxX + 3, boxY + boxH, accent);
        // texto (nome colorido + resto branco), com sombra como no jogo
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g.setFont(font.deriveFont(9f * escala * SC));
        int pi = texto.indexOf(':');
        String nome = pi >= 0 ? texto.substring(0, pi + 1) : "", resto = pi >= 0 ? texto.substring(pi + 1) : texto;
        int tx = (boxX + 14) * SC, ty = Math.round((boxY + 7 + 7 * escala) * SC);
        int sh = Math.round(escala * SC);
        g.setColor(new Color(0x3F3F3F)); g.drawString(nome, tx + sh, ty + sh);
        g.setColor(new Color(accent & 0xFFFFFF)); g.drawString(nome, tx, ty);
        int nx = tx + g.getFontMetrics().stringWidth(nome);
        g.setColor(new Color(0x3F3F3F)); g.drawString(resto, nx + sh, ty + sh);
        g.setColor(Color.WHITE); g.drawString(resto, nx, ty);
        ImageIO.write(img, "png", new File(a[0]));
    }

    static void fill(int x0, int y0, int x1, int y1, int argb) {
        float al = (argb >>> 24) / 255f;
        if (al <= 0) return;
        int r = argb >> 16 & 255, gg = argb >> 8 & 255, b = argb & 255;
        for (int y = Math.max(0, y0 * SC); y < Math.min(GH * SC, y1 * SC); y++)
            for (int x = Math.max(0, x0 * SC); x < Math.min(GW * SC, x1 * SC); x++) {
                int c = img.getRGB(x, y);
                int cr = c >> 16 & 255, cg = c >> 8 & 255, cb = c & 255;
                img.setRGB(x, y, ((int) (cr * (1 - al) + r * al) << 16) | ((int) (cg * (1 - al) + gg * al) << 8) | (int) (cb * (1 - al) + b * al));
            }
    }
}
