package dev.rptag;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** (5.78.41) cliente -> servidor: salvar o rascunho do pergaminho (ou selar, se confirmar). */
public record PergaminhoUpdatePayload(long revisao, int requestId, FichaPersonagem respostas, int etapa, boolean confirmar)
        implements CustomPacketPayload {
    public static final Type<PergaminhoUpdatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RPTagMod.MODID, "pergaminho_update"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PergaminhoUpdatePayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> { buf.writeVarLong(p.revisao).writeVarInt(p.requestId); p.respostas.write(buf); buf.writeVarInt(p.etapa).writeBoolean(p.confirmar); },
            buf -> new PergaminhoUpdatePayload(buf.readVarLong(), buf.readVarInt(), FichaPersonagem.read(buf), buf.readVarInt(), buf.readBoolean()));
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
