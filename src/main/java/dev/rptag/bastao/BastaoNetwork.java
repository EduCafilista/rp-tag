package dev.rptag.bastao;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** (5.78.26) Pacotes do Bastão Tecnológico. */
public final class BastaoNetwork {
    public static void register(PayloadRegistrar r) {
        r.playToClient(ChoqueFxPayload.TYPE, ChoqueFxPayload.STREAM_CODEC, (p, ctx) ->
                ctx.enqueueWork(() -> {
                    if (FMLEnvironment.dist == Dist.CLIENT) dev.rptag.bastao.client.ChoqueClient.receber(p);
                }));
    }

    private BastaoNetwork() {}
}
