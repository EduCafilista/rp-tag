package dev.rptag.sol;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Servidor -> todos: aviso em tela cheia. style: 0 = Sol devorado pelo Oozaru, 1 = Infecção de Sculk, 2 = Libertação Completa. */
public record AnnouncePayload(int style, String text, int duration) implements CustomPacketPayload {
    public static final int SOL = 0, SCULK = 1, LIBERTACAO = 2;

    public static final Type<AnnouncePayload> TYPE = new Type<>(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("rptag", "announce"));
    public static final StreamCodec<io.netty.buffer.ByteBuf, AnnouncePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, AnnouncePayload::style,
            ByteBufCodecs.STRING_UTF8, AnnouncePayload::text,
            ByteBufCodecs.VAR_INT, AnnouncePayload::duration,
            AnnouncePayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
