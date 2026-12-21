package dev.rptag.client;

import dev.rptag.MuralPayload;
import dev.rptag.PergaminhoSyncPayload;
import dev.rptag.RPTagMod;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** (5.78.41) recebe o pergaminho e o mural do servidor e abre as telas. */
@EventBusSubscriber(modid = RPTagMod.MODID, value = Dist.CLIENT)
public final class PergaminhoClientEvents {
    private static PergaminhoClientState own;
    private PergaminhoClientEvents() {}

    public static void receive(PergaminhoSyncPayload packet) {
        try {
            receiveUnsafe(packet);
        } catch (RuntimeException erro) {
            RPTagMod.LOGGER.warn("RP Tag: pacote do pergaminho ignorado (erro no cliente)", erro);
        }
    }

    private static void receiveUnsafe(PergaminhoSyncPayload packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        boolean self = packet.target().equals(mc.player.getUUID());
        PergaminhoClientState state;
        if (self && !(packet.readOnly() && packet.open() && packet.registro().podeEditar())) {
            if (own == null) own = new PergaminhoClientState(packet, PacketDistributor::sendToServer, Util::getMillis);
            else own.accept(packet);
            state = own;
        } else {
            state = new PergaminhoClientState(packet, p -> {}, Util::getMillis);
        }
        if (self && !packet.readOnly() && packet.registro().podeEditar()) {
            try { SkinPessoal.enviar(); } catch (RuntimeException erro) {
                RPTagMod.LOGGER.warn("RP Tag: skin do pergaminho não enviada (o jogo segue)", erro);
            }
        }
        if (packet.open()) {
            if (mc.screen instanceof PergaminhoScreen screen && screen.state() == state) screen.refresh();
            else mc.setScreen(new PergaminhoScreen(state));
        } else if (mc.screen instanceof PergaminhoScreen screen && screen.state() == state) {
            screen.onServerUpdate();
        }
    }

    public static void receiveMural(MuralPayload packet) {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;
            if (mc.screen instanceof MuralScreen mural) mural.receber(packet.alunos());
            else mc.setScreen(new MuralScreen(packet.alunos()));
        } catch (RuntimeException erro) {
            RPTagMod.LOGGER.warn("RP Tag: mural ignorado (erro no cliente)", erro);
        }
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        try {
            if (own != null && Minecraft.getInstance().getConnection() != null) own.tick();
        } catch (RuntimeException erro) {
            own = null;
            RPTagMod.LOGGER.warn("RP Tag: fila do pergaminho reiniciada (erro no cliente)", erro);
        }
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { own = null; }
}
