package dev.rptag.eclipse.client;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import dev.rptag.RPTagMod;
import dev.rptag.eclipse.EclipsePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * (5.78.35) <b>ECLIPSE MÁGICO — o céu</b> (aprovado pelo dono na prévia 3D).
 *
 * <p>Fases (fração do evento; padrão 21 min = 3 noites do jogo):
 * Presságio 0–10% · Contato 10–38% · Totalidade 38–74% · Saída 74–92% · Retorno 92–100%.
 *
 * <ul>
 *   <li>cor do céu, estrelas, nuvens e LUZ DOS BLOCOS: mixin no {@code ClientLevel}
 *       ({@link #corDoCeu}, {@link #estrelas}, {@link #corDasNuvens}, {@link #escurecer});</li>
 *   <li>o SOL FICA PARADO numa posição bonita (o evento dura mais que o dia do Minecraft —
 *       sem isso ele se poria no meio do eclipse): {@link #anguloDoSol};</li>
 *   <li>lua (só por cima do sol), coroa, círculo de runas (heptagrama das 7 runas), anel de pôr
 *       do sol no horizonte inteiro e auroras: {@code AFTER_SKY};</li>
 *   <li>faíscas no ar, título em cada fase (sem barra) e sons.</li>
 * </ul>
 * Regra de ouro do mod: erro aqui desliga o desenho e o jogo segue.
 */
@EventBusSubscriber(modid = RPTagMod.MODID, value = Dist.CLIENT)
public final class EclipseClient {

    private static final ResourceLocation TEX_BRILHO = tex("eclipse_brilho");
    private static final ResourceLocation TEX_CIRCULO = tex("eclipse_circulo");
    private static final ResourceLocation TEX_RAIOS = tex("eclipse_raios");

    /** ângulo do céu onde o sol fica durante o evento (~40° acima do horizonte leste). */
    private static final float ANGULO_FIXO = 0.86F;
    /** metade do lado do sol do vanilla (quad de 30 a 100 blocos). */
    private static final float SOL = 30.0F;

    private static long inicio;
    private static int duracao;
    private static int faseMostrada = -1;
    private static volatile boolean desligado = false;

    private static ResourceLocation tex(String n) {
        return ResourceLocation.fromNamespaceAndPath(RPTagMod.MODID, "textures/environment/" + n + ".png");
    }

    // ------------------------------------------------------------------ estado

    public static void receber(EclipsePayload p) {
        if (p.duracao() <= 0) { duracao = 0; faseMostrada = -1; return; }
        boolean novo = duracao <= 0 || inicio != p.inicio();
        inicio = p.inicio();
        duracao = p.duracao();
        if (novo) faseMostrada = -1;
    }

    @SubscribeEvent
    public static void sair(ClientPlayerNetworkEvent.LoggingOut e) {
        duracao = 0;
        faseMostrada = -1;
    }

    /** progresso 0..1, ou -1 sem eclipse. */
    public static float progresso(float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (duracao <= 0 || mc.level == null) return -1;
        float p = (mc.level.getGameTime() - inicio + pt) / (float) duracao;
        if (p >= 1.0F) { duracao = 0; return -1; }
        return Math.max(0.0F, p);
    }

    private static float ss(float a, float b, float x) {
        float t = Mth.clamp((x - a) / (b - a), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    /** deslocamento da lua em "larguras do sol" (-1.2 fora à esquerda ... +1.2 fora à direita). */
    private static float lua(float p) {
        if (p < 0.10F) return -1.2F;
        if (p < 0.38F) return -1.2F * (1.0F - ss(0.10F, 0.38F, p)) - 0.02F;
        if (p < 0.74F) return -0.02F + (p - 0.38F) / 0.36F * 0.04F;
        if (p < 0.92F) return 0.02F + 1.18F * ss(0.74F, 0.92F, p);
        return 1.2F;
    }

    private static float cobertura(float p) { return Math.max(0.0F, 1.0F - Math.abs(lua(p))); }

    /** 0..1: o quanto o dia virou noite mágica. */
    public static float escuro(float pt) {
        float p = progresso(pt);
        return p < 0 ? 0.0F : ss(0.55F, 1.0F, cobertura(p));
    }

    private static float pressagio(float p) { return ss(0.0F, 0.08F, p) * (1.0F - ss(0.92F, 1.0F, p)); }
    private static float aurora(float p) { return ss(0.30F, 0.45F, p) * (1.0F - ss(0.76F, 0.90F, p)); }

    // ------------------------------------------------------------------ chamados pelos mixins

    /** o sol vai até a posição fixa no presságio e volta no retorno (sem pulo). */
    public static float anguloDoSol(float real, float pt) {
        float p = progresso(pt);
        if (p < 0 || desligado) return real;
        float w = ss(0.0F, 0.08F, p) * (1.0F - ss(0.93F, 1.0F, p));
        float d = ANGULO_FIXO - real;
        d -= Mth.floor(d + 0.5F);              // caminho mais curto no círculo
        float a = real + d * w;
        return a - Mth.floor(a);
    }

    public static Vec3 corDoCeu(Vec3 v, float pt) {
        float p = progresso(pt);
        if (p < 0 || desligado) return v;
        float e = ss(0.55F, 1.0F, cobertura(p)), o = pressagio(p) * 0.25F * (1.0F - e);
        Vec3 c = v.lerp(new Vec3(1.0, 0.86, 0.62), o);
        return c.lerp(new Vec3(14 / 255.0, 8 / 255.0, 36 / 255.0), e);
    }

    public static Vec3 corDasNuvens(Vec3 v, float pt) {
        float e = escuro(pt);
        return e <= 0 ? v : v.lerp(new Vec3(80 / 255.0, 52 / 255.0, 120 / 255.0), e);
    }

    public static float estrelas(float v, float pt) {
        float e = escuro(pt);
        return e <= 0 ? v : Math.max(v, e * 0.95F);
    }

    /** luz do céu nos blocos (1 = dia, 0.2 = noite): cai para quase noite na totalidade. */
    public static float escurecer(float v, float pt) {
        float e = escuro(pt);
        return e <= 0 ? v : Mth.lerp(e, v, 0.24F);
    }

    // ------------------------------------------------------------------ névoa

    @SubscribeEvent
    public static void nevoa(ViewportEvent.ComputeFogColor ev) {
        try {
            float p = progresso((float) ev.getPartialTick());
            if (p < 0 || desligado) return;
            float e = ss(0.55F, 1.0F, cobertura(p)), o = pressagio(p) * 0.35F * (1.0F - e);
            ev.setRed(Mth.lerp(e, Mth.lerp(o, ev.getRed(), 1.0F), 66 / 255F));
            ev.setGreen(Mth.lerp(e, Mth.lerp(o, ev.getGreen(), 0.86F), 30 / 255F));
            ev.setBlue(Mth.lerp(e, Mth.lerp(o, ev.getBlue(), 0.63F), 96 / 255F));
        } catch (Throwable ignorado) {
            // névoa é enfeite
        }
    }

    // ------------------------------------------------------------------ faíscas, títulos, sons

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post ev) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        float p = progresso(0);
        if (p < 0) return;
        try {
            int f = p < 0.10F ? 0 : p < 0.38F ? 1 : p < 0.74F ? 2 : p < 0.92F ? 3 : 4;
            if (f != faseMostrada) {
                boolean entrouAgora = faseMostrada < 0;
                faseMostrada = f;
                String[] t = {"✦ Eclipse ✦", "Contato", "Totalidade", "Saída", "Retorno"};
                String[] s = {"Algo se move no céu…", "A lua começa a cobrir o sol", "O sol foi engolido",
                        "A luz está voltando", "O céu volta ao normal"};
                mc.gui.setTimes(12, 60, 24);
                mc.gui.setTitle(Component.literal(t[f]).withStyle(ChatFormatting.LIGHT_PURPLE));
                mc.gui.setSubtitle(Component.literal(s[f]).withStyle(ChatFormatting.WHITE));
                if (f == 0 || entrouAgora)
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BEACON_ACTIVATE, 0.5F, 0.8F));
                if (f == 2)
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.END_PORTAL_SPAWN, 1.4F, 0.45F));
                if (f == 3)
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.7F, 1.0F));
            }
            float magia = Math.max(ss(0.55F, 1.0F, cobertura(p)), pressagio(p) * 0.35F);
            if (magia < 0.05F) return;
            RandomSource r = mc.level.random;
            int n = (int) (magia * 4.0F) + (r.nextFloat() < (magia * 4.0F) % 1.0F ? 1 : 0);
            Vec3 c = mc.player.position();
            for (int i = 0; i < n; i++) {
                double x = c.x + (r.nextDouble() - 0.5) * 36.0, z = c.z + (r.nextDouble() - 0.5) * 36.0;
                double y = c.y + 0.5 + r.nextDouble() * 12.0;
                float k = r.nextFloat();
                Vector3f cor = k < 0.6F ? new Vector3f(0.75F, 0.5F, 1.0F) : k < 0.8F ? new Vector3f(1.0F, 0.85F, 0.45F)
                        : new Vector3f(0.45F, 1.0F, 0.9F);
                if (r.nextFloat() < 0.12F) mc.level.addParticle(ParticleTypes.END_ROD, x, y, z, 0, 0.015, 0);
                else mc.level.addParticle(new DustParticleOptions(cor, 1.1F), x, y, z, 0, 0.03, 0);
            }
        } catch (Throwable ignorado) {
            // faísca é enfeite
        }
    }

    // ------------------------------------------------------------------ o céu

    @SubscribeEvent
    public static void desenhar(RenderLevelStageEvent ev) {
        if (desligado || ev.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float pt = ev.getPartialTick().getGameTimeDeltaPartialTick(false);
        float p = progresso(pt);
        if (p < 0) return;
        boolean mexiNoDepth = false;
        try {
            float t = (System.currentTimeMillis() % 3_600_000L) * 0.001F;
            float off = lua(p), cov = cobertura(p), e = ss(0.55F, 1.0F, cov), o = pressagio(p), au = aurora(p);
            float k = ss(0.86F, 1.0F, cov);

            PoseStack pose = ev.getPoseStack();
            MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
            RenderType cor = RenderType.debugQuads();
            RenderSystem.disableDepthTest();
            mexiNoDepth = true;

            pose.pushPose();
            Matrix4f m = pose.last().pose();
            VertexConsumer vc = buf.getBuffer(cor);
            if (e > 0.01F) anelDoHorizonte(vc, m, e * 0.9F);
            if (au > 0.01F) auroras(vc, m, au, t);
            buf.endBatch(cor);

            // ---- no plano do sol (igual ao vanilla: o ângulo já vem do anguloDoSol)
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-90.0F));
            pose.mulPose(Axis.XP.rotationDegrees(mc.level.getTimeOfDay(pt) * 360.0F));
            PoseStack.Pose cel = pose.last();
            Matrix4f mc4 = cel.pose();

            // brilho dourado (presságio) e coroa
            float brilho = 0.45F * (1.0F - e * 0.8F) + 0.35F * o;
            textura(buf, TEX_BRILHO, cel, 0, 0, SOL * (3.2F - 1.4F * e), 0, (int) (255 * brilho), 255, 240, 190);
            if (k > 0.01F) {
                textura(buf, TEX_RAIOS, cel, 0, 0, SOL * 3.4F, t * 0.02F, (int) (150 * k), 232, 220, 255);
                textura(buf, TEX_BRILHO, cel, 0, 0, SOL * 2.0F, 0, (int) (200 * k), 220, 232, 255);
                textura(buf, TEX_CIRCULO, cel, 0, 0, SOL * 2.5F, t * 0.12F, (int) (225 * k), 215, 182, 255);
                textura(buf, TEX_CIRCULO, cel, 0, 0, SOL * 3.3F, -t * 0.07F, (int) (130 * k), 255, 217, 138);
            }

            // a LUA: só o pedaço que fica por cima do sol (como num eclipse de verdade)
            float meia = SOL * 1.04F, dx = off * SOL * 2.08F;
            float x0 = Math.max(-SOL, dx - meia), x1 = Math.min(SOL, dx + meia);
            vc = buf.getBuffer(cor);
            if (x1 > x0) retangulo(vc, mc4, x0, -SOL, x1, SOL, 99.0F, argb(255, 7, 4, 14));
            if (k > 0.01F) {   // aro violeta em volta da lua
                int aro = argb((int) (115 * k), 176, 124, 255);
                float g = 1.6F;
                retangulo(vc, mc4, dx - meia - g, -meia - g, dx + meia + g, -meia, 98.5F, aro);
                retangulo(vc, mc4, dx - meia - g, meia, dx + meia + g, meia + g, 98.5F, aro);
                retangulo(vc, mc4, dx - meia - g, -meia, dx - meia, meia, 98.5F, aro);
                retangulo(vc, mc4, dx + meia, -meia, dx + meia + g, meia, 98.5F, aro);
            }
            buf.endBatch(cor);

            // flash na borda ("anel de diamante") ao entrar e sair da totalidade
            if (cov > 0.88F && cov < 0.995F) {
                float fl = 1.0F - Math.abs(cov - 0.94F) / 0.055F;
                float bx = dx - Math.signum(off == 0 ? 1 : off) * meia;
                textura(buf, TEX_BRILHO, cel, bx, -meia * 0.8F, SOL * 1.6F, 0, (int) (255 * Mth.clamp(fl, 0, 1)), 255, 255, 255);
            }
            pose.popPose();
            pose.popPose();
        } catch (Throwable erro) {
            desligado = true;
            RPTagMod.LOGGER.error("RP Tag: céu do eclipse desligado nesta sessão", erro);
        } finally {
            if (mexiNoDepth) {
                try { RenderSystem.enableDepthTest(); } catch (Throwable ignorado) { }
            }
        }
    }

    /** anel laranja/rosa em volta do horizonte inteiro (pôr do sol em 360°). */
    private static void anelDoHorizonte(VertexConsumer vc, Matrix4f m, float a) {
        int seg = 72;
        float r = 120.0F;
        float[] ys = {-8.0F, 4.0F, 14.0F, 34.0F};
        int[] cs = {argb(0, 255, 120, 60), argb((int) (200 * a), 255, 122, 56),
                argb((int) (120 * a), 220, 80, 200), argb(0, 170, 70, 230)};
        for (int i = 0; i < seg; i++) {
            float a0 = Mth.TWO_PI * i / seg, a1 = Mth.TWO_PI * (i + 1) / seg;
            for (int b = 0; b < 3; b++) {
                vc.addVertex(m, Mth.cos(a0) * r, ys[b], Mth.sin(a0) * r).setColor(cs[b]);
                vc.addVertex(m, Mth.cos(a1) * r, ys[b], Mth.sin(a1) * r).setColor(cs[b]);
                vc.addVertex(m, Mth.cos(a1) * r, ys[b + 1], Mth.sin(a1) * r).setColor(cs[b + 1]);
                vc.addVertex(m, Mth.cos(a0) * r, ys[b + 1], Mth.sin(a0) * r).setColor(cs[b + 1]);
            }
        }
    }

    /** cortinas de aurora violeta e turquesa ondulando em volta do céu. */
    private static void auroras(VertexConsumer vc, Matrix4f m, float au, float t) {
        int seg = 160;
        float r = 110.0F;
        for (int i = 0; i < seg; i++) {
            float a0 = Mth.TWO_PI * i / seg, a1 = Mth.TWO_PI * (i + 1) / seg;
            float h0 = 52.0F + 9.0F * Mth.sin(a0 * 3 + t * 0.15F) + 4.0F * Mth.sin(a0 * 7 - t * 0.3F);
            float h1 = 52.0F + 9.0F * Mth.sin(a1 * 3 + t * 0.15F) + 4.0F * Mth.sin(a1 * 7 - t * 0.3F);
            int[] c0 = corAurora(a0, t, au), c1 = corAurora(a1, t, au);
            float[] dh = {-6.0F, 0.0F, 10.0F, 30.0F};
            for (int b = 0; b < 3; b++) {
                vc.addVertex(m, Mth.cos(a0) * r, h0 + dh[b], Mth.sin(a0) * r).setColor(c0[b]);
                vc.addVertex(m, Mth.cos(a1) * r, h1 + dh[b], Mth.sin(a1) * r).setColor(c1[b]);
                vc.addVertex(m, Mth.cos(a1) * r, h1 + dh[b + 1], Mth.sin(a1) * r).setColor(c1[b + 1]);
                vc.addVertex(m, Mth.cos(a0) * r, h0 + dh[b + 1], Mth.sin(a0) * r).setColor(c0[b + 1]);
            }
        }
    }

    /** as 4 cores (embaixo, base acesa, meio, topo apagado) de uma coluna da aurora. */
    private static int[] corAurora(float a, float t, float au) {
        float i = au * (0.55F + 0.45F * Mth.sin(a * 22 + t * 0.6F + 2.0F * Mth.sin(a * 9 - t * 0.4F)));
        float mix = 0.5F + 0.5F * Mth.sin(a * 2 + t * 0.1F);
        int r = (int) Mth.lerp(mix, 64, 184), g = (int) Mth.lerp(mix, 255, 90), b = (int) Mth.lerp(mix, 217, 255);
        return new int[] {argb(0, r, g, b), argb((int) (190 * i), r, g, b), argb((int) (120 * i), r, g, b), argb(0, r, g, b)};
    }

    // ------------------------------------------------------------------ desenho básico

    private static void retangulo(VertexConsumer vc, Matrix4f m, float x0, float z0, float x1, float z1, float y, int c) {
        vc.addVertex(m, x0, y, z0).setColor(c);
        vc.addVertex(m, x1, y, z0).setColor(c);
        vc.addVertex(m, x1, y, z1).setColor(c);
        vc.addVertex(m, x0, y, z1).setColor(c);
        vc.addVertex(m, x0, y, z1).setColor(c);
        vc.addVertex(m, x1, y, z1).setColor(c);
        vc.addVertex(m, x1, y, z0).setColor(c);
        vc.addVertex(m, x0, y, z0).setColor(c);
    }

    /** quad com textura no plano do sol, centrado em (cx,cz), girado {@code ang} rad, tingido. */
    private static void textura(MultiBufferSource.BufferSource buf, ResourceLocation tex, PoseStack.Pose pose,
                                float cx, float cz, float r, float ang, int a, int rr, int gg, int bb) {
        if (a <= 2) return;
        RenderType rt = RenderType.entityTranslucentEmissive(tex);
        VertexConsumer vc = buf.getBuffer(rt);
        float c = Mth.cos(ang) * r, s = Mth.sin(ang) * r;
        float[][] q = {{-c + s, -s - c, 0, 1}, {c + s, s - c, 1, 1}, {c - s, s + c, 1, 0}, {-c - s, -s + c, 0, 0}};
        int ovU = OverlayTexture.NO_OVERLAY & 0xFFFF, ovV = (OverlayTexture.NO_OVERLAY >> 16) & 0xFFFF;
        float y = 99.5F;
        for (int i = 0; i < 4; i++) canto(vc, pose, cx + q[i][0], y, cz + q[i][1], q[i][2], q[i][3], ovU, ovV, a, rr, gg, bb);
        for (int i = 3; i >= 0; i--) canto(vc, pose, cx + q[i][0], y, cz + q[i][1], q[i][2], q[i][3], ovU, ovV, a, rr, gg, bb);
        buf.endBatch(rt);
    }

    private static void canto(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float u, float v,
                              int ovU, int ovV, int a, int rr, int gg, int bb) {
        vc.addVertex(pose, x, y, z).setColor(rr, gg, bb, Math.min(255, a)).setUv(u, v)
                .setUv1(ovU, ovV).setUv2(240, 240).setNormal(0.0F, -1.0F, 0.0F);
    }

    private static int argb(int a, int r, int g, int b) {
        return (Mth.clamp(a, 0, 255) << 24) | (Mth.clamp(r, 0, 255) << 16) | (Mth.clamp(g, 0, 255) << 8) | Mth.clamp(b, 0, 255);
    }

    private EclipseClient() {}
}
