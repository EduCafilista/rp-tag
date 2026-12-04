package dev.rptag.escudo.client;

import dev.rptag.escudo.Escudo;
import dev.rptag.escudo.EscudoEstado;
import dev.rptag.escudo.EscudoLogic;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/**
 * (5.78.25) HUD do Escudo Carmesim, no canto de baixo à esquerda: os golpes que o escudo ainda aguenta
 * (9 marcas) e a vida / recarga da Cúpula. Só aparece com o escudo NA MÃO (principal ou secundária).
 */
public final class EscudoHud {
    private static final int VERMELHO = 0xFFD8263A, APAGADO = 0xFF3A1418, TEXTO = 0xFFF2D6D9, CINZA = 0xFF9A8A8C;

    public static void desenhar(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.options.hideGui) return;
        boolean naMao = EscudoLogic.ehEscudo(p.getMainHandItem()) || EscudoLogic.ehEscudo(p.getOffhandItem());
        if (!naMao) return; // (5.78.27) tirou o escudo da mão = o HUD some
        Font font = mc.font;
        int x = 6, y = g.guiHeight() - 34, w = 112, h = 28;
        g.fill(x - 3, y - 3, x + w, y + h - 2, 0x8C000000);
        g.fill(x - 3, y - 3, x - 1, y + h - 2, VERMELHO);

        // linha 1: escudo (9 marcas) ou "quebrado Xs"
        float pt = dt.getGameTimeDeltaPartialTick(false);
        float cd = p.getCooldowns().getCooldownPercent(Escudo.ITEM.get(), pt);
        if (cd > 0f) {
            int s = (int) Math.ceil(cd * EscudoLogic.QUEBRA_RECARGA / 20f);
            g.drawString(font, Component.translatable("hud.rptag.escudo.quebrado", s), x + 2, y + 1, CINZA, true);
        } else {
            g.drawString(font, Component.translatable("hud.rptag.escudo"), x + 2, y + 1, TEXTO, true);
            int max = Math.max(1, EscudoEstado.golpesMax), resta = Math.max(0, max - EscudoEstado.golpes);
            int px = x + 46;
            for (int i = 0; i < max; i++) {
                int c = i < resta ? VERMELHO : APAGADO;
                g.fill(px + i * 7, y + 2, px + i * 7 + 5, y + 7, c);
            }
        }

        // linha 2: cúpula
        int y2 = y + 13;
        if (EscudoEstado.cupulaAtiva()) {
            g.drawString(font, Component.translatable("hud.rptag.cupula"), x + 2, y2, TEXTO, true);
            int bx = x + 46, bw = 40;
            float k = Math.min(1f, EscudoEstado.cupulaHp / (float) Math.max(1, EscudoEstado.cupulaMax));
            g.fill(bx, y2 + 1, bx + bw, y2 + 7, APAGADO);
            g.fill(bx, y2 + 1, bx + Math.round(bw * k), y2 + 7, k < 0.35f && (System.currentTimeMillis() / 250) % 2 == 0 ? 0xFFFF6A6A : VERMELHO);
            g.drawString(font, String.valueOf(EscudoEstado.cupulaHp), bx + bw + 3, y2, TEXTO, true);
        } else {
            int cdT = EscudoEstado.cupulaCdAgora();
            if (cdT > 0) {
                int s = (cdT + 19) / 20;
                g.drawString(font, Component.translatable("hud.rptag.cupula.recarga", s / 60, String.format("%02d", s % 60)), x + 2, y2, CINZA, true);
            } else {
                g.drawString(font, Component.translatable("hud.rptag.cupula.pronta"), x + 2, y2, VERMELHO, true);
            }
        }
    }

    private EscudoHud() {}
}
