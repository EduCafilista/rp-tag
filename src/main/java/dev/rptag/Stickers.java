package dev.rptag;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;

/**
 * ADESIVOS do balao de fala (3.10.0): 64 emojis COLORIDOS em pixel-art,
 * salvos como fonte de bitmap do jogo (imagens de verdade, nada de emote
 * preto e branco). Fluem JUNTO com o texto, como emoji de celular.
 *
 * <p>Cada adesivo e um caractere reservado (U+E000 a U+E02F) com o estilo
 * apontando para a fonte {@code rptag:stickers} — quem desenha a imagem e o
 * proprio motor de texto do Minecraft.
 */
public final class Stickers {

    /** Fonte dos adesivos (assets/rptag/font/stickers.json). */
    public static final ResourceLocation FONT =
            ResourceLocation.fromNamespaceAndPath(RPTagMod.MODID, "stickers");

    /** Quantidade de adesivos (8 colunas na sprite sheet). (5.78.32) 80 -> 128: atlas cheio (8 x 16). */
    public static final int COUNT = 128;

    /** Primeiro adesivo da pagina FOFA (bichinhos, espaco e magia). */
    public static final int CUTE_FROM = 48;

    /** (5.78.32) Primeiro adesivo da pagina RP & ALIENS (aliens, rostos, fantasia, cassino, bichos). */
    public static final int RP_FROM = 80;

    /** Paginas do teclado de adesivos: 0 = classicos, 1 = fofos, 2 = RP & aliens. */
    public static final int PAGES = 3;

    /** @return quantos adesivos a pagina pedida tem. */
    public static int pageCount(int page) {
        return page == 2 ? COUNT - RP_FROM : page == 1 ? RP_FROM - CUTE_FROM : CUTE_FROM;
    }

    /** @return indice GLOBAL do primeiro adesivo da pagina pedida. */
    public static int pageStart(int page) {
        return page == 2 ? RP_FROM : page == 1 ? CUTE_FROM : 0;
    }

    /** Glifos dos 48 adesivos (grade 8 x 6 da sprite sheet). */
    public static final String[] GLYPHS = new String[COUNT];

    /** Nomes (para o tooltip do teclado de adesivos). */
    public static final String[] NAMES = {
            "Coração", "Coração roxo", "Coração azul", "Coração verde",
            "Coração amarelo", "Coração partido", "Estrela", "Brilho",
            "Trevo", "Fogo", "Raio", "Lua",
            "Sol", "Flor", "Broto", "Gota",
            "Nota musical", "Notas", "Espada", "Escudo",
            "Poção", "Ovo", "Coroa", "Diamante",
            "Balão", "Bolo", "Maçã", "Morango",
            "Moeda", "Dado", "Feliz", "Sorriso",
            "Chorando", "Bravo", "Dormindo", "Surpreso",
            "Óculos", "Língua", "Gato", "Cachorro",
            "Coelho", "Urso", "Pintinho", "Peixe",
            "Exclamação", "Interrogação", "Balão de fala", "Zzz",
            "Laço preto", "Dinossauro", "Planeta", "Galáxia",
            "Foguete", "Arco-íris", "Patinha", "Borboleta",
            "Chapéu de mago", "Unicórnio", "Raposa", "Pinguim",
            "Cogumelo", "Fantasma", "Rex", "Varinha mágica",
            "Sudoro", "Apaixonado", "Olhos de coração", "Festa",
            "100", "Alvo", "Presente", "Chocolate",
            "Bala", "Pirulito", "Cenoura", "Panda",
            "Dizzy", "Papai Noel", "Fada", "Coelhinho",
            // (5.78.32) pagina RP & ALIENS (arte: Noto Emoji, Apache 2.0)
            "Alien", "Alien de fliperama", "Disco voador", "Robô",
            "Bola de cristal", "Cometa", "Olho grego", "Vela",
            "Rindo de chorar", "Pensando", "Óculos escuros", "Gritando",
            "Diabinho", "Anjinho", "Palhaço", "Caveira",
            "Pidão", "Sorrisinho", "Silêncio", "Cabeça explodindo",
            "Revirando os olhos", "Congelando", "Enjoado", "Continência",
            "Mago", "Vampiro", "Zumbi", "Sereia",
            "Caixão", "Chave antiga", "Pergaminho", "Arco e flecha",
            "Machado", "Bomba", "Saco de dinheiro", "Cerveja",
            "Coringa", "Caça-níquel", "Lobo", "Morcego",
            "Aranha", "Cobra", "Coruja", "Rosa",
            "Atenção", "Floco de neve", "Troféu", "Joinha"
    };

    static {
        for (int i = 0; i < COUNT; i++) {
            GLYPHS[i] = new String(Character.toChars(0xE000 + i));
        }
    }

    private Stickers() {
    }

    public static boolean isStickerChar(int codePoint) {
        return codePoint >= 0xE000 && codePoint < 0xE000 + COUNT;
    }

    /**
     * Sequencia renderizavel do adesivo (FormattedCharSequence com a fonte de
     * imagem) — o MESMO caminho usado pelo balao no mundo, garantindo que o
     * emoji aparece identico na tela e sobre a cabeca.
     */
    public static net.minecraft.util.FormattedCharSequence seq(String glyph) {
        Style st = stickerStyle();
        return sink -> {
            glyph.codePoints().forEach(cp -> sink.accept(0, st, cp));
            return true;
        };
    }

    /** Estilo que renderiza o caractere como adesivo colorido. */
    public static Style stickerStyle() {
        return Style.EMPTY.withFont(FONT);
    }

    /** Botao de adesivo na tela: mostra o glifo colorido (ou um traco se vazio). */
    public static Component label(String glyph) {
        if (glyph == null || glyph.isEmpty()) {
            return Component.literal("—");
        }
        return Component.literal(glyph).withStyle(Style.EMPTY.withFont(FONT).withItalic(false));
    }

    /**
     * Monta o texto do balao como COMPONENTE: caracteres-adesivo ganham a
     * fonte de imagem; o resto fica no texto normal (herda a cor).
     */
    public static MutableComponent styled(String s) {
        MutableComponent out = Component.empty();
        StringBuilder plain = new StringBuilder();
        int i = 0;
        while (i < s.length()) {
            int cp = s.codePointAt(i);
            if (isStickerChar(cp)) {
                if (plain.length() > 0) {
                    out = out.append(plain.toString());
                    plain.setLength(0);
                }
                out = out.append(Component.literal(new String(Character.toChars(cp)))
                        .withStyle(stickerStyle()));
                i += Character.charCount(cp);
            } else {
                plain.appendCodePoint(cp);
                i++;
            }
        }
        if (plain.length() > 0) {
            out = out.append(plain.toString());
        }
        return out;
    }
}
