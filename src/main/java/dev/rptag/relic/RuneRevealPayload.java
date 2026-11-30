package dev.rptag.relic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/** Servidor -> apenas o dono da Runa da Memória: criaturas reveladas (ninguém mais recebe). */
public record RuneRevealPayload(List<Integer> hostile, List<Integer> other, int duration) implements CustomPacketPayload {
    public static final Type<RuneRevealPayload> TYPE = new Type<>(Relic.rl("rune_reveal"));
    public static final StreamCodec<ByteBuf, RuneRevealPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(256)), RuneRevealPayload::hostile,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(256)), RuneRevealPayload::other,
            ByteBufCodecs.VAR_INT, RuneRevealPayload::duration,
            RuneRevealPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
