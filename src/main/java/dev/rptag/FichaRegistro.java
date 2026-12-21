package dev.rptag;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

/**
 * O pergaminho de um jogador guardado no mundo: o rascunho, a versão SELADA (confirmada), a
 * skin do momento em que ele salvou e a última casa vista.
 *
 * <p>(5.78.41) {@code entregue} agora conta o PERGAMINHO (chave nova no save): quem já tinha
 * recebido o tablet recebe o pergaminho uma vez.
 */
public record FichaRegistro(FichaPersonagem rascunho, FichaPersonagem confirmada,
        boolean edicaoLiberada, int etapa, long revisao, boolean entregue,
        String skinUrl, String skinModel, String casa) {

    /** etapas do pergaminho: 0 nome · 1 idade/ano · 2 origem · 3 varinha · 4 talentos · 5 história · 6 selar. */
    public static final int ULTIMA_ETAPA = 6;

    public FichaRegistro {
        java.util.Objects.requireNonNull(rascunho);
        skinUrl = skinUrl == null ? "" : skinUrl;
        skinModel = skinModel == null ? "" : skinModel;
        casa = casa == null || !Casas.CASAS.containsKey(casa) ? "" : casa;
        if (!SkinFicha.urlValida(skinUrl) || !SkinFicha.modeloValido(skinModel))
            throw new IllegalArgumentException("Skin inv\u00e1lida.");
        if (etapa < 0 || etapa > ULTIMA_ETAPA || revisao < 0)
            throw new IllegalArgumentException("Registro de pergaminho inválido.");
        String error = rascunho.validationError(false);
        if (!error.isEmpty()) throw new IllegalArgumentException(error);
        if (confirmada != null && !confirmada.validationError(true).isEmpty())
            throw new IllegalArgumentException("Pergaminho selado inválido.");
    }

    public static FichaRegistro inicial(Persona persona) {
        // Nomes aceitos pelo cadastro antigo não podem impedir login ou abertura do pergaminho.
        String text = persona.name().replaceAll("(?i)§[0-9a-fk-orx]", "");
        StringBuilder safe = new StringBuilder();
        text.codePoints().filter(c -> c != '§' && !Character.isISOControl(c)).forEach(c -> {
            if (safe.length() + Character.charCount(c) <= 32) safe.appendCodePoint(c);
        });
        String idade = persona.age() > 0 && persona.age() <= 999 ? Integer.toString(persona.age()) : "";
        return new FichaRegistro(FichaPersonagem.EMPTY.comCampo(FichaPersonagem.NOME, safe.toString())
                .comCampo(FichaPersonagem.IDADE, idade),
                null, false, 0, 0, false, "", "", "");
    }

    public boolean podeEditar() { return confirmada == null || edicaoLiberada; }

    public FichaRegistro atualizar(FichaPersonagem respostas, int step, long expected, boolean confirmar) {
        if (expected != revisao) throw new IllegalStateException("O pergaminho mudou em outra sessão. Confira a versão do servidor antes de reenviar.");
        if (!podeEditar()) throw new IllegalStateException("O pergaminho está selado. Peça a um administrador para liberar.");
        String error = respostas.validationError(confirmar);
        if (!error.isEmpty()) throw new IllegalArgumentException(error);
        FichaPersonagem next = confirmar ? respostas.normalizada() : respostas;
        return new FichaRegistro(next, confirmar ? next : confirmada, !confirmar && edicaoLiberada,
                step, Math.addExact(revisao, 1), entregue, skinUrl, skinModel, casa);
    }

    public FichaRegistro liberarEdicao() {
        if (podeEditar()) return this;
        return new FichaRegistro(confirmada, confirmada, true, 0, Math.addExact(revisao, 1), entregue,
                skinUrl, skinModel, casa);
    }

    public FichaRegistro comEntregue() {
        return new FichaRegistro(rascunho, confirmada, edicaoLiberada, etapa, revisao, true, skinUrl, skinModel, casa);
    }

    /** A skin não mexe na revisão: trocar de skin não invalida o texto que está sendo escrito. */
    public FichaRegistro comSkin(String url, String modelo) {
        String u = url == null ? "" : url;
        String m = modelo == null ? "" : modelo;
        if (!SkinFicha.urlValida(u) || !SkinFicha.modeloValido(m)) return this;
        if (u.equals(skinUrl) && m.equals(skinModel)) return this;
        return new FichaRegistro(rascunho, confirmada, edicaoLiberada, etapa, revisao, entregue, u, m, casa);
    }

    /** A casa vem do Chapéu Seletor (tag no jogador); aqui só fica guardada para quando ele estiver offline. */
    public FichaRegistro comCasa(String novaCasa) {
        String c = novaCasa == null ? "" : novaCasa;
        if (c.equals(casa) || !c.isEmpty() && !Casas.CASAS.containsKey(c)) return this;
        return new FichaRegistro(rascunho, confirmada, edicaoLiberada, etapa, revisao, entregue, skinUrl, skinModel, c);
    }

    public boolean temSkin() {
        return !skinUrl.isEmpty();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.put("Draft", rascunho.save());
        if (confirmada != null) tag.put("Confirmed", confirmada.save());
        tag.putBoolean("Editable", edicaoLiberada);
        tag.putInt("Step", etapa);
        tag.putLong("Revision", revisao);
        tag.putBoolean("PergaminhoDelivered", entregue);
        tag.putString("SkinUrl", skinUrl);
        tag.putString("SkinModel", skinModel);
        tag.putString("Casa", casa);
        return tag;
    }

    public static FichaRegistro load(CompoundTag tag) {
        FichaPersonagem confirmada = null;
        boolean liberada = tag.getBoolean("Editable");
        if (tag.contains("Confirmed")) {
            try {
                confirmada = FichaPersonagem.load(tag.getCompound("Confirmed"));
                if (!confirmada.validationError(true).isEmpty()) {
                    confirmada = null;
                }
            } catch (RuntimeException erro) {
                confirmada = null;
            }
        }
        int etapa = Math.max(0, Math.min(ULTIMA_ETAPA, tag.getInt("Step")));
        return new FichaRegistro(FichaPersonagem.load(tag.getCompound("Draft")), confirmada,
                liberada, etapa, Math.max(0, tag.getLong("Revision")), tag.getBoolean("PergaminhoDelivered"),
                tag.getString("SkinUrl"), tag.getString("SkinModel"), tag.getString("Casa"));
    }

    public void write(FriendlyByteBuf buf) {
        rascunho.write(buf);
        buf.writeBoolean(confirmada != null);
        if (confirmada != null) confirmada.write(buf);
        buf.writeBoolean(edicaoLiberada).writeVarInt(etapa).writeVarLong(revisao).writeBoolean(entregue);
        buf.writeUtf(skinUrl, SkinFicha.URL_MAX).writeUtf(skinModel, 16).writeUtf(casa, 16);
    }

    public static FichaRegistro read(FriendlyByteBuf buf) {
        FichaPersonagem draft = FichaPersonagem.read(buf);
        FichaPersonagem confirmed = buf.readBoolean() ? FichaPersonagem.read(buf) : null;
        return new FichaRegistro(draft, confirmed, buf.readBoolean(), buf.readVarInt(), buf.readVarLong(), buf.readBoolean(),
                buf.readUtf(SkinFicha.URL_MAX), buf.readUtf(16), buf.readUtf(16));
    }
}
