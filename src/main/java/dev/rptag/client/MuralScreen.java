package dev.rptag.client;

import dev.rptag.MuralPayload;
import dev.rptag.PergaminhoPedidoPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * (5.78.41) O MURAL DOS ALUNOS: um cartão para cada pergaminho selado (rosto, nome, casa, idade
 * e a primeira frase da história). Dá para buscar pelo nome e filtrar por casa. Clicar num
 * cartão abre o pergaminho da pessoa.
 */
public final class MuralScreen extends Screen {
    private static final String[] FILTROS = {"", "velmore", "phoenix", "drakoria", "draven"};

    private List<MuralPayload.Aluno> todos;
    private final List<MuralPayload.Aluno> visiveis = new ArrayList<>();
    private String filtro = "";
    private String busca = "";
    private EditBox caixaBusca;
    private int px, py, pw, ph, gx, gy, gw, gh, colunas, cw;
    private static final int CH = 48, GAP = 8;
    private double rolagem;

    public MuralScreen(List<MuralPayload.Aluno> alunos) {
        super(Component.translatable("mural.rptag.title"));
        this.todos = new ArrayList<>(alunos);
    }

    public void receber(List<MuralPayload.Aluno> alunos) {
        this.todos = new ArrayList<>(alunos);
        filtrar();
    }

    @Override protected void init() {
        pw = Math.min(width - 28, 540);
        ph = Math.min(height - 36, 320);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        int pad = 18;
        int sw = Math.min(140, pw / 3);
        caixaBusca = new EditBox(font, px + pw - pad - sw + 5, py + pad + 5, sw - 10, 10, Component.literal("Buscar"));
        caixaBusca.setBordered(false);
        caixaBusca.setTextShadow(false);
        caixaBusca.setTextColor(0xfff3e6c8);
        caixaBusca.setHint(Component.literal("Buscar pelo nome"));
        caixaBusca.setMaxLength(32);
        caixaBusca.setValue(busca);
        caixaBusca.setResponder(v -> { busca = v; rolagem = 0; filtrar(); });
        addRenderableWidget(caixaBusca);

        int fx = px + pad;
        int fy = py + pad + 26;
        for (String f : FILTROS) {
            String rotulo = f.isEmpty() ? "Todas" : PergaminhoUi.nomeCasa(f);
            int w = font.width(PergaminhoUi.titulo(rotulo)) + 16;
            final String alvo = f;
            int x = fx;
            addRenderableWidget(new PergaminhoUi.Botao(x, fy, w, rotulo, false, () -> { filtro = alvo; rolagem = 0; filtrar(); }) {
                @Override protected void renderWidget(GuiGraphics g, int mx, int my, float pt) {
                    boolean sel = filtro.equals(alvo);
                    int cor = alvo.isEmpty() ? 0xff5a3a20 : PergaminhoUi.corCasa(alvo);
                    if (sel) {
                        g.fill(getX(), getY(), getX() + width, getY() + 14, cor);
                    } else {
                        g.fill(getX(), getY(), getX() + width, getY() + 14, isHoveredOrFocused() ? 0x33442a12 : 0x18442a12);
                        g.renderOutline(getX(), getY(), width, 14, cor);
                    }
                    g.drawString(font, getMessage(), getX() + 8, getY() + 3, sel ? 0xfff6ecd6 : PergaminhoUi.TINTA, false);
                }
            });
            fx += w + 5;
        }

        gx = px + pad;
        gy = fy + 22;
        gw = pw - pad * 2;
        gh = py + ph - pad - 26 - gy;
        colunas = Math.max(1, (gw + GAP) / (150 + GAP));
        cw = (gw - GAP * (colunas - 1)) / colunas;

        int by = py + ph - pad - 18;
        addRenderableWidget(new PergaminhoUi.Botao(px + pad, by, 120, "Meu pergaminho", false,
                () -> PacketDistributor.sendToServer(PergaminhoPedidoPayload.meu())));
        addRenderableWidget(new PergaminhoUi.Botao(px + pw - pad - 70, by, 70, "Fechar", false, this::onClose));
        filtrar();
    }

    private void filtrar() {
        visiveis.clear();
        String b = busca.toLowerCase(Locale.ROOT).strip();
        for (MuralPayload.Aluno a : todos) {
            if (!filtro.isEmpty() && !filtro.equals(a.casa())) continue;
            if (!b.isEmpty() && !a.nome().toLowerCase(Locale.ROOT).contains(b)) continue;
            visiveis.add(a);
        }
    }

    private int alturaGrade() {
        int linhas = (visiveis.size() + colunas - 1) / colunas;
        return linhas * (CH + GAP);
    }

    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        int max = Math.max(0, alturaGrade() - gh);
        rolagem = Math.max(0, Math.min(max, rolagem - sy * 18));
        return true;
    }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        MuralPayload.Aluno a = alunoEm(mx, my);
        if (a != null && button == 0) {
            PacketDistributor.sendToServer(PergaminhoPedidoPayload.ver(a.id()));
            return true;
        }
        return false;
    }

    private MuralPayload.Aluno alunoEm(double mx, double my) {
        if (mx < gx || mx >= gx + gw || my < gy || my >= gy + gh) return null;
        for (int i = 0; i < visiveis.size(); i++) {
            int x = gx + (i % colunas) * (cw + GAP);
            int y = gy + (i / colunas) * (CH + GAP) - (int) rolagem;
            if (mx >= x && mx < x + cw && my >= y && my < y + CH) return visiveis.get(i);
        }
        return null;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fillGradient(0, 0, width, height, 0xb0100a06, 0xd0080503);
        PergaminhoUi.papel(g, px, py, pw, ph);
        // fundo da busca
        PergaminhoUi.campo(g, caixaBusca.getX() - 5, caixaBusca.getY() - 5, caixaBusca.getWidth() + 10, 18, caixaBusca.isFocused());
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int pad = 18;
        g.pose().pushPose();
        g.pose().translate(px + pad, py + pad + 1, 0);
        g.pose().scale(1.35F, 1.35F, 1);
        g.drawString(font, PergaminhoUi.titulo("Mural dos alunos"), 0, 0, PergaminhoUi.TINTA, false);
        g.pose().popPose();
        String conta = visiveis.size() == 1 ? "1 aluno" : visiveis.size() + " alunos";
        int tituloW = (int) (font.width(PergaminhoUi.titulo("Mural dos alunos")) * 1.35F);
        g.drawString(font, PergaminhoUi.italico(conta), px + pad + tituloW + 8, py + pad + 4, PergaminhoUi.SUAVE, false);

        MuralPayload.Aluno hover = alunoEm(mouseX, mouseY);
        g.enableScissor(gx, gy, gx + gw, gy + gh);
        if (visiveis.isEmpty()) {
            String vazio = todos.isEmpty() ? "Ninguém selou o pergaminho ainda." : "Nenhum aluno encontrado.";
            Component c = PergaminhoUi.italico(vazio);
            g.drawString(font, c, gx + (gw - font.width(c)) / 2, gy + 30, PergaminhoUi.SUAVE, false);
        }
        for (int i = 0; i < visiveis.size(); i++) {
            int x = gx + (i % colunas) * (cw + GAP);
            int y = gy + (i / colunas) * (CH + GAP) - (int) rolagem;
            if (y + CH < gy || y > gy + gh) continue;
            cartao(g, visiveis.get(i), x, y, visiveis.get(i) == hover);
        }
        g.disableScissor();
        int total = alturaGrade();
        if (total > gh) {
            int barra = Math.max(12, gh * gh / total);
            int by = gy + (int) ((gh - barra) * (rolagem / Math.max(1, total - gh)));
            g.fill(gx + gw + 4, by, gx + gw + 6, by + barra, 0x887a5c3c);
        }
    }

    private void cartao(GuiGraphics g, MuralPayload.Aluno a, int x, int y, boolean hover) {
        int cor = PergaminhoUi.corCasa(a.casa());
        g.fill(x, y, x + cw, y + CH, hover ? 0x33442a12 : 0x1e442a12);
        g.renderOutline(x, y, cw, CH, hover ? PergaminhoUi.OURO : 0x667a5c3c);
        g.fill(x, y, x + 3, y + CH, cor);
        PergaminhoUi.rosto(g, a.id(), a.skinUrl(), x + 9, y + 8, 24);
        g.renderOutline(x + 8, y + 7, 26, 26, 0x887a5c3c);
        if (a.online()) {
            g.fill(x + 30, y + 29, x + 35, y + 34, 0xff2e6b2a);
            g.fill(x + 31, y + 30, x + 34, y + 33, 0xff6fd16a);
        }
        int tx = x + 40;
        int tw = cw - 46;
        g.drawString(font, PergaminhoUi.titulo(PergaminhoUi.cortar(font, a.nome(), tw, PergaminhoUi.FONTE_TITULO)), tx, y + 6, PergaminhoUi.TINTA, false);
        String info = a.casa().isEmpty() ? "Sem casa" : PergaminhoUi.nomeCasa(a.casa());
        if (!a.idade().isEmpty()) info += " · " + a.idade() + " anos";
        if (!a.ano().isEmpty()) info += " · " + a.ano() + "º ano";
        g.drawString(font, PergaminhoUi.texto(PergaminhoUi.cortar(font, info, tw, PergaminhoUi.FONTE_TEXTO)), tx, y + 18,
                a.casa().isEmpty() ? PergaminhoUi.SUAVE : escurecer(cor), false);
        g.drawString(font, PergaminhoUi.italico(PergaminhoUi.cortar(font, a.frase(), tw, PergaminhoUi.FONTE_ITALICO)), tx, y + 31, PergaminhoUi.SUAVE, false);
    }

    /** a cor da casa um pouco mais escura para ler bem no papel (Draven fica quase preto). */
    private static int escurecer(int argb) {
        int r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
        return 0xff000000 | (r * 8 / 10 << 16) | (g * 8 / 10 << 8) | (b * 8 / 10);
    }
}
