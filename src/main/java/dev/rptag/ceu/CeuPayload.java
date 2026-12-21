package dev.rptag.ceu;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * (5.78.42) Servidor -> jogador: um evento do céu começou (ou acabou, com {@code tipo < 0}).
 *
 * <p>{@code canal} 0 = evento chamado pelo adm; 1 = o céu do Chapéu Seletor (curto, por cima).
 * {@code casa} = índice em velmore/phoenix/drakoria/draven (-1 = nenhuma); {@code cor} = RGB
 * (lua); {@code pontos} = os 4 placares da Taça; {@code nome} = quem foi escolhido.
 */
public record CeuPayload(int canal, int tipo, long inicio, int duracao, int casa, int cor, int[] pontos, String nome)
        implements CustomPacketPayload {

    public static final int ESTRELAS = 0, AURORA = 1, LUA = 2, COMETA = 3, FENDA = 4, LANTERNAS = 5, TACA = 6, ESCOLHA = 7;
    public static final String[] CASAS = {"velmore", "phoenix", "drakoria", "draven"};

    public static CeuPayload parar(int canal) {
        return new CeuPayload(canal, -1, 0, 0, -1, 0, new int[4], "");
    }

    public static int indiceCasa(String id) {
        for (int i = 0; i < CASAS.length; i++) if (CASAS[i].equals(id)) return i;
        return -1;
    }

    public static final Type<CeuPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("rptag", "ceu"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CeuPayload> STREAM_CODEC = StreamCodec.of(
            (b, p) -> {
                b.writeVarInt(p.canal).writeVarInt(p.tipo).writeVarLong(p.inicio).writeVarInt(p.duracao);
                b.writeVarInt(p.casa).writeInt(p.cor);
                for (int i = 0; i < 4; i++) b.writeVarInt(i < p.pontos.length ? p.pontos[i] : 0);
                b.writeUtf(p.nome == null ? "" : p.nome, 64);
            },
            b -> {
                int canal = b.readVarInt(), tipo = b.readVarInt();
                long inicio = b.readVarLong();
                int dur = b.readVarInt(), casa = b.readVarInt(), cor = b.readInt();
                int[] pts = new int[4];
                for (int i = 0; i < 4; i++) pts[i] = b.readVarInt();
                return new CeuPayload(canal, tipo, inicio, dur, casa, cor, pts, b.readUtf(64));
            });

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
