package dev.rptag.sol.client;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

/**
 * (5.78.37) Só sobrou do pacote "sol" o aviso de tela cheia do /rp admin avisar
 * (estilos sol, sculk e libertacao). Aqui ele é ligado: camada de HUD + tick.
 */
public final class AnnounceSetup {

    @EventBusSubscriber(modid = "rptag", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class ModEvents {
        @SubscribeEvent
        public static void layers(RegisterGuiLayersEvent e) {
            e.registerAboveAll(ResourceLocation.fromNamespaceAndPath("rptag", "announce"),
                    (g, dt) -> AnnounceClient.render(g, dt.getGameTimeDeltaPartialTick(false)));
        }
    }

    @EventBusSubscriber(modid = "rptag", value = Dist.CLIENT)
    public static final class GameEvents {
        @SubscribeEvent
        public static void tick(ClientTickEvent.Post e) {
            if (Minecraft.getInstance().player == null) return;
            AnnounceClient.tick();
        }
    }

    private AnnounceSetup() {}
}
