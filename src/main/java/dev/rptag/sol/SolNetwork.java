package dev.rptag.sol;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class SolNetwork {
    /** Chamado de dentro de AuraNetwork.register com o MESMO registrar. */
    public static void register(PayloadRegistrar r) {
        r.playToServer(SolSkillPayload.TYPE, SolSkillPayload.CODEC, (p, ctx) ->
                ctx.enqueueWork(() -> { if (ctx.player() instanceof ServerPlayer sp) SolLogic.skill(sp); }));
        r.playToClient(SolFxPayload.TYPE, SolFxPayload.CODEC, (p, ctx) ->
                ctx.enqueueWork(() -> dev.rptag.sol.client.SolFxClient.handle(p)));
        r.playToClient(AnnouncePayload.TYPE, AnnouncePayload.CODEC, (p, ctx) ->
                ctx.enqueueWork(() -> dev.rptag.sol.client.AnnounceClient.start(p.style(), p.text(), p.duration())));
    }

    private SolNetwork() {}
}
