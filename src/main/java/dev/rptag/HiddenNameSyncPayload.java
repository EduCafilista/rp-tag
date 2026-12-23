package dev.rptag;

import java.util.UUID;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** (5.78.49) servidor -> cliente: o apelido de comando do hiddenname de alguém ("" = sem). */
public record HiddenNameSyncPayload(UUID id, String apelido) implements CustomPacketPayload {
    public static final Type<HiddenNameSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(RPTagMod.MODID, "hiddenname"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HiddenNameSyncPayload> STREAM_CODEC = StreamCodec.of(
            (b, p) -> b.writeUUID(p.id).writeUtf(p.apelido == null ? "" : p.apelido, 16),
            b -> new HiddenNameSyncPayload(b.readUUID(), b.readUtf(16)));

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
