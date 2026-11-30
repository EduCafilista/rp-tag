package dev.rptag.relic;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class RelicNetwork {
    public static void register(PayloadRegistrar r) {
        r.playToServer(RuneActionPayload.TYPE, RuneActionPayload.STREAM_CODEC, (p, ctx) ->
                ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer sp) RuneLogic.handleAction(sp, p.rune());
                }));
        r.playToServer(RuneResearchPayload.TYPE, RuneResearchPayload.STREAM_CODEC, (p, ctx) ->
                ctx.enqueueWork(() -> {
                    if (ctx.player() instanceof ServerPlayer sp) RuneLogic.finishResearch(sp, p.rune(), p.order());
                }));
        r.playToClient(RuneFxPayload.TYPE, RuneFxPayload.STREAM_CODEC, (p, ctx) ->
                ctx.enqueueWork(() -> {
                    if (FMLEnvironment.dist == Dist.CLIENT) dev.rptag.relic.client.RuneFxClient.handle(p);
                }));
        r.playToClient(RuneRevealPayload.TYPE, RuneRevealPayload.STREAM_CODEC, (p, ctx) ->
                ctx.enqueueWork(() -> {
                    if (FMLEnvironment.dist == Dist.CLIENT) dev.rptag.relic.client.RuneFxClient.reveal(p);
                }));
    }

    private RelicNetwork() {}
}
