package dev.rptag.client;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;

/**
 * (5.7.2) Cache do cliente com o TÍTULO de cada jogador, recebido por
 * {@code TituloSyncPayload}. Serve pro NAMETAG acima da cabeça — o TAB e o
 * chat o próprio servidor já monta com título.
 *
 * <p>Regra da casa: qualquer erro aqui só NÃO desenha o título; nunca derruba
 * o jogo.
 */
public final class ClientTitulos {

    /** Um título: etiqueta colorida na frente + texto pessoal depois do nome. */
    public record Titulo(String etiqueta, int cor, String personalizado, int corPessoal) {

        public boolean vazio() {
            return (etiqueta == null || etiqueta.isEmpty())
                    && (personalizado == null || personalizado.isEmpty())
                    && !dev.rptag.TituloEstilo.colorido(cor);
        }
    }

    private static final Map<UUID, Titulo> TITULOS = new ConcurrentHashMap<>();

    private ClientTitulos() {
    }

    public static void set(UUID id, String etiqueta, int cor, String personalizado, int corPessoal) {
        Titulo t = new Titulo(etiqueta == null ? "" : etiqueta, cor,
                personalizado == null ? "" : personalizado,
                corPessoal < 0 ? 0xFFFFFF : corPessoal);
        if (t.vazio()) {
            TITULOS.remove(id);
        } else {
            TITULOS.put(id, t);
        }
    }

    public static Titulo get(UUID id) {
        return TITULOS.get(id);
    }

    /** Limpa tudo (troca de servidor/mundo: nada de título do mundo anterior). */
    public static void limpar() {
        TITULOS.clear();
    }

    /** Envolve o nome do nametag: {@code [Sagrado] Nome [O Ferreiro]}. */
    public static Component aplicar(UUID id, Component nome) {
        try {
            Titulo t = TITULOS.get(id);
            if (t == null || t.vazio()) {
                return nome;
            }
            // (5.78.9) anti-duplicação: se outro mod (ex.: Hidden Names sem animação) preservou o
            // displayName que já trazia o título, não empilha [Classe] [Classe] Nome.
            if (dev.rptag.HiddenNamesCompat.jaTemTitulo(nome, t.etiqueta(), t.personalizado())) {
                // (5.78.31) já veio montado do servidor: se é colorido, só re-anima as cores
                return dev.rptag.TituloEstilo.colorido(t.cor())
                        ? dev.rptag.TituloEstilo.arcoIris(nome, dev.rptag.TituloEstilo.faseAgora()) : nome;
            }
            MutableComponent out = Component.empty();
            if (!t.etiqueta().isEmpty()) {
                // (5.10.1) o MESMO TituloEstilo do servidor: o nametag fica
                // idêntico ao chat/TAB (gradiente + colchetes apagados)
                out.append(dev.rptag.TituloEstilo.etiqueta(t.etiqueta(), t.cor()));
                out.append(Component.literal(" "));
            }
            out.append(nome);
            if (!t.personalizado().isEmpty()) {
                // (5.9.0) cor do título pessoal escolhida no /titulo cor pessoal
                MutableComponent pes = dev.rptag.TituloEstilo.pessoal(t.personalizado(), t.corPessoal());
                // (5.78.31) só o pessoal colorido: anima só ele
                if (!dev.rptag.TituloEstilo.colorido(t.cor()) && dev.rptag.TituloEstilo.colorido(t.corPessoal())) {
                    pes = dev.rptag.TituloEstilo.arcoIris(pes, dev.rptag.TituloEstilo.faseAgora() + 0.5f);
                }
                out.append(pes);
            }
            // (5.78.31) colorido: título + NOME + pessoal em arco-íris ANIMADO (TAB e nome acima da cabeça
            // chamam isto a cada quadro, então a cor anda sozinha, sem pacote nenhum)
            if (dev.rptag.TituloEstilo.colorido(t.cor())) {
                return dev.rptag.TituloEstilo.arcoIris(out, dev.rptag.TituloEstilo.faseAgora());
            }
            return out;
        } catch (Throwable erro) {
            return nome;
        }
    }
}
