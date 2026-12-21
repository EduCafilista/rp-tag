package dev.rptag;

import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** (5.78.41) servidor -> cliente: o pergaminho de alguém (o próprio para escrever ou o de outro para ler). */
public record PergaminhoSyncPayload(UUID target, int requestId, FichaRegistro registro, boolean readOnly, boolean open,
        boolean retryable, String error, String dono, boolean deOutro)
        implements CustomPacketPayload {
    public static final Type<PergaminhoSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RPTagMod.MODID, "pergaminho_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PergaminhoSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeUUID(p.target).writeVarInt(p.requestId);
                p.registro.write(buf);
                buf.writeBoolean(p.readOnly).writeBoolean(p.open).writeBoolean(p.retryable).writeUtf(p.error, 256);
                buf.writeUtf(p.dono == null ? "" : p.dono, 64).writeBoolean(p.deOutro);
            },
            buf -> new PergaminhoSyncPayload(buf.readUUID(), buf.readVarInt(), FichaRegistro.read(buf),
                    buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readUtf(256),
                    buf.readUtf(64), buf.readBoolean()));
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
