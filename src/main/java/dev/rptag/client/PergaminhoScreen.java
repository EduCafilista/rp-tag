package dev.rptag.client;

import dev.rptag.FichaPersonagem;
import dev.rptag.FichaRegistro;
import dev.rptag.PergaminhoPedidoPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * (5.78.41) A TELA DO PERGAMINHO (substituiu a tela do tablet).
 *
 * <p>Dois jeitos:
 * <ul>
 *   <li><b>ler</b>: o boneco à esquerda (3D com CPM se a pessoa estiver perto, senão a skin
 *       guardada), nome, idade/ano e o selo da casa; à direita varinha, origem e família,
 *       talentos (etiquetas) e a história, com rolagem;</li>
 *   <li><b>escrever</b>: 7 passos (nome · idade e ano · origem e família · varinha · talentos e
 *       matérias · história · revisar e selar). A casa não se escreve: vem do Chapéu Seletor.</li>
 * </ul>
 */
public final class PergaminhoScreen extends Screen {
    private static final String[] PASSOS = {"Nome", "Idade e ano", "Origem e família", "Varinha",
            "Talentos e matérias", "História", "Revisar e selar"};
    private static final String[] PERGUNTAS = {"Qual é o seu nome?", "Quantos anos você tem?",
            "De onde você vem? Quem é a sua família?", "Qual é a sua varinha?",
            "No que você é bom? Quais matérias prefere?", "Conte a sua história.", "Confira e sele o pergaminho."};
    private static final String[] PARTES_VARINHA = {"Madeira", "Núcleo", "Tamanho", "Flexibilidade"};

    private final PergaminhoClientState state;
    private boolean renderedReadOnly;
    private int px, py, pw, ph, lx, lw, rx, rw, topo, base;
    private double rolagem;
    private int alturaConteudo;
    private String erroLocal = "";
    private final List<EditBox> partesVarinha = new ArrayList<>();
    private net.minecraft.client.gui.components.AbstractWidget foco;
    private PergaminhoUi.Botao continuar, voltar;

    public PergaminhoScreen(PergaminhoClientState state) {
        super(Component.translatable("pergaminho.rptag.title"));
        this.state = state;
    }

    public PergaminhoClientState state() { return state; }

    public void refresh() {
        if (minecraft != null) rebuildWidgets();
    }

    public void onServerUpdate() {
        if (renderedReadOnly != state.readOnly() || state.blocked()) refresh();
    }

    private boolean lendo() {
        return state.readOnly();
    }

    // ------------------------------------------------------------------ montagem

    @Override protected void init() {
        pw = Math.min(width - 28, 500);
        ph = Math.min(height - 36, 300);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        int pad = 18;
        lx = px + pad;
        lw = Math.max(86, pw * 30 / 100);
        rx = lx + lw + 14;
        rw = px + pw - pad - rx;
        topo = py + pad;
        base = py + ph - pad - 18;
        renderedReadOnly = state.readOnly();
        partesVarinha.clear();
        foco = null;
        continuar = voltar = null;
        if (lendo()) {
            montarLeitura();
        } else {
            montarEscrita();
        }
        if (foco != null) setInitialFocus(foco);
    }

    private void montarLeitura() {
        rolagem = 0;
        addRenderableWidget(new PergaminhoUi.Botao(lx, base, Math.min(lw + 20, 130), "Mural dos alunos", false,
                () -> PacketDistributor.sendToServer(PergaminhoPedidoPayload.mural())));
        addRenderableWidget(new PergaminhoUi.Botao(px + pw - 18 - 70, base, 70, "Fechar", false, this::onClose));
    }

    private void montarEscrita() {
        int etapa = state.etapa();
        int y = topo + 34;
        FichaPersonagem f = state.respostas();
        switch (etapa) {
            case 0 -> foco = caixa(rx, y + 10, rw, FichaPersonagem.NOME, "Nome do personagem", null);
            case 1 -> {
                foco = caixa(rx, y + 10, 70, FichaPersonagem.IDADE, "Ex.: 17", s -> s.matches("[0-9]{0,3}"));
                caixa(rx + 90, y + 10, 70, FichaPersonagem.ANO, "1 a 7", s -> s.matches("[1-7]?"));
            }
            case 2 -> foco = area(FichaPersonagem.ORIGEM, y, "Onde nasceu, quem são seus pais, irmãos...");
            case 3 -> {
                String[] partes = FichaPersonagem.partesVarinha(f.varinha());
                int cw = (rw - 10) / 2;
                for (int i = 0; i < 4; i++) {
                    int cx = rx + (i % 2) * (cw + 10);
                    int cy = y + 10 + (i / 2) * 34;
                    EditBox box = new EditBox(font, cx + 5, cy + 5, cw - 10, 10, Component.literal(PARTES_VARINHA[i]));
                    estilo(box);
                    box.setMaxLength(FichaPersonagem.PARTE_VARINHA_MAX);
                    box.setFilter(s -> !s.contains("|"));
                    box.setValue(partes[i]);
                    box.setHint(Component.literal(new String[]{"salgueiro", "pena de fênix", "28 cm", "flexível"}[i]));
                    box.setResponder(v -> editarVarinha());
                    partesVarinha.add(addRenderableWidget(box));
                }
                foco = partesVarinha.get(0);
            }
            case 4 -> foco = area(FichaPersonagem.TALENTOS, y, "Poções, Feitiços, Quadribol...");
            case 5 -> foco = area(FichaPersonagem.HISTORIA, y, "O seu passado e o que trouxe você até a escola");
            default -> rolagem = 0;
        }
        voltar = addRenderableWidget(new PergaminhoUi.Botao(rx, base, 64, etapa == 0 ? "Fechar" : "Voltar", false, () -> {
            if (state.etapa() == 0) onClose(); else ir(state.etapa() - 1);
        }));
        boolean ultima = etapa == FichaRegistro.ULTIMA_ETAPA;
        int bw = ultima ? 120 : 84;
        continuar = addRenderableWidget(new PergaminhoUi.Botao(rx + rw - bw, base, bw,
                ultima ? "Selar pergaminho" : "Continuar", true, this::avancar));
        if (state.blocked()) {
            addRenderableWidget(new PergaminhoUi.Botao(rx + 70, base, Math.max(60, rw - 70 - bw - 6), "Usar o do servidor", false, () -> {
                state.reloadServer();
                erroLocal = "";
                refresh();
            }));
        }
        // a lista de passos (clicável) na coluna da esquerda
        for (int i = 0; i <= FichaRegistro.ULTIMA_ETAPA; i++) {
            final int destino = i;
            addWidget(new PergaminhoUi.Botao(lx, topo + 22 + i * 16, lw, "", false, () -> ir(destino)) {
                @Override protected void renderWidget(GuiGraphics g, int mx, int my, float pt) { }
            });
        }
    }

    private void estilo(EditBox box) {
        box.setBordered(false);
        box.setTextShadow(false);
        box.setTextColor(0xfff3e6c8);
    }

    private EditBox caixa(int x, int y, int w, int campo, String dica, java.util.function.Predicate<String> filtro) {
        EditBox box = new EditBox(font, x + 5, y + 5, w - 10, 10, Component.literal(PASSOS[Math.min(campo, 6)]));
        estilo(box);
        box.setMaxLength(FichaPersonagem.LIMITES[campo]);
        if (filtro != null) box.setFilter(filtro);
        box.setValue(state.respostas().campo(campo));
        box.setHint(Component.literal(dica));
        box.setResponder(v -> editar(campo, v));
        return addRenderableWidget(box);
    }

    private MultiLineEditBox area(int campo, int y, String dica) {
        int h = Math.max(30, base - 22 - (y + 10));
        MultiLineEditBox box = new MultiLineEditBox(font, rx, y + 10, rw, h, Component.literal(dica), Component.literal(dica)) {
            @Override protected void renderBackground(GuiGraphics g) {
                PergaminhoUi.campo(g, getX(), getY(), getWidth(), getHeight(), isFocused());
            }
        };
        box.setCharacterLimit(FichaPersonagem.LIMITES[campo]);
        box.setValue(state.respostas().campo(campo));
        box.setValueListener(v -> editar(campo, v));
        return addRenderableWidget(box);
    }

    // ------------------------------------------------------------------ ações

    private void editar(int campo, String valor) {
        state.edit(state.respostas().comCampo(campo, valor), state.etapa());
        erroLocal = "";
    }

    private void editarVarinha() {
        String[] p = new String[4];
        for (int i = 0; i < 4 && i < partesVarinha.size(); i++) p[i] = partesVarinha.get(i).getValue();
        for (int i = partesVarinha.size(); i < 4; i++) p[i] = "";
        editar(FichaPersonagem.VARINHA, FichaPersonagem.juntarVarinha(p));
    }

    private void ir(int etapa) {
        if (state.confirming() || state.blocked() || state.readOnly()) return;
        state.edit(state.respostas(), etapa);
        state.flush(false);
        erroLocal = "";
        refresh();
    }

    private void avancar() {
        if (state.readOnly() || state.confirming()) return;
        FichaPersonagem f = state.respostas();
        int etapa = state.etapa();
        String falta = switch (etapa) {
            case 0 -> f.nome().isBlank() ? "Escreva o nome para continuar." : "";
            case 1 -> f.idade().isBlank() ? "Escreva a idade para continuar." : "";
            case 5 -> f.historia().isBlank() ? "Conte a sua história para continuar." : "";
            default -> "";
        };
        if (!falta.isEmpty()) { erroLocal = falta; return; }
        String erro = f.validationError(etapa == FichaRegistro.ULTIMA_ETAPA);
        if (!erro.isEmpty()) { erroLocal = erro; return; }
        if (etapa == FichaRegistro.ULTIMA_ETAPA) {
            SkinPessoal.enviar();   // a skin de agora fica guardada no pergaminho
            state.flush(true);
        } else {
            ir(etapa + 1);
        }
    }

    @Override public void tick() {
        if (renderedReadOnly != state.readOnly()) refresh();
        boolean editando = !state.confirming() && !state.blocked();
        if (continuar != null) continuar.active = editando;
        if (voltar != null) voltar.active = editando;
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (!lendo() && key == GLFW.GLFW_KEY_ENTER && !(getFocused() instanceof MultiLineEditBox)) {
            avancar();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if ((lendo() || state.etapa() == FichaRegistro.ULTIMA_ETAPA) && mx >= rx && mx < rx + rw) {
            rolagem = Math.max(0, Math.min(Math.max(0, alturaConteudo - (base - 8 - areaTopo())), rolagem - sy * 14));
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override public void onClose() {
        if (!state.readOnly()) state.flush(false);
        super.onClose();
    }

    @Override public boolean isPauseScreen() { return false; }

    // ------------------------------------------------------------------ desenho

    /** papel -> fundos escuros dos campos -> (widgets) -> textos. Sem o desfoque padrão. */
    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fillGradient(0, 0, width, height, 0xb0100a06, 0xd0080503);
        PergaminhoUi.papel(g, px, py, pw, ph);
        if (!lendo()) fundosEscuros(g);
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (lendo()) {
            desenharLeitura(g, mouseX, mouseY);
        } else {
            desenharEscrita(g, mouseX, mouseY);
        }
    }

    private int areaTopo() {
        return lendo() ? topo + 2 : topo + 34;
    }

    private void desenharLeitura(GuiGraphics g, int mouseX, int mouseY) {
        FichaPersonagem f = state.respostas();
        // coluna da esquerda: boneco, nome, idade e casa
        int rodape = 46;
        PergaminhoUi.boneco(g, state.target(), state.skinUrl(), state.skinModel(),
                lx, topo, lw, base - 8 - rodape - topo, mouseX, mouseY);
        int ny = base - 6 - rodape;
        String nome = f.nome().isBlank() ? (state.dono().isBlank() ? "Sem nome" : state.dono()) : f.nome();
        Component cn = PergaminhoUi.titulo(PergaminhoUi.cortar(font, nome, lw + 10, PergaminhoUi.FONTE_TITULO));
        g.drawString(font, cn, lx + (lw - font.width(cn)) / 2, ny, PergaminhoUi.TINTA, false);
        String linha = idadeAno(f);
        if (!linha.isEmpty()) {
            Component cl = PergaminhoUi.italico(linha);
            g.drawString(font, cl, lx + (lw - font.width(cl)) / 2, ny + 12, PergaminhoUi.SUAVE, false);
        }
        int selo = font.width(PergaminhoUi.titulo(state.casa().isEmpty() ? "Sem casa" : "Casa " + PergaminhoUi.nomeCasa(state.casa()))) + 18;
        PergaminhoUi.seloCasa(g, font, state.casa(), lx + (lw - selo) / 2, ny + 25);

        // linha vertical entre as colunas
        g.fill(rx - 8, topo + 4, rx - 7, base - 8, 0x447a5c3c);

        // coluna da direita (rola com a roda do mouse)
        int top = areaTopo();
        int bottom = base - 8;
        g.enableScissor(rx, top, rx + rw, bottom);
        alturaConteudo = desenharConteudo(g, f, rx, top - (int) rolagem, rw);
        g.disableScissor();
        if (alturaConteudo > bottom - top) {
            int trilho = bottom - top;
            int barra = Math.max(12, trilho * trilho / alturaConteudo);
            int maxRol = alturaConteudo - trilho;
            int by = top + (int) ((trilho - barra) * (rolagem / Math.max(1, maxRol)));
            g.fill(rx + rw + 3, by, rx + rw + 5, by + barra, 0x887a5c3c);
        }

        String aviso = state.deOutro() ? "" : !state.registro().podeEditar() && state.selado()
                ? "Selado. Para mudar, peça a um administrador." : "";
        if (!aviso.isEmpty()) {
            Component c = PergaminhoUi.italico(aviso);
            int ax = lx + Math.min(lw + 20, 130) + 8;
            int disponivel = px + pw - 18 - 70 - 8 - ax;
            if (disponivel > 40) {
                g.drawString(font, PergaminhoUi.italico(PergaminhoUi.cortar(font, aviso, disponivel, PergaminhoUi.FONTE_ITALICO)), ax, base + 5, PergaminhoUi.SUAVE, false);
            }
        }
    }

    private static String idadeAno(FichaPersonagem f) {
        String s = f.idade().isBlank() ? "" : f.idade() + " anos";
        if (!f.ano().isBlank()) s = s + (s.isEmpty() ? "" : " · ") + f.ano() + "º ano";
        return s;
    }

    /** as seções do lado direito. Devolve a altura total (para a rolagem). */
    private int desenharConteudo(GuiGraphics g, FichaPersonagem f, int x, int y0, int w) {
        int y = y0;
        y = secao(g, "Varinha", FichaPersonagem.varinhaPorExtenso(f.varinha()), x, y, w);
        y = secao(g, "Origem e família", f.origem(), x, y, w);
        // talentos em etiquetas
        g.drawString(font, PergaminhoUi.titulo("TALENTOS E MATÉRIAS"), x, y, PergaminhoUi.LACRE, false);
        y += 13;
        List<String> talentos = FichaPersonagem.listaTalentos(f.talentos());
        if (talentos.isEmpty()) {
            g.drawString(font, PergaminhoUi.italico("—"), x, y, PergaminhoUi.SUAVE, false);
            y += 12;
        } else {
            int cx = x;
            for (String t : talentos) {
                Component c = PergaminhoUi.texto(PergaminhoUi.cortar(font, t, w - 12, PergaminhoUi.FONTE_TEXTO));
                int tw = font.width(c) + 10;
                if (cx + tw > x + w && cx > x) {
                    cx = x;
                    y += 15;
                }
                g.fill(cx, y - 1, cx + tw, y + 12, 0x22442a12);
                g.renderOutline(cx, y - 1, tw, 13, 0x887a5c3c);
                g.drawString(font, c, cx + 5, y + 2, PergaminhoUi.TEXTO, false);
                cx += tw + 4;
            }
            y += 17;
        }
        PergaminhoUi.divisor(g, x, y, w);
        y += 8;
        y = secao(g, "História", f.historia(), x, y, w);
        return y - y0;
    }

    private int secao(GuiGraphics g, String rotulo, String texto, int x, int y, int w) {
        g.drawString(font, PergaminhoUi.titulo(rotulo.toUpperCase(java.util.Locale.ROOT)), x, y, PergaminhoUi.LACRE, false);
        y += 13;
        if (texto == null || texto.isBlank()) {
            g.drawString(font, PergaminhoUi.italico("—"), x, y, PergaminhoUi.SUAVE, false);
            y += 12;
        } else {
            for (String par : texto.split("\n")) {
                for (FormattedCharSequence linha : font.split(PergaminhoUi.texto(par), w)) {
                    g.drawString(font, linha, x, y, PergaminhoUi.TEXTO, false);
                    y += 11;
                }
            }
        }
        y += 4;
        PergaminhoUi.divisor(g, x, y, w);
        return y + 8;
    }

    private void desenharEscrita(GuiGraphics g, int mouseX, int mouseY) {
        int etapa = state.etapa();
        FichaPersonagem f = state.respostas();
        // esquerda: os passos
        g.drawString(font, PergaminhoUi.titulo("Seu pergaminho"), lx, topo + 2, PergaminhoUi.TINTA, false);
        for (int i = 0; i <= FichaRegistro.ULTIMA_ETAPA; i++) {
            int y = topo + 22 + i * 16;
            boolean atual = i == etapa;
            boolean feito = i < FichaRegistro.ULTIMA_ETAPA && preenchido(f, i);
            boolean hover = mouseX >= lx && mouseX < lx + lw && mouseY >= y && mouseY < y + 16;
            if (atual) g.fill(lx - 3, y - 1, lx + lw, y + 14, 0x30442a12);
            else if (hover) g.fill(lx - 3, y - 1, lx + lw, y + 14, 0x18442a12);
            int cor = atual ? PergaminhoUi.LACRE : feito ? PergaminhoUi.OURO : 0xff9c8466;
            g.fill(lx, y + 2, lx + 10, y + 12, cor);
            String marca = feito && !atual ? "✓" : Integer.toString(i + 1);
            g.drawString(font, marca, lx + 5 - font.width(marca) / 2, y + 3, 0xfff6ecd6, false);
            Component c = PergaminhoUi.texto(PergaminhoUi.cortar(font, PASSOS[i], lw - 16, PergaminhoUi.FONTE_TEXTO));
            g.drawString(font, c, lx + 15, y + 3, atual ? PergaminhoUi.TINTA : PergaminhoUi.SUAVE, false);
        }
        // a casa (não se edita)
        int cy = topo + 22 + 7 * 16 + 10;
        if (cy + 40 < base) {
            PergaminhoUi.divisor(g, lx, cy, lw);
            g.drawString(font, PergaminhoUi.titulo("CASA"), lx, cy + 8, PergaminhoUi.LACRE, false);
            PergaminhoUi.seloCasa(g, font, state.casa(), lx, cy + 20);
            for (FormattedCharSequence l : font.split(PergaminhoUi.italico(state.casa().isEmpty()
                    ? "O Chapéu Seletor ainda não escolheu."
                    : "Escolhida pelo Chapéu Seletor."), lw)) {
                cy += 11;
                if (cy + 26 > base) break;
                g.drawString(font, l, lx, cy + 26, PergaminhoUi.SUAVE, false);
            }
        }
        g.fill(rx - 8, topo + 4, rx - 7, base - 8, 0x447a5c3c);

        // direita: a pergunta e os campos
        g.drawString(font, PergaminhoUi.italico("Passo " + (etapa + 1) + " de 7"), rx, topo + 2, PergaminhoUi.SUAVE, false);
        g.drawString(font, PergaminhoUi.titulo(PergaminhoUi.cortar(font, PERGUNTAS[etapa], rw, PergaminhoUi.FONTE_TITULO)), rx, topo + 16, PergaminhoUi.TINTA, false);
        int y = topo + 34;
        switch (etapa) {
            case 0 -> {
                rotulo(g, "Nome", rx, y);
                fundo(g, rx, y + 10, rw);
                ajuda(g, "É o nome que todos vão ver no Mural dos alunos.", rx, y + 34);
            }
            case 1 -> {
                rotulo(g, "Idade", rx, y);
                fundo(g, rx, y + 10, 70);
                rotulo(g, "Ano da escola", rx + 90, y);
                fundo(g, rx + 90, y + 10, 70);
                ajuda(g, "O ano vai do 1º ao 7º (pode deixar em branco).", rx, y + 34);
            }
            case 3 -> {
                int cw = (rw - 10) / 2;
                for (int i = 0; i < 4; i++) {
                    int cx = rx + (i % 2) * (cw + 10);
                    int yy = y + 10 + (i / 2) * 34;
                    rotulo(g, PARTES_VARINHA[i], cx, yy - 10);
                    fundo(g, cx, yy, cw);
                }
                String extenso = FichaPersonagem.varinhaPorExtenso(f.varinha());
                int yy = y + 10 + 2 * 34 + 2;
                if (!extenso.isEmpty()) {
                    for (FormattedCharSequence l : font.split(PergaminhoUi.italico("“" + extenso + "”"), rw)) {
                        g.drawString(font, l, rx, yy, PergaminhoUi.TEXTO, false);
                        yy += 11;
                    }
                }
            }
            case 4 -> ajuda(g, "Separe com vírgulas. Cada um vira uma etiqueta.", rx, y);
            case 2, 5 -> { }
            default -> {
                int top = areaTopo();
                g.enableScissor(rx, top, rx + rw, base - 22);
                alturaConteudo = desenharConteudo(g, f, rx, top - (int) rolagem, rw);
                g.disableScissor();
            }
        }
        // status
        String status = !erroLocal.isEmpty() ? erroLocal : !state.error().isEmpty() ? state.error()
                : state.confirming() ? "Selando…" : state.pending() ? "Salvando…" : state.dirty() ? "" : "Salvo";
        boolean erro = !erroLocal.isEmpty() || !state.error().isEmpty();
        if (!status.isEmpty()) {
            List<FormattedCharSequence> linhas = font.split(PergaminhoUi.italico(status), rw);
            int sy = base - 12 - (linhas.size() > 1 ? 10 : 0);
            for (FormattedCharSequence l : linhas.subList(0, Math.min(2, linhas.size()))) {
                g.drawString(font, l, rx, sy, erro ? PergaminhoUi.LACRE : PergaminhoUi.SUAVE, false);
                sy += 10;
            }
        }
    }

    private static boolean preenchido(FichaPersonagem f, int etapa) {
        return switch (etapa) {
            case 0 -> !f.nome().isBlank();
            case 1 -> !f.idade().isBlank();
            case 2 -> !f.origem().isBlank();
            case 3 -> !f.varinha().isBlank();
            case 4 -> !f.talentos().isBlank();
            case 5 -> !f.historia().isBlank();
            default -> false;
        };
    }

    private void rotulo(GuiGraphics g, String s, int x, int y) {
        g.drawString(font, PergaminhoUi.titulo(s.toUpperCase(java.util.Locale.ROOT)), x, y, PergaminhoUi.LACRE, false);
    }

    private void ajuda(GuiGraphics g, String s, int x, int y) {
        for (FormattedCharSequence l : font.split(PergaminhoUi.italico(s), rw)) {
            g.drawString(font, l, x, y, PergaminhoUi.SUAVE, false);
            y += 11;
        }
    }

    /** o fundo do campo de uma linha (o EditBox fica por cima, sem borda própria). */
    private void fundo(GuiGraphics g, int x, int y, int w) {
        boolean foco = false;
        for (var c : children()) {
            if (c instanceof EditBox e && e.isFocused() && e.getX() == x + 5 && e.getY() == y + 5) foco = true;
        }
        g.renderOutline(x, y, w, 18, foco ? PergaminhoUi.OURO : 0xff6b4f32);
    }

    /** os fundos escuros dos campos de uma linha vão por baixo dos widgets. */
    private void fundosEscuros(GuiGraphics g) {
        for (var c : children()) {
            if (c instanceof EditBox e) {
                g.fill(e.getX() - 5, e.getY() - 5, e.getX() + e.getWidth() + 5, e.getY() + 13, 0xff2b2017);
            }
        }
    }

}
