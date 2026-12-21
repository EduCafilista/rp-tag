package dev.rptag;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** (5.78.41) servidor -> cliente: o Mural dos alunos (todos os pergaminhos SELADOS). */
public record MuralPayload(List<Aluno> alunos) implements CustomPacketPayload {
    public static final int MAX = 300;

    /** um cartão do Mural. {@code online}: o jogador está no servidor agora. */
    public record Aluno(UUID id, String nome, String idade, String ano, String casa, String frase,
            String skinUrl, boolean online) {
    }

    public static final Type<MuralPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(RPTagMod.MODID, "mural"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MuralPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                int n = Math.min(MAX, p.alunos.size());
                buf.writeVarInt(n);
                for (int i = 0; i < n; i++) {
                    Aluno a = p.alunos.get(i);
                    buf.writeUUID(a.id());
                    buf.writeUtf(a.nome(), 32).writeUtf(a.idade(), 3).writeUtf(a.ano(), 1).writeUtf(a.casa(), 16);
                    buf.writeUtf(a.frase(), 120).writeUtf(a.skinUrl(), SkinFicha.URL_MAX).writeBoolean(a.online());
                }
            },
            buf -> {
                int n = Math.min(MAX, buf.readVarInt());
                List<Aluno> lista = new ArrayList<>(n);
                for (int i = 0; i < n; i++) {
                    lista.add(new Aluno(buf.readUUID(), buf.readUtf(32), buf.readUtf(3), buf.readUtf(1), buf.readUtf(16),
                            buf.readUtf(120), buf.readUtf(SkinFicha.URL_MAX), buf.readBoolean()));
                }
                return new MuralPayload(lista);
            });
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
