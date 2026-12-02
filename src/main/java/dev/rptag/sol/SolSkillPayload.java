package dev.rptag.sol;

import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Cliente -> servidor: apertei a tecla da habilidade do modo (Z). O servidor escolhe a habilidade pelo modo/forma. */
public record SolSkillPayload() implements CustomPacketPayload {
    public static final Type<SolSkillPayload> TYPE = new Type<>(Sol.rl("sol_skill"));
    public static final StreamCodec<io.netty.buffer.ByteBuf, SolSkillPayload> CODEC = StreamCodec.unit(new SolSkillPayload());
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
