package dev.rptag.eclipse;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * (5.78.35) Servidor -> jogador: o Eclipse Mágico começou ({@code inicio} = gameTime do mundo,
 * {@code duracao} em ticks). {@code duracao <= 0} = acabou / saiu da região.
 */
public record EclipsePayload(long inicio, int duracao) implements CustomPacketPayload {
    public static final Type<EclipsePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("rptag", "eclipse"));
    public static final StreamCodec<ByteBuf, EclipsePayload> STREAM_CODEC = StreamCodec.of(
            (b, p) -> { ByteBufCodecs.VAR_LONG.encode(b, p.inicio); ByteBufCodecs.VAR_INT.encode(b, p.duracao); },
            b -> new EclipsePayload(ByteBufCodecs.VAR_LONG.decode(b), ByteBufCodecs.VAR_INT.decode(b)));
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
