package dev.rptag.bastao;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * (5.78.26) Servidor -> jogadores perto: efeito de choque.
 * CORPO = raios no corpo da entidade {@code entidade} por {@code ticks} (atordoado = faíscas mais espaçadas);
 * PANCADA = anel no chão em (x,y,z) com {@code raio}, raios até cada id em {@code alvos}.
 */
public record ChoqueFxPayload(int tipo, int entidade, double x, double y, double z, float raio, int ticks, int[] alvos)
        implements CustomPacketPayload {
    public static final int CORPO = 0, ATORDOADO = 1, PANCADA = 2;
    public static final Type<ChoqueFxPayload> TYPE = new Type<>(Bastao.rl("choque_fx"));
    public static final StreamCodec<ByteBuf, ChoqueFxPayload> STREAM_CODEC = StreamCodec.of(
            (b, p) -> {
                ByteBufCodecs.VAR_INT.encode(b, p.tipo); ByteBufCodecs.VAR_INT.encode(b, p.entidade);
                b.writeDouble(p.x); b.writeDouble(p.y); b.writeDouble(p.z);
                b.writeFloat(p.raio); ByteBufCodecs.VAR_INT.encode(b, p.ticks);
                ByteBufCodecs.VAR_INT.encode(b, p.alvos.length);
                for (int a : p.alvos) ByteBufCodecs.VAR_INT.encode(b, a);
            },
            b -> {
                int tipo = ByteBufCodecs.VAR_INT.decode(b), ent = ByteBufCodecs.VAR_INT.decode(b);
                double x = b.readDouble(), y = b.readDouble(), z = b.readDouble();
                float raio = b.readFloat();
                int ticks = ByteBufCodecs.VAR_INT.decode(b);
                int n = Math.min(64, ByteBufCodecs.VAR_INT.decode(b));
                int[] al = new int[n];
                for (int i = 0; i < n; i++) al[i] = ByteBufCodecs.VAR_INT.decode(b);
                return new ChoqueFxPayload(tipo, ent, x, y, z, raio, ticks, al);
            });
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
