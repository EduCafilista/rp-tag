package dev.rptag.relic.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.rptag.relic.Relic;
import dev.rptag.relic.RelicAttachments;
import dev.rptag.relic.RelicSlots;
import dev.rptag.relic.Rune;
import dev.rptag.relic.RuneLogic;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * Cliente das Sete Runas do Sol:
 * - Tecla <b>O</b> (padrão, configurável): abre a Roda das Runas!
 * - Tecla <b>P</b> (padrão, configurável) OU Clique Direito com a runa na mão: abre a Constelação!
 * - Também é possível abrir a Roda das Runas com Shift + Clique Direito segurando qualquer runa!
 */
public final class RelicClient {
    private static final String CAT = "key.categories.rptag";
    public static final KeyMapping WHEEL = new KeyMapping("key.rune.wheel", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, CAT);
    public static final KeyMapping RESEARCH = new KeyMapping("key.rune.research", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, CAT);

    public static void openConstellation(Rune r) {
        Minecraft.getInstance().setScreen(new ConstellationScreen(r));
    }

    public static void openWheel() {
        Minecraft.getInstance().setScreen(new RuneWheelScreen());
    }

    public static boolean isResearchedClient(Rune r) {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && RuneLogic.researched(p, r);
    }

    /** Linha "Pesquisada / Pesquisa pendente / Equipada" na dica do item. */
    public static void appendStatus(Rune r, List<Component> tip) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        tip.add(Component.empty());
        if (RuneLogic.researched(p, r)) {
            boolean eq = RelicSlots.isEquipped(p, r);
            tip.add(Component.translatable("rune.status.researched").withStyle(ChatFormatting.GREEN)
                    .append(Component.literal(eq ? " · ★ Equipada" : RelicSlots.hasCurios() ? " · Ponha no slot de Runas do Curios" : " · Clique Direito para equipar")
                            .withStyle(eq ? ChatFormatting.GOLD : ChatFormatting.GRAY)));
        } else {
            tip.add(Component.translatable("rune.status.pending", RESEARCH.getTranslatedKeyMessage()).withStyle(ChatFormatting.RED));
        }
    }

    @EventBusSubscriber(modid = Relic.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class ModEvents {
        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) { e.register(WHEEL); e.register(RESEARCH); }
    }

    @EventBusSubscriber(modid = Relic.MODID, value = Dist.CLIENT)
    public static final class GameEvents {
        @SubscribeEvent
        public static void tick(ClientTickEvent.Post e) {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (p == null) { drain(); return; }
            if (mc.screen != null) { drain(); return; }
            // (5.78.22) a roda e a pesquisa só existem para quem tem alguma runa — sem runa, a tecla não faz nada
            if (!temRuna(p)) { drain(); return; }
            while (WHEEL.consumeClick()) mc.setScreen(new RuneWheelScreen());
            while (RESEARCH.consumeClick()) {
                Rune r = Rune.of(p.getMainHandItem());
                if (r == null) r = Rune.of(p.getOffhandItem());
                if (r == null) continue; // sem runa na mão: silencioso
                if (RuneLogic.researched(p, r)) {
                    p.displayClientMessage(Component.translatable("msg.rune.already").withStyle(ChatFormatting.YELLOW), true);
                    continue;
                }
                mc.setScreen(new ConstellationScreen(r));
            }
        }

        /** Tem pelo menos uma runa equipada (Porta-Runas/Curios) ou no inventário (inclui o Oitavo Selo). */
        static boolean temRuna(LocalPlayer p) {
            for (Rune r : Rune.ALL) if (RelicSlots.isEquipped(p, r)) return true;
            if (RelicSlots.sealEquipped(p)) return true;
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                net.minecraft.world.item.ItemStack st = p.getInventory().getItem(i);
                if (Rune.of(st) != null || st.is(dev.rptag.relic.RelicItems.SEAL.get())) return true;
            }
            return false;
        }

        private static void drain() {
            while (WHEEL.consumeClick()) {}
            while (RESEARCH.consumeClick()) {}
        }
    }

    private RelicClient() {}
}
