package dev.rptag.escudo;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** (5.78.25) Pacotes do Escudo Carmesim . */
public final class EscudoNetwork {
    public static void register(PayloadRegistrar r) {
        r.playToServer(CupulaSocoPayload.TYPE, CupulaSocoPayload.STREAM_CODEC, (p, ctx) ->
                ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp) EscudoLogic.golpeDeJogador(sp, p.id());
                }));
        r.playToClient(EscudoHudPayload.TYPE, EscudoHudPayload.STREAM_CODEC, (p, ctx) ->
                ctx.enqueueWork(() -> EscudoEstado.receber(p)));
        r.playToClient(CupulaPayload.TYPE, CupulaPayload.STREAM_CODEC, (p, ctx) ->
                ctx.enqueueWork(() -> {
                    if (FMLEnvironment.dist == Dist.CLIENT) dev.rptag.escudo.client.CupulaClient.receber(p);
                }));
    }

    private EscudoNetwork() {}
}
