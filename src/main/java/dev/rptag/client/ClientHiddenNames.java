package dev.rptag.client;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import dev.rptag.RPTagMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/** (5.78.49) os apelidos de hiddenname que o cliente conhece (para o TAB-complete dos comandos). */
@EventBusSubscriber(modid = RPTagMod.MODID, value = Dist.CLIENT)
public final class ClientHiddenNames {
    private static final Map<UUID, String> APELIDOS = new ConcurrentHashMap<>();

    private ClientHiddenNames() {}

    public static void receber(dev.rptag.HiddenNameSyncPayload p) {
        if (p.apelido() == null || p.apelido().isEmpty()) APELIDOS.remove(p.id());
        else APELIDOS.put(p.id(), p.apelido());
    }

    public static java.util.Collection<String> apelidos() {
        return APELIDOS.values();
    }

    @SubscribeEvent
    public static void saiu(ClientPlayerNetworkEvent.LoggingOut e) {
        APELIDOS.clear();
    }
}
