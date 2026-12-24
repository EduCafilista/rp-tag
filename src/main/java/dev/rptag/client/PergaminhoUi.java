package dev.rptag.client;

import dev.rptag.Casas;
import dev.rptag.RPTagMod;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * (5.78.41) O visual do pergaminho, compartilhado pela tela do pergaminho e pelo Mural:
 * papel, bastões de madeira, fontes (Cinzel nos títulos, EB Garamond no texto), selo da casa,
 * botões e o boneco do jogador.
 *
 * <p><b>O boneco</b>: se o jogador estiver carregado no seu jogo (perto de você), é desenhado o
 * modelo 3D de verdade, do mesmo jeito que no inventário — por isso o modelo do CPM aparece. Se
 * ele estiver longe ou offline, aparece a skin guardada no pergaminho, de frente, em pixel.
 */
public final class PergaminhoUi {
    private PergaminhoUi() {}

    public static final ResourceLocation PAPEL = ResourceLocation.fromNamespaceAndPath(RPTagMod.MODID, "textures/gui/pergaminho_papel.png");
    public static final ResourceLocation FONTE_TITULO = ResourceLocation.fromNamespaceAndPath(RPTagMod.MODID, "pergaminho_titulo");
    public static final ResourceLocation FONTE_TEXTO = ResourceLocation.fromNamespaceAndPath(RPTagMod.MODID, "pergaminho_texto");
    public static final ResourceLocation FONTE_ITALICO = ResourceLocation.fromNamespaceAndPath(RPTagMod.MODID, "pergaminho_italico");

    /** tinta escura, tinta do texto, tinta suave, vermelho do lacre, ouro. */
    public static final int TINTA = 0xff2e1d10, TEXTO = 0xff3d2a19, SUAVE = 0xff7a5c3c, LACRE = 0xff8e1f1c, OURO = 0xffb8892e;

    public static MutableComponent titulo(String s) {
        return Component.literal(s).withStyle(Style.EMPTY.withFont(FONTE_TITULO));
    }

    public static MutableComponent texto(String s) {
        return Component.literal(s).withStyle(Style.EMPTY.withFont(FONTE_TEXTO));
    }

    public static MutableComponent italico(String s) {
        return Component.literal(s).withStyle(Style.EMPTY.withFont(FONTE_ITALICO));
    }

    /** corta o texto para caber em {@code w}, medindo com a fonte do pergaminho (e põe "…"). */
    public static String cortar(Font font, String s, int w, ResourceLocation fonte) {
        if (s == null) return "";
        Style st = Style.EMPTY.withFont(fonte);
        if (font.width(Component.literal(s).withStyle(st)) <= w) return s;
        int resto = Math.max(0, w - font.width(Component.literal("…").withStyle(st)));
        return font.getSplitter().plainHeadByWidth(s, resto, st) + "…";
    }

    // ------------------------------------------------------------------ casas

    /** cor do selo de cada casa (Velmore roxo, Auverion laranja, Ragnar verde, Draven preto). */
    public static int corCasa(String casa) {
        if (casa == null) return 0xff6b5a45;
        return switch (casa) {
            case "velmore" -> 0xff5b2c8a;
            case "phoenix" -> 0xffd9661a;
            case "drakoria" -> 0xff1f7a55;
            case "draven" -> 0xff2a1a1a;
            default -> 0xff6b5a45;
        };
    }

    /** a segunda cor (detalhe) de cada casa. */
    public static int corCasa2(String casa) {
        if (casa == null) return 0xffa89277;
        return switch (casa) {
            case "velmore" -> 0xffc9a2f2;
            case "phoenix" -> 0xfff6c744;
            case "drakoria" -> 0xff3f86e0;
            case "draven" -> 0xffe0393b;
            default -> 0xffa89277;
        };
    }

    public static String nomeCasa(String casa) {
        Casas.Casa c = casa == null ? null : Casas.CASAS.get(casa);
        return c == null ? "Sem casa" : c.nome();
    }

    public static String animalCasa(String casa) {
        if (casa == null) return "";
        return switch (casa) {
            case "velmore" -> "Mariposa";
            case "phoenix" -> "Fênix";
            case "drakoria" -> "Dragão";
            case "draven" -> "Lobo";
            default -> "";
        };
    }

    /** a pílula da casa (tipo selo de cera). Devolve a largura desenhada. */
    public static int seloCasa(GuiGraphics g, Font font, String casa, int x, int y) {
        String txt = casa == null || casa.isEmpty() ? "Sem casa" : "Casa " + nomeCasa(casa);
        Component c = titulo(txt);
        int w = font.width(c) + 18;
        int cor = corCasa(casa);
        g.fill(x + 1, y, x + w - 1, y + 13, cor);
        g.fill(x, y + 1, x + w, y + 12, cor);
        g.fill(x + 4, y + 4, x + 9, y + 9, corCasa2(casa));
        g.drawString(font, c, x + 12, y + 3, 0xfff6ecd6, false);
        return w;
    }

    // ------------------------------------------------------------------ papel

    /** o papel com os dois bastões de madeira (em cima e embaixo). */
    public static void papel(GuiGraphics g, int x, int y, int w, int h) {
        // sombra
        g.fill(x + 4, y + 6, x + w + 4, y + h + 6, 0x55000000);
        g.blit(PAPEL, x, y, w, h, 0.0F, 0.0F, 512, 320, 512, 320);
        bastao(g, x - 8, y - 6, w + 16);
        bastao(g, x - 8, y + h - 5, w + 16);
    }

    private static void bastao(GuiGraphics g, int x, int y, int w) {
        int h = 11;
        g.fill(x + 3, y, x + w - 3, y + h, 0xff5a3519);
        g.fill(x + 3, y + 1, x + w - 3, y + 3, 0xff8a5a2c);
        g.fill(x + 3, y + 3, x + w - 3, y + 5, 0xff74481f);
        g.fill(x + 3, y + h - 3, x + w - 3, y + h - 1, 0xff3e2410);
        // pontas douradas
        for (int lado = 0; lado < 2; lado++) {
            int px = lado == 0 ? x - 2 : x + w - 6;
            g.fill(px, y - 2, px + 8, y + h + 2, 0xff6f4e17);
            g.fill(px + 1, y - 1, px + 7, y + h + 1, OURO);
            g.fill(px + 2, y, px + 4, y + h, 0xffe6c56a);
        }
    }

    /** um campo de escrever (fundo de tinta escura para o texto claro do Minecraft). */
    public static void campo(GuiGraphics g, int x, int y, int w, int h, boolean foco) {
        g.fill(x, y, x + w, y + h, 0xff2b2017);
        g.renderOutline(x, y, w, h, foco ? OURO : 0xff6b4f32);
    }

    /** linha fina de separação com um losango no meio. */
    public static void divisor(GuiGraphics g, int x, int y, int w) {
        g.fill(x, y, x + w, y + 1, 0x557a5c3c);
        int cx = x + w / 2;
        g.fill(cx - 1, y - 1, cx + 2, y + 2, 0xaa7a5c3c);
    }

    // ------------------------------------------------------------------ boneco

    /**
     * Desenha o jogador na área. Perto: modelo 3D (com CPM). Longe: a skin guardada, de frente.
     * Sem nada: uma silhueta.
     */
    public static void boneco(GuiGraphics g, UUID id, String skinUrl, String skinModel,
            int x, int y, int w, int h, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.level == null || id == null ? null : mc.level.getPlayerByUUID(id);
        if (player != null) {
            int escala = Math.max(14, Math.min(w * 42 / 100, h * 38 / 100));
            float t = (net.minecraft.Util.getMillis() % 12000L) / 12000.0F;
            float giro = (float) Math.sin(t * Math.PI * 2) * 0.55F;
            InventoryScreen.renderEntityInInventoryFollowsAngle(g, x, y, x + w, y + h,
                    escala, 0.0625F, giro, -0.05F, player);
            return;
        }
        skinDeFrente(g, skinUrl, "slim".equals(skinModel), x, y, w, h);
    }

    /** a skin de frente, em pixel (cabeça, corpo, braços e pernas com a segunda camada). */
    public static void skinDeFrente(GuiGraphics g, String url, boolean slim, int x, int y, int w, int h) {
        int px = Math.max(1, Math.min(w / 16, h / 32));
        int bw = 16 * px, bh = 32 * px;
        int ox = x + (w - bw) / 2, oy = y + (h - bh) / 2;
        ResourceLocation tex = url == null || url.isEmpty() ? null : SkinPessoal.textura(url);
        if (tex == null || !SkinPessoal.pronta(url)) {
            int cor = 0x40442a12;
            g.fill(ox + 4 * px, oy, ox + 12 * px, oy + 8 * px, cor);
            g.fill(ox + 4 * px, oy + 8 * px, ox + 12 * px, oy + 20 * px, cor);
            g.fill(ox, oy + 8 * px, ox + 4 * px, oy + 20 * px, cor);
            g.fill(ox + 12 * px, oy + 8 * px, ox + 16 * px, oy + 20 * px, cor);
            g.fill(ox + 4 * px, oy + 20 * px, ox + 12 * px, oy + 32 * px, cor);
            return;
        }
        int braco = slim ? 3 : 4;
        // cabeça
        parte(g, tex, ox + 4 * px, oy, 8, 8, px, 8, 8);
        parte(g, tex, ox + 4 * px, oy, 8, 8, px, 40, 8);
        // corpo
        parte(g, tex, ox + 4 * px, oy + 8 * px, 8, 12, px, 20, 20);
        parte(g, tex, ox + 4 * px, oy + 8 * px, 8, 12, px, 20, 36);
        // braço direito (do personagem: lado esquerdo da tela)
        int bxD = ox + (4 - braco) * px;
        parte(g, tex, bxD, oy + 8 * px, braco, 12, px, 44, 20);
        parte(g, tex, bxD, oy + 8 * px, braco, 12, px, 44, 36);
        // braço esquerdo
        int bxE = ox + 12 * px;
        parte(g, tex, bxE, oy + 8 * px, braco, 12, px, 36, 52);
        parte(g, tex, bxE, oy + 8 * px, braco, 12, px, 52, 52);
        // pernas
        parte(g, tex, ox + 4 * px, oy + 20 * px, 4, 12, px, 4, 20);
        parte(g, tex, ox + 4 * px, oy + 20 * px, 4, 12, px, 4, 36);
        parte(g, tex, ox + 8 * px, oy + 20 * px, 4, 12, px, 20, 52);
        parte(g, tex, ox + 8 * px, oy + 20 * px, 4, 12, px, 4, 52);
    }

    private static void parte(GuiGraphics g, ResourceLocation tex, int x, int y, int tw, int th, int px, int u, int v) {
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(tex, x, y, tw * px, th * px, (float) u, (float) v, tw, th, 64, 64);
    }

    /** o rosto (8x8 + chapéu) da skin guardada, ou do jogador carregado. */
    public static void rosto(GuiGraphics g, UUID id, String url, int x, int y, int tamanho) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() != null && id != null) {
            var info = mc.getConnection().getPlayerInfo(id);
            if (info != null) {
                net.minecraft.client.gui.components.PlayerFaceRenderer.draw(g, info.getSkin(), x, y, tamanho);
                return;
            }
        }
        if (url != null && !url.isEmpty()) {
            SkinPessoal.desenhar(g, url, x, y, tamanho);
        } else {
            g.fill(x, y, x + tamanho, y + tamanho, 0x40442a12);
        }
    }

    // ------------------------------------------------------------------ botão

    /** botão de madeira com letras Cinzel. {@code principal} = lacre vermelho. */
    public static class Botao extends AbstractButton {
        private final Runnable acao;
        private final boolean principal;

        public Botao(int x, int y, int w, String texto, boolean principal, Runnable acao) {
            super(x, y, w, 18, titulo(texto));
            this.acao = acao;
            this.principal = principal;
        }

        @Override public void onPress() { acao.run(); }

        @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            boolean hover = isHoveredOrFocused() && active;
            int base = principal ? (hover ? 0xffa8302a : LACRE) : (hover ? 0xff7a5130 : 0xff5a3a20);
            if (!active) base = 0xff8f8170;
            g.fill(getX() + 1, getY(), getX() + width - 1, getY() + height, base);
            g.fill(getX(), getY() + 1, getX() + width, getY() + height - 1, base);
            g.fill(getX() + 1, getY() + height - 2, getX() + width - 1, getY() + height - 1, 0x55000000);
            Font font = Minecraft.getInstance().font;
            int tw = font.width(getMessage());
            g.drawString(font, getMessage(), getX() + (width - tw) / 2, getY() + 5,
                    active ? 0xfff6ecd6 : 0xffd8ccb8, false);
        }

        @Override protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
