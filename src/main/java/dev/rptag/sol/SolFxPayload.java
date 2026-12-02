package dev.rptag.sol;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Servidor -> clientes próximos: efeito visual. a/b = pontos (início/fim), entity >= 0 = segue essa entidade. */
public record SolFxPayload(int kind, Vec3 a, Vec3 b, int entity, int life) implements CustomPacketPayload {
    public static final int ORB_CHARGE = 0, ORB = 1, EXPLODE = 2, BEAM_CHARGE = 3, BEAM = 4, ROAR = 5;

    /** (5.78.21) Vec3 não tem STREAM_CODEC no 1.21.1: 3 doubles. */
    private static final StreamCodec<io.netty.buffer.ByteBuf, Vec3> VEC = StreamCodec.of(
            (buf, v) -> { buf.writeDouble(v.x); buf.writeDouble(v.y); buf.writeDouble(v.z); },
            buf -> new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()));

    public static final Type<SolFxPayload> TYPE = new Type<>(Sol.rl("sol_fx"));
    public static final StreamCodec<io.netty.buffer.ByteBuf, SolFxPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SolFxPayload::kind,
            VEC, SolFxPayload::a,
            VEC, SolFxPayload::b,
            ByteBufCodecs.VAR_INT, SolFxPayload::entity,
            ByteBufCodecs.VAR_INT, SolFxPayload::life,
            SolFxPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
