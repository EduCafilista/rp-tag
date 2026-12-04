package dev.rptag.escudo;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** (5.78.26) Cliente -> servidor: "bati nesta cúpula" (o servidor confere distância, lado e tempo). */
public record CupulaSocoPayload(int id) implements CustomPacketPayload {
    public static final Type<CupulaSocoPayload> TYPE = new Type<>(Escudo.rl("cupula_soco"));
    public static final StreamCodec<ByteBuf, CupulaSocoPayload> STREAM_CODEC = StreamCodec.of(
            (b, p) -> ByteBufCodecs.VAR_INT.encode(b, p.id), b -> new CupulaSocoPayload(ByteBufCodecs.VAR_INT.decode(b)));
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
