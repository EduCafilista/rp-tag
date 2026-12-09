package dev.rptag.relic.client;

import dev.rptag.relic.Relic;
import dev.rptag.relic.Rune;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

/**
 * (5.78.33) Aviso NA TELA quando uma runa e consumida (so o dono ve):
 * cartao no alto da tela, na cor da runa, ~6 s com entrada e saida suaves.
 */
@EventBusSubscriber(modid = Relic.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class RuneConsumidaHud {
    private static final int DURACAO = 120; // ticks
    private static int runa = -1;
    private static long inicio;

    public static void mostrar(int idx) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        runa = Mth.clamp(idx, 0, Rune.ALL.length - 1);
        inicio = mc.level.getGameTime();
    }

    @SubscribeEvent
    public static void camadas(RegisterGuiLayersEvent e) {
        e.registerAboveAll(Relic.rl("rune_consumed"), RuneConsumidaHud::render);
    }

    private static void render(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (runa < 0 || mc.level == null || mc.options.hideGui) return;
        float t = (mc.level.getGameTime() - inicio) + dt.getGameTimeDeltaPartialTick(false);
        if (t > DURACAO || t < 0) { runa = -1; return; }
        float a = Math.min(1f, Math.min(t / 10f, (DURACAO - t) / 20f));
        if (a <= 0.02f) return;
        Rune r = Rune.ALL[runa];
        int cor = ((int) (r.col[0] * 255) << 16) | ((int) (r.col[1] * 255) << 8) | (int) (r.col[2] * 255);
        Font f = mc.font;
        Component l1 = Component.translatable("hud.rune.consumed.title");
        Component l2 = Component.translatable("hud.rune.consumed.sub", Component.translatable(r.key()));
        Component l3 = Component.translatable("hud.rune.consumed.hint");
        int w = Math.max(f.width(l1) * 2, Math.max(f.width(l2), f.width(l3))) + 36;
        int cx = g.guiWidth() / 2, y = 34 + (int) ((1f - Math.min(1f, t / 10f)) * -12);
        int x0 = cx - w / 2, x1 = cx + w / 2, y1 = y + 52;
        int A = (int) (a * 255);
        // fundo escuro + borda na cor da runa (com leve pulso)
        float pulso = 0.6f + 0.4f * Mth.sin(t * 0.25f);
        g.fill(x0, y, x1, y1, (int) (a * 0xC8) << 24 | 0x120E18);
        int borda = (int) (A * pulso) << 24 | cor;
        g.fill(x0, y, x1, y + 1, borda); g.fill(x0, y1 - 1, x1, y1, borda);
        g.fill(x0, y, x0 + 1, y1, borda); g.fill(x1 - 1, y, x1, y1, borda);
        g.fill(x0 + 3, y + 3, x1 - 3, y + 4, (A / 3) << 24 | cor);
        int ca = Math.max(4, A) << 24;
        g.pose().pushPose();
        g.pose().translate(cx, y + 7, 0);
        g.pose().scale(2f, 2f, 1f);
        g.drawString(f, l1, -f.width(l1) / 2, 0, ca | cor, true);
        g.pose().popPose();
        g.drawCenteredString(f, l2, cx, y + 28, ca | 0xF2ECFF);
        g.drawCenteredString(f, l3, cx, y + 40, ca | 0x9C93B0);
    }

    private RuneConsumidaHud() {}
}
