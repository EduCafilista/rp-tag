package dev.rptag.relic.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.rptag.relic.RelicAttachments;
import dev.rptag.relic.RelicSlots;
import dev.rptag.relic.Rune;
import dev.rptag.relic.RuneActionPayload;
import dev.rptag.relic.RuneLogic;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Roda das Sete Runas do Sol:
 * - Clique Esquerdo (ou teclas 1–7): ativa a runa (ou equipa se estiver na bolsa e já pesquisada!).
 * - Clique Direito num setor: equipa/desequipa a runa do Porta-Runas Solar interno!
 */
public final class RuneWheelScreen extends Screen {
    private static final float R0 = 52f, R1 = 132f;
    private int hover = -1;

    public RuneWheelScreen() { super(Component.translatable("screen.rune.wheel")); }

    @Override public boolean isPauseScreen() { return false; }

    private enum St { READY, PASSIVE, COOLDOWN, LOCKED, IN_BAG, MISSING }

    private boolean hasInInventory(LocalPlayer p, Rune r) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (Rune.of(p.getInventory().getItem(i)) == r) return true;
        }
        return false;
    }

    private St state(LocalPlayer p, Rune r) {
        if (!RelicSlots.isEquipped(p, r)) {
            if (hasInInventory(p, r)) return RuneLogic.researched(p, r) ? St.IN_BAG : St.LOCKED;
            return St.MISSING;
        }
        if (!RuneLogic.researched(p, r)) return St.LOCKED;
        if (!r.active) return St.PASSIVE;
        return cdLeft(p, r) > 0 ? St.COOLDOWN : St.READY;
    }

    private long cdLeft(LocalPlayer p, Rune r) {
        List<Integer> cd = p.getData(RelicAttachments.COOLDOWNS.get());
        if (cd == null || cd.size() <= r.ordinal() || Minecraft.getInstance().level == null) return 0;
        return Math.max(0L, (cd.get(r.ordinal()) & 0xFFFFFFFFL) - (Minecraft.getInstance().level.getGameTime() & 0xFFFFFFFFL));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        g.fill(0, 0, width, height, 0xA60E0702);
        int cx = width / 2, cy = height / 2 - 8;
        double dx = mx - cx, dy = my - cy, dist = Math.sqrt(dx * dx + dy * dy);
        double seg = 360.0 / 7.0, ang = ((Math.toDegrees(Math.atan2(dy, dx)) + 90) % 360 + 360) % 360;
        hover = (dist >= R0 && dist <= R1 + 10) ? (int) (((ang + seg / 2) % 360) / seg) % 7 : -1;

        boolean crown = RelicSlots.hasSolarCrown(p);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        for (int i = 0; i < 7; i++) {
            Rune r = Rune.ALL[i];
            St s = state(p, r);
            boolean on = s == St.READY || s == St.PASSIVE;
            boolean h = i == hover;
            float k = on ? (h ? 1f : 0.75f) : (s == St.COOLDOWN || s == St.IN_BAG ? 0.42f : 0.18f);
            int a = on ? (h ? 0xEB : 0xAC) : (h ? 0x88 : 0x60);
            int rr = (int) (255 * r.col[0] * k), gg = (int) (255 * r.col[1] * k), bb = (int) (255 * r.col[2] * k);
            sector(g, cx, cy, R0, h ? R1 + 8 : R1, (float) (i * seg - seg / 2), (float) (i * seg + seg / 2), (a << 24) | (rr << 16) | (gg << 8) | bb);
            sector(g, cx, cy, R0 - 3, R0, (float) (i * seg - seg / 2), (float) (i * seg + seg / 2), crown ? 0xFFFFD84A : 0xFF000000);
        }
        RenderSystem.disableBlend();

        for (int i = 0; i < 7; i++) {
            Rune r = Rune.ALL[i];
            St s = state(p, r);
            double a = Math.toRadians(i * seg - 90);
            int tx = (int) (cx + Math.cos(a) * 93), ty = (int) (cy + Math.sin(a) * 93);
            boolean on = s == St.READY || s == St.PASSIVE;
            g.renderItem(new ItemStack(r.item()), tx - 8, ty - 24);
            g.drawCenteredString(font, Component.literal(r.roman + " · ").append(Component.translatable(r.key() + ".short")),
                    tx, ty - 4, on ? 0xFFFFFF : (s == St.IN_BAG ? 0xFFE588 : 0x888888));
            String sub = switch (s) {
                case COOLDOWN -> String.format("%.1fs", cdLeft(p, r) / 20.0);
                case LOCKED -> "§c✶ Pesquisar";
                case IN_BAG -> "§e[Equipar]";
                case MISSING -> "—";
                case PASSIVE -> "§a∞ Passiva";
                case READY -> "§6★ Pronta";
            };
            g.drawCenteredString(font, Component.literal(sub), tx, ty + 7, s == St.COOLDOWN ? 0xFFCC55 : 0xCCCCCC);
        }

        g.drawCenteredString(font, Component.literal(crown ? "☀ 7/7" : "☀ " + RelicSlots.equippedCount(p) + "/7"),
                cx, cy - 4, crown ? 0xFFFFAA : 0xFFD84A);
        // (5.78.34) Oitavo Selo no Curios: clique no centro libera a Plenitude Solar
        if (temSelo(p)) {
            boolean hc = dist < R0 - 6;
            g.drawCenteredString(font, Component.literal(hc ? "§l✦ VIII ✦" : "✦ VIII"), cx, cy + 8, hc ? 0xFFFFFFFF : 0xFFFFC94A);
            if (hc) g.drawCenteredString(font, Component.translatable("screen.rune.seal_center"), cx, cy + 148, 0xFFE566);
        }

        if (crown) {
            g.drawCenteredString(font, Component.translatable("screen.rune.crown"), cx, 10, 0xFFD84A);
        }

        if (hover >= 0) {
            Rune r = Rune.ALL[hover];
            St s = state(p, r);
            g.drawCenteredString(font, Component.translatable(r.key() + ".title"), cx, cy + 146, 0xFFE566);
            g.drawCenteredString(font, Component.translatable(r.key() + ".effect"), cx, cy + 158, 0xFFFFFF);
            if (s == St.LOCKED) {
                g.drawCenteredString(font, Component.translatable("msg.rune.notresearched", Component.translatable(r.key())), cx, cy + 171, 0xFF7777);
            } else if (s == St.IN_BAG) {
                g.drawCenteredString(font, Component.translatable(RelicSlots.hasCurios() ? "screen.rune.put_curios" : "screen.rune.click_equip"), cx, cy + 171, 0xFFDD66);
            } else if (s == St.MISSING) {
                g.drawCenteredString(font, Component.translatable("msg.rune.notequipped", Component.translatable(r.key())), cx, cy + 171, 0xAAAAAA);
            } else if (RelicSlots.isEquippedNative(p, r)) {
                g.drawCenteredString(font, Component.translatable("screen.rune.right_unequip"), cx, cy + 171, 0x999999);
            }
        } else {
            g.drawCenteredString(font, Component.translatable("screen.rune.hint"), cx, cy + 148, 0xAAAAAA);
        }
    }

    private static void sector(GuiGraphics g, int cx, int cy, float r0, float r1, float a0deg, float a1deg, int argb) {
        float a0 = (float) Math.toRadians(a0deg - 90 + 1.2), a1 = (float) Math.toRadians(a1deg - 90 - 1.2);
        Matrix4f m = g.pose().last().pose();
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        int a = argb >>> 24 & 255, r = argb >> 16 & 255, gr = argb >> 8 & 255, b = argb & 255;
        for (int i = 0; i <= 14; i++) {
            float an = a0 + (a1 - a0) * i / 14f, c = (float) Math.cos(an), s = (float) Math.sin(an);
            bb.addVertex(m, cx + c * r1, cy + s * r1, 0).setColor(r, gr, b, a);
            bb.addVertex(m, cx + c * r0, cy + s * r0, 0).setColor(r, gr, b, a);
        }
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    private void castOrEquip(int i) {
        LocalPlayer p = Minecraft.getInstance().player;
        Rune r = Rune.of(i);
        if (p == null || r == null) return;
        St s = state(p, r);
        if (s == St.IN_BAG) {
            PacketDistributor.sendToServer(new RuneActionPayload(200 + i));
            return;
        }
        if (s == St.LOCKED && hasInInventory(p, r)) {
            if (Rune.of(p.getMainHandItem()) == r || Rune.of(p.getOffhandItem()) == r) {
                Minecraft.getInstance().setScreen(new ConstellationScreen(r));
                return;
            }
        }
        PacketDistributor.sendToServer(new RuneActionPayload(i));
        onClose();
    }

    private static boolean temSelo(LocalPlayer p) {
        return RelicSlots.sealEquipped(p) || p.getInventory().contains(new net.minecraft.world.item.ItemStack(dev.rptag.relic.RelicItems.SEAL.get()));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        LocalPlayer pp = Minecraft.getInstance().player;
        if (hover < 0 && button == 0 && pp != null && temSelo(pp)) {
            double ddx = mx - width / 2.0, ddy = my - (height / 2.0 - 8);
            if (Math.sqrt(ddx * ddx + ddy * ddy) < R0 - 6) {
                PacketDistributor.sendToServer(new RuneActionPayload(300));
                onClose();
                return true;
            }
        }
        if (hover >= 0) {
            LocalPlayer p = Minecraft.getInstance().player;
            Rune r = Rune.of(hover);
            if (button == 0) {
                castOrEquip(hover);
                return true;
            }
            if (button == 1 && p != null && r != null) {
                if (RelicSlots.isEquippedNative(p, r)) {
                    PacketDistributor.sendToServer(new RuneActionPayload(100 + hover));
                } else if (hasInInventory(p, r)) {
                    PacketDistributor.sendToServer(new RuneActionPayload(200 + hover));
                }
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key >= 49 && key <= 55) { castOrEquip(key - 49); return true; }
        if (RelicClient.WHEEL.matches(key, scan)) { onClose(); return true; }
        return super.keyPressed(key, scan, mods);
    }
}
