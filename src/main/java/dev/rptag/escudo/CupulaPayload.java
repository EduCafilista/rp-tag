package dev.rptag.escudo;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * (5.78.25) Servidor -> jogadores perto: estado de uma cúpula.
 * op SYNC = cria/atualiza (idempotente, reenviado a cada 2 s para quem chega perto);
 * op GOLPE = levou dano (dx,dy,dz = direção do golpe a partir do centro); op FIM = acabou (quebrou = hp <= 0).
 */
public record CupulaPayload(int op, int id, double x, double y, double z, float raio, float hp, float max,
                            float dx, float dy, float dz) implements CustomPacketPayload {
    public static final int SYNC = 0, GOLPE = 1, FIM = 2;
    public static final Type<CupulaPayload> TYPE = new Type<>(Escudo.rl("cupula"));
    public static final StreamCodec<ByteBuf, CupulaPayload> STREAM_CODEC = StreamCodec.of(
            (b, p) -> {
                ByteBufCodecs.VAR_INT.encode(b, p.op); ByteBufCodecs.VAR_INT.encode(b, p.id);
                b.writeDouble(p.x); b.writeDouble(p.y); b.writeDouble(p.z);
                b.writeFloat(p.raio); b.writeFloat(p.hp); b.writeFloat(p.max);
                b.writeFloat(p.dx); b.writeFloat(p.dy); b.writeFloat(p.dz);
            },
            b -> new CupulaPayload(ByteBufCodecs.VAR_INT.decode(b), ByteBufCodecs.VAR_INT.decode(b),
                    b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readFloat(), b.readFloat(),
                    b.readFloat(), b.readFloat(), b.readFloat()));
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
