package dev.rptag.sol.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rptag.relic.client.RuneGfx;
import dev.rptag.sol.Sol;
import dev.rptag.sol.SolEffects;
import dev.rptag.sol.SolFxPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import static dev.rptag.relic.client.RuneGfx.*;

/** Desenha: Destruição Celeste (sol na palma, bola, explosão), Raio Solar, Grito do Warden e as chamas da Chama Celestial. */
@EventBusSubscriber(modid = Sol.MODID, value = Dist.CLIENT)
public final class SolFxClient {
    private static final float[] GOLD = {1f, 0.72f, 0.12f, 1f}, ORANGE = {1f, 0.45f, 0.05f, 1f}, SCULK = {0.1f, 0.85f, 0.9f, 1f};

    private static final class Fx {
        final int kind, entity, life; final Vec3 a, b; int age;
        Fx(SolFxPayload p) { kind = p.kind(); a = p.a(); b = p.b(); entity = p.entity(); life = Math.max(3, p.life()); }
    }
    private static final List<Fx> FX = new ArrayList<>();

    public static void handle(SolFxPayload p) { if (FX.size() < 24) FX.add(new Fx(p)); }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        for (Iterator<Fx> it = FX.iterator(); it.hasNext(); ) { Fx f = it.next(); if (++f.age > f.life) it.remove(); }
    }

    private static Vec3 palm(Entity en, float pt) {
        Vec3 look = en.getViewVector(pt), side = look.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        float s = en instanceof LivingEntity le ? le.getScale() : 1f;
        return en.getEyePosition(pt).add(look.scale(0.9 * s)).add(side.scale(-0.35 * s)).add(0, -0.45 * s, 0);
    }

    private static Vec3 mouth(Entity en, float pt) {
        float s = en instanceof LivingEntity le ? le.getScale() : 1f;
        return en.getEyePosition(pt).add(en.getViewVector(pt).scale(0.7 * s)).add(0, -0.25 * s, 0);
    }

    /** Sol em miniatura: núcleo, anéis em 3 planos e raios. */
    private static void miniSun(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 o, float r, float t, float a) {
        Vec3[] fc = facing(cam, o);
        sun(vc, m, cam, o, fc, r, 8, t * 0.08f, r * 0.12f, GOLD, a);
        ring(vc, m, cam, o, fc, r * 0.45, r * 0.45, r * 0.35f, 16, 0, 0, 1f, new float[]{1f, 0.95f, 0.6f, 1f}, a);
        Vec3[] tilt = {new Vec3(1, 0, 0), new Vec3(0, Math.cos(t * 0.1), Math.sin(t * 0.1))};
        ring(vc, m, cam, o, tilt, r * 0.8, r * 0.8, r * 0.1f, 20, t * 0.2f, 6, 0.6f, ORANGE, a * 0.8f);
        ring(vc, m, cam, o, FLAT, r * 0.9, r * 0.9, r * 0.1f, 20, -t * 0.2f, 6, 0.6f, ORANGE, a * 0.8f);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel lv = mc.level;
        if (lv == null || mc.player == null) return;
        List<LivingEntity> burning = new ArrayList<>();
        for (Entity en : lv.entitiesForRendering())
            if (en instanceof LivingEntity le && le.hasEffect(SolEffects.FLAME) && le.distanceToSqr(mc.player) < 64 * 64) burning.add(le);
        if (FX.isEmpty() && burning.isEmpty()) return;
        Vec3 cam = e.getCamera().getPosition();
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Matrix4f m = e.getPoseStack().last().pose();
        MultiBufferSource.BufferSource bs = mc.renderBuffers().bufferSource();
        VertexConsumer vc = bs.getBuffer(RenderType.lightning());
        float gt = lv.getGameTime() + pt;

        for (LivingEntity le : burning) flames(vc, m, cam, le, gt, pt);
        for (Fx f : FX) {
            float t = f.age + pt, u = Mth.clamp(t / f.life, 0f, 1f);
            Entity en = f.entity >= 0 ? lv.getEntity(f.entity) : null;
            switch (f.kind) {
                case SolFxPayload.ORB_CHARGE -> { if (en != null) miniSun(vc, m, cam, palm(en, pt), 0.1f + 0.45f * ease(u), t, 0.5f + 0.5f * u); }
                case SolFxPayload.ORB -> {
                    Vec3 o = f.a.lerp(f.b, u);
                    miniSun(vc, m, cam, o, 0.6f, t, 1f);
                    for (int i = 1; i <= 6; i++) {                                    // rastro
                        Vec3 tr = f.a.lerp(f.b, Math.max(0, u - i * 0.04f));
                        glow(vc, m, cam, tr, tr.add(0, 0.001, 0), 0.5f - i * 0.06f, ORANGE, 0.5f - i * 0.07f);
                    }
                }
                case SolFxPayload.EXPLODE -> explosion(vc, m, cam, f.a, u, t);
                case SolFxPayload.BEAM_CHARGE -> { if (en != null) miniSun(vc, m, cam, mouth(en, pt), (0.2f + 1.4f * ease(u)) * scale(en), t, 0.5f + 0.5f * u); }
                case SolFxPayload.BEAM -> { if (en != null) beam(vc, m, cam, en, u, t, pt); }
                case SolFxPayload.ROAR -> {
                    Vec3 o = f.a.add(0, 1, 0);
                    Vec3[] fc = facing(cam, o);
                    for (int i = 0; i < 3; i++) {
                        float k = Mth.clamp(u * 1.4f - i * 0.18f, 0f, 1f);
                        if (k > 0) ring(vc, m, cam, o, fc, 1 + 11 * ease(k), 1 + 11 * ease(k), 0.25f, 40, 0, 0, 1f, SCULK, (1f - k) * 0.9f);
                    }
                    ring(vc, m, cam, f.a.add(0, 0.1, 0), FLAT, 12 * ease(u), 12 * ease(u), 0.4f, 48, 0, 0, 1f, SCULK, (1f - u) * 0.8f);
                }
                default -> { }
            }
        }
        bs.endBatch(RenderType.lightning());
    }

    private static float scale(Entity en) { return en instanceof LivingEntity le ? Math.max(1f, le.getScale() * 0.5f) : 1f; }

    private static void explosion(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 o, float u, float t) {
        float r = 1 + 8 * ease(u), a = 1f - u;
        Vec3[] fc = facing(cam, o);
        ring(vc, m, cam, o, fc, r, r, 0.5f, 48, 0, 0, 1f, GOLD, a);
        ring(vc, m, cam, o, FLAT, r, r, 0.4f, 48, 0, 0, 1f, ORANGE, a);
        ring(vc, m, cam, o, new Vec3[]{new Vec3(1, 0, 0), new Vec3(0, 1, 0)}, r * 0.8, r * 0.8, 0.3f, 40, 0, 0, 1f, GOLD, a * 0.8f);
        sun(vc, m, cam, o, fc, 2.5f * (1f - u * 0.6f) + 1, 10, t * 0.05f, 0.35f, GOLD, a);
        for (int i = 0; i < 18; i++) {                                                 // raios de luz
            float ang = hash(i) * 6.2832f, el = (hash(i + 40) - 0.3f) * 1.4f;
            Vec3 d = new Vec3(Math.cos(ang) * Math.cos(el), Math.sin(el), Math.sin(ang) * Math.cos(el));
            glow(vc, m, cam, o.add(d.scale(r * 0.3)), o.add(d.scale(r * (0.9 + hash(i + 9) * 0.6))), 0.18f, GOLD, a);
        }
    }

    private static void beam(VertexConsumer vc, Matrix4f m, Vec3 cam, Entity en, float u, float t, float pt) {
        Vec3 s = mouth(en, pt), d = en.getViewVector(pt);
        double len = 70;
        Vec3 end = s.add(d.scale(len));
        float k = (u < 0.1f ? u / 0.1f : u > 0.85f ? (1f - u) / 0.15f : 1f);
        float w = (1.4f + 0.25f * Mth.sin(t * 1.7f)) * scale(en) * k;
        glow(vc, m, cam, s, end, w, GOLD, 1f);
        ribbon(vc, m, cam, s, end, w * 0.5f, new float[]{1f, 1f, 0.85f, 1f}, 0.9f);
        for (int i = 0; i < 14; i++) {                                                 // anéis correndo pelo feixe
            double p = ((t * 2.5 + i * 5) % len);
            Vec3 o = s.add(d.scale(p));
            Vec3 side = d.cross(new Vec3(0, 1, 0));
            side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
            Vec3[] b = {side, d.cross(side).normalize()};
            ring(vc, m, cam, o, b, w * 1.3, w * 1.3, 0.12f, 14, t * 0.3f, 0, 1f, ORANGE, 0.6f * k);
        }
        miniSun(vc, m, cam, s, w * 0.9f, t, k);
    }

    /** Chamas douradas em volta de quem está com Chama Celestial. */
    private static void flames(VertexConsumer vc, Matrix4f m, Vec3 cam, LivingEntity le, float gt, float pt) {
        Vec3 o = le.getPosition(pt);
        float h = le.getBbHeight(), w = le.getBbWidth() * 0.55f;
        int id = le.getId();
        for (int i = 0; i < 9; i++) {
            float ang = hash(id * 7 + i) * 6.2832f + gt * 0.04f * (i % 2 == 0 ? 1 : -1);
            float ph = (gt * 0.09f + hash(id + i * 3)) % 1f;
            Vec3 base = o.add(Math.cos(ang) * w, ph * h * 0.7f, Math.sin(ang) * w);
            Vec3 tip = base.add(Math.sin(gt * 0.3f + i) * 0.08f, h * 0.35f * (1f - ph * 0.5f), Math.cos(gt * 0.27f + i) * 0.08f);
            glow(vc, m, cam, base, tip, 0.2f * (1f - ph), ph < 0.5f ? GOLD : ORANGE, 0.9f * (1f - ph));
        }
    }

    private SolFxClient() {}
}
