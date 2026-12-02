package dev.rptag.sol.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.rptag.sol.Sol;
import dev.rptag.sol.SolSkillPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Tecla Z: habilidade do modo atual (Macaco = Raio Solar, Iluminação = Destruição Celeste, Sculk = Grito do Warden). */
public final class SolClient {
    public static final KeyMapping SKILL = new KeyMapping("key.sol.skill", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, "key.categories.rptag");

    @EventBusSubscriber(modid = Sol.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class ModEvents {
        @SubscribeEvent public static void keys(RegisterKeyMappingsEvent e) { e.register(SKILL); }
        @SubscribeEvent public static void layers(RegisterGuiLayersEvent e) { e.registerAboveAll(Sol.rl("announce"), (g, dt) -> AnnounceClient.render(g, dt.getGameTimeDeltaPartialTick(false))); }
    }

    @EventBusSubscriber(modid = Sol.MODID, value = Dist.CLIENT)
    public static final class GameEvents {
        @SubscribeEvent
        public static void tick(ClientTickEvent.Post e) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.screen != null) { while (SKILL.consumeClick()) {} return; }
            while (SKILL.consumeClick()) PacketDistributor.sendToServer(new SolSkillPayload());
            AnnounceClient.tick();
        }
    }

    private SolClient() {}
}
