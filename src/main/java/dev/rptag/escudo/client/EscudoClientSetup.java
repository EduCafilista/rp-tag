package dev.rptag.escudo.client;

import dev.rptag.RPTagMod;
import dev.rptag.escudo.Escudo;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/** (5.78.25) Registros de cliente do Escudo Carmesim: render 3D, pose de defesa e HUD. */
@EventBusSubscriber(modid = RPTagMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class EscudoClientSetup {
    private static EscudoItemRenderer renderer;

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent e) {
        // o modelo troca para "escudo levantado" enquanto defende (igual ao vanilla)
        e.enqueueWork(() -> ItemProperties.register(Escudo.ITEM.get(), ResourceLocation.withDefaultNamespace("blocking"),
                (st, lv, ent, seed) -> ent != null && ent.isUsingItem() && ent.getUseItem() == st ? 1.0F : 0.0F));
    }

    @SubscribeEvent
    public static void extensoes(RegisterClientExtensionsEvent e) {
        e.registerItem(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new EscudoItemRenderer();
                return renderer;
            }
        }, Escudo.ITEM.get());
    }

    @SubscribeEvent
    public static void hud(RegisterGuiLayersEvent e) {
        e.registerAboveAll(Escudo.rl("escudo_hud"), EscudoHud::desenhar);
    }

    private EscudoClientSetup() {}
}
