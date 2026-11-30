package dev.rptag.relic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Cliente -> servidor:
 * - {@code rune = 0..6}: ativar runa
 * - {@code rune = 100..106}: desencaixar runa do Porta-Runas Solar interno (devolvendo o item ao inventário!)
 * - {@code rune = 200..206}: encaixar runa que esteja no inventário do jogador direto no Porta-Runas Solar!
 */
public record RuneActionPayload(int rune) implements CustomPacketPayload {
    public static final Type<RuneActionPayload> TYPE = new Type<>(Relic.rl("rune_action"));
    public static final StreamCodec<ByteBuf, RuneActionPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, RuneActionPayload::rune, RuneActionPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
