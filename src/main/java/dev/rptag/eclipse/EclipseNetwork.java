package dev.rptag.eclipse;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** (5.78.35) Pacote do Eclipse Mágico. */
public final class EclipseNetwork {
    public static void register(PayloadRegistrar r) {
        r.playToClient(EclipsePayload.TYPE, EclipsePayload.STREAM_CODEC, (p, ctx) ->
                ctx.enqueueWork(() -> {
                    if (FMLEnvironment.dist == Dist.CLIENT) dev.rptag.eclipse.client.EclipseClient.receber(p);
                }));
    }

    private EclipseNetwork() {}
}
