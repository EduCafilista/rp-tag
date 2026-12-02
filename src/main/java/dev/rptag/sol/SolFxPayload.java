package dev.rptag.sol;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Servidor -> clientes próximos: efeito visual. a/b = pontos (início/fim), entity >= 0 = segue essa entidade. */
public record SolFxPayload(int kind, Vec3 a, Vec3 b, int entity, int life) implements CustomPacketPayload {
    public static final int ORB_CHARGE = 0, ORB = 1, EXPLODE = 2, BEAM_CHARGE = 3, BEAM = 4, ROAR = 5;

    public static final Type<SolFxPayload> TYPE = new Type<>(Sol.rl("sol_fx"));
    public static final StreamCodec<io.netty.buffer.ByteBuf, SolFxPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SolFxPayload::kind,
            Vec3.STREAM_CODEC, SolFxPayload::a,
            Vec3.STREAM_CODEC, SolFxPayload::b,
            ByteBufCodecs.VAR_INT, SolFxPayload::entity,
            ByteBufCodecs.VAR_INT, SolFxPayload::life,
            SolFxPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
