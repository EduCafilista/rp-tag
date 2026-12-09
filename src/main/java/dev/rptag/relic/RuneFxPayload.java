package dev.rptag.relic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Servidor -> clientes próximos: efeito visual de uma runa. */
public record RuneFxPayload(int kind, int rune, double x, double y, double z, int entity, int life) implements CustomPacketPayload {
    public static final int HEAL = 0, PRIDE = 1, SHOCK = 2, BLAST = 3, DOME = 4, HALO = 5, SAVE = 6, DRAIN = 7, BURST = 8, CROWN = 9, CONSUMED = 10;

    public static final Type<RuneFxPayload> TYPE = new Type<>(Relic.rl("rune_fx"));
    public static final StreamCodec<ByteBuf, RuneFxPayload> STREAM_CODEC = StreamCodec.of(
            (b, p) -> {
                ByteBufCodecs.VAR_INT.encode(b, p.kind); ByteBufCodecs.VAR_INT.encode(b, p.rune);
                b.writeDouble(p.x); b.writeDouble(p.y); b.writeDouble(p.z);
                ByteBufCodecs.VAR_INT.encode(b, p.entity); ByteBufCodecs.VAR_INT.encode(b, p.life);
            },
            b -> new RuneFxPayload(ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b),
                    b.readDouble(), b.readDouble(), b.readDouble(),
                    ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b)));
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
