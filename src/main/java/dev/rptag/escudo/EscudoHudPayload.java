package dev.rptag.escudo;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** (5.78.25) Servidor -> dono do escudo: golpes levados, vida da cúpula e recarga dela. */
public record EscudoHudPayload(int golpes, int golpesMax, int cupulaHp, int cupulaMax, int cupulaCdTicks) implements CustomPacketPayload {
    public static final Type<EscudoHudPayload> TYPE = new Type<>(Escudo.rl("escudo_hud"));
    public static final StreamCodec<ByteBuf, EscudoHudPayload> STREAM_CODEC = StreamCodec.of(
            (b, p) -> {
                ByteBufCodecs.VAR_INT.encode(b, p.golpes); ByteBufCodecs.VAR_INT.encode(b, p.golpesMax);
                ByteBufCodecs.VAR_INT.encode(b, p.cupulaHp); ByteBufCodecs.VAR_INT.encode(b, p.cupulaMax);
                ByteBufCodecs.VAR_INT.encode(b, p.cupulaCdTicks);
            },
            b -> new EscudoHudPayload(ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b),
                    ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b)));
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
