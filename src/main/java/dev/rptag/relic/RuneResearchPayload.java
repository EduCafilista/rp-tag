package dev.rptag.relic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/** Cliente -> servidor: sequência de estrelas clicada pelo jogador na tela da constelação. */
public record RuneResearchPayload(int rune, List<Integer> order) implements CustomPacketPayload {
    public static final Type<RuneResearchPayload> TYPE = new Type<>(Relic.rl("rune_research"));
    public static final StreamCodec<ByteBuf, RuneResearchPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RuneResearchPayload::rune,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(32)), RuneResearchPayload::order,
            RuneResearchPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
