package dev.rptag;

import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * (5.78.41) cliente -> servidor: um pedido simples da tela do pergaminho.
 * <ul>
 *   <li>{@link #MURAL}: "me manda o Mural dos alunos";</li>
 *   <li>{@link #VER}: "abre o pergaminho de {@code alvo}" (clicou num cartão do Mural);</li>
 *   <li>{@link #MEU}: "abre o meu" (voltar do Mural para o próprio).</li>
 * </ul>
 */
public record PergaminhoPedidoPayload(int tipo, UUID alvo) implements CustomPacketPayload {
    public static final int MURAL = 0, VER = 1, MEU = 2;
    private static final UUID NINGUEM = new UUID(0L, 0L);

    public static PergaminhoPedidoPayload mural() { return new PergaminhoPedidoPayload(MURAL, NINGUEM); }
    public static PergaminhoPedidoPayload meu() { return new PergaminhoPedidoPayload(MEU, NINGUEM); }
    public static PergaminhoPedidoPayload ver(UUID alvo) { return new PergaminhoPedidoPayload(VER, alvo); }

    public static final Type<PergaminhoPedidoPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RPTagMod.MODID, "pergaminho_pedido"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PergaminhoPedidoPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> buf.writeVarInt(p.tipo).writeUUID(p.alvo),
            buf -> new PergaminhoPedidoPayload(buf.readVarInt(), buf.readUUID()));
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
