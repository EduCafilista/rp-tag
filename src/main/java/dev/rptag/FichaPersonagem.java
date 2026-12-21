package dev.rptag;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

/**
 * (5.78.41) O QUE ESTÁ ESCRITO NO PERGAMINHO DO ALUNO.
 *
 * <p>Era a ficha do tablet (nome, idade, origem, habilidades, história). Para o SMP de magia o
 * dono pediu o pergaminho com: nome, idade, <b>ano da escola</b>, <b>origem e família</b>,
 * <b>varinha</b>, <b>talentos e matérias favoritas</b> e a <b>história</b>. A casa não fica aqui:
 * quem escolhe é o Chapéu Seletor, e o registro guarda só a última casa vista
 * ({@link FichaRegistro#casa()}).
 *
 * <p>A varinha é um campo só, com as quatro partes separadas por {@code |}
 * (madeira | núcleo | tamanho | flexibilidade) — ver {@link #partesVarinha(String)}.
 *
 * <p>Saves antigos (Campo0..Campo4 do tablet) continuam abrindo: origem vira "origem e família",
 * habilidades vira "talentos" e a história fica igual.
 */
public record FichaPersonagem(String nome, String idade, String ano, String origem, String varinha,
        String talentos, String historia) {

    public static final int CAMPOS = 7;
    public static final int NOME = 0, IDADE = 1, ANO = 2, ORIGEM = 3, VARINHA = 4, TALENTOS = 5, HISTORIA = 6;
    private static final String[] CHAVES = {"Nome", "Idade", "Ano", "Origem", "Varinha", "Talentos", "Historia"};
    public static final int[] LIMITES = {32, 3, 1, 400, 140, 300, 3000};
    public static final int PARTE_VARINHA_MAX = 32;
    public static final FichaPersonagem EMPTY = new FichaPersonagem("", "", "", "", "", "", "");

    public FichaPersonagem {
        java.util.Objects.requireNonNull(nome);
        java.util.Objects.requireNonNull(idade);
        java.util.Objects.requireNonNull(ano);
        java.util.Objects.requireNonNull(origem);
        java.util.Objects.requireNonNull(varinha);
        java.util.Objects.requireNonNull(talentos);
        java.util.Objects.requireNonNull(historia);
    }

    public String campo(int index) {
        return switch (index) {
            case NOME -> nome;
            case IDADE -> idade;
            case ANO -> ano;
            case ORIGEM -> origem;
            case VARINHA -> varinha;
            case TALENTOS -> talentos;
            case HISTORIA -> historia;
            default -> throw new IllegalArgumentException("Campo inválido.");
        };
    }

    public FichaPersonagem comCampo(int index, String value) {
        String[] v = valores();
        v[index] = value == null ? "" : value;
        return de(v);
    }

    private String[] valores() {
        String[] v = new String[CAMPOS];
        for (int i = 0; i < CAMPOS; i++) {
            v[i] = campo(i);
        }
        return v;
    }

    private static FichaPersonagem de(String[] v) {
        return new FichaPersonagem(v[0], v[1], v[2], v[3], v[4], v[5], v[6]);
    }

    /** campos que aceitam quebra de linha. */
    private static boolean multilinha(int i) {
        return i == ORIGEM || i == TALENTOS || i == HISTORIA;
    }

    public String validationError(boolean complete) {
        for (int i = 0; i < CAMPOS; i++) {
            String value = campo(i);
            if (value.length() > LIMITES[i]) {
                return "O texto passou do limite de caracteres.";
            }
            final boolean ml = multilinha(i);
            if (value.codePoints().anyMatch(c -> c == '§' || Character.isISOControl(c) && !(ml && c == '\n'))) {
                return "O texto tem caracteres não permitidos.";
            }
        }
        if (!idade.isEmpty() && !idade.matches("[0-9]{1,3}")) {
            return "Use só números na idade.";
        }
        if (!ano.isEmpty() && !ano.matches("[1-7]")) {
            return "O ano da escola vai do 1º ao 7º.";
        }
        for (String parte : partesVarinha(varinha)) {
            if (parte.length() > PARTE_VARINHA_MAX) {
                return "Cada parte da varinha tem até " + PARTE_VARINHA_MAX + " letras.";
            }
        }
        if (complete) {
            if (nome.isBlank()) {
                return "Escreva o nome do seu personagem.";
            }
            if (idade.isBlank()) {
                return "Escreva a idade do seu personagem.";
            }
            if (historia.isBlank()) {
                return "Conte a história do seu personagem antes de selar.";
            }
            int anos = Integer.parseInt(idade);
            if (anos < 1 || anos > 999) {
                return "A idade vai de 1 a 999 anos.";
            }
        }
        return "";
    }

    public FichaPersonagem normalizada() {
        String[] v = valores();
        for (int i = 0; i < CAMPOS; i++) {
            v[i] = v[i].strip();
        }
        v[IDADE] = Integer.toString(Integer.parseInt(v[IDADE]));
        String[] p = partesVarinha(v[VARINHA]);
        for (int i = 0; i < p.length; i++) {
            p[i] = p[i].strip();
        }
        v[VARINHA] = juntarVarinha(p);
        return de(v);
    }

    // ------------------------------------------------------------------ varinha

    /** sempre 4 partes: madeira, núcleo, tamanho, flexibilidade (vazias se faltar). */
    public static String[] partesVarinha(String varinha) {
        String[] out = {"", "", "", ""};
        if (varinha == null || varinha.isEmpty()) {
            return out;
        }
        String[] p = varinha.split("\\|", -1);
        for (int i = 0; i < 4 && i < p.length; i++) {
            out[i] = p[i];
        }
        return out;
    }

    public static String juntarVarinha(String[] partes) {
        boolean vazio = true;
        for (String p : partes) {
            if (p != null && !p.isBlank()) {
                vazio = false;
            }
        }
        if (vazio) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            if (i > 0) {
                sb.append('|');
            }
            String p = i < partes.length && partes[i] != null ? partes[i].replace("|", "") : "";
            sb.append(p);
        }
        return sb.toString();
    }

    /** "Madeira de salgueiro, núcleo de pena de fênix, 28 cm, flexível" (só o que estiver preenchido). */
    public static String varinhaPorExtenso(String varinha) {
        String[] p = partesVarinha(varinha);
        java.util.List<String> partes = new java.util.ArrayList<>();
        if (!p[0].isBlank()) partes.add("Madeira de " + p[0].strip());
        if (!p[1].isBlank()) partes.add("núcleo de " + p[1].strip());
        if (!p[2].isBlank()) partes.add(p[2].strip());
        if (!p[3].isBlank()) partes.add(p[3].strip());
        String s = String.join(", ", partes);
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** talentos separados por vírgula ou quebra de linha (cada um vira uma etiqueta). */
    public static java.util.List<String> listaTalentos(String talentos) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (talentos == null) {
            return out;
        }
        for (String t : talentos.split("[,;\\n]")) {
            if (!t.isBlank()) {
                out.add(t.strip());
            }
        }
        return out;
    }

    /** a primeira frase da história (vai no cartão do Mural). */
    public static String primeiraFrase(String historia, int max) {
        if (historia == null) {
            return "";
        }
        String h = historia.strip().replace('\n', ' ');
        int fim = -1;
        for (int i = 0; i < h.length(); i++) {
            char c = h.charAt(i);
            if (c == '.' || c == '!' || c == '?') {
                fim = i + 1;
                break;
            }
        }
        String frase = fim > 0 ? h.substring(0, fim) : h;
        if (frase.length() > max) {
            frase = frase.substring(0, Math.max(0, max - 1)).strip() + "…";
        }
        return frase;
    }

    // ------------------------------------------------------------------ save

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        for (int i = 0; i < CAMPOS; i++) {
            tag.putString(CHAVES[i], campo(i));
        }
        return tag;
    }

    public static FichaPersonagem load(CompoundTag tag) {
        String[] v = new String[CAMPOS];
        if (tag.contains("Nome")) {
            for (int i = 0; i < CAMPOS; i++) {
                v[i] = tag.getString(CHAVES[i]);
            }
        } else {
            // ficha antiga do tablet (5.2.0 .. 5.78.40)
            v[NOME] = tag.getString("Campo0");
            v[IDADE] = tag.getString("Campo1");
            v[ANO] = "";
            v[ORIGEM] = tag.getString("Campo2");
            v[VARINHA] = "";
            v[TALENTOS] = tag.getString("Campo3");
            v[HISTORIA] = tag.getString("Campo4");
        }
        for (int i = 0; i < CAMPOS; i++) {
            if (v[i].length() > LIMITES[i]) {
                v[i] = v[i].substring(0, LIMITES[i]);
            }
        }
        if (!v[IDADE].matches("[0-9]{0,3}")) {
            v[IDADE] = "";
        }
        if (!v[ANO].matches("[1-7]?")) {
            v[ANO] = "";
        }
        FichaPersonagem ficha = de(v);
        String error = ficha.validationError(false);
        if (!error.isEmpty()) {
            throw new IllegalArgumentException(error);
        }
        return ficha;
    }

    public void write(FriendlyByteBuf buf) {
        for (int i = 0; i < CAMPOS; i++) {
            buf.writeUtf(campo(i), LIMITES[i]);
        }
    }

    public static FichaPersonagem read(FriendlyByteBuf buf) {
        String[] v = new String[CAMPOS];
        for (int i = 0; i < CAMPOS; i++) {
            v[i] = buf.readUtf(LIMITES[i]);
        }
        return de(v);
    }
}
