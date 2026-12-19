package dev.rptag;

import java.util.UUID;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** (5.78.37) S2C: a casa de um jogador ("" = sem casa), para pintar o nome no cliente. */
public record CasaSyncPayload(UUID playerId, String casa) implements CustomPacketPayload {
    public static final Type<CasaSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RPTagMod.MODID, "sync_casa"));

    public static final StreamCodec<io.netty.buffer.ByteBuf, CasaSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                net.minecraft.core.UUIDUtil.STREAM_CODEC.encode(buf, p.playerId());
                ByteBufCodecs.STRING_UTF8.encode(buf, p.casa() == null ? "" : p.casa());
            },
            buf -> new CasaSyncPayload(net.minecraft.core.UUIDUtil.STREAM_CODEC.decode(buf),
                    ByteBufCodecs.STRING_UTF8.decode(buf)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
