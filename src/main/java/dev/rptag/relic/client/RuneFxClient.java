package dev.rptag.relic.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rptag.client.FxQualidade;
import dev.rptag.relic.Relic;
import dev.rptag.relic.Rune;
import dev.rptag.relic.RuneFxPayload;
import dev.rptag.relic.RuneRevealPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import dev.rptag.relic.RuneItem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.*;

import static dev.rptag.relic.client.RuneGfx.*;

/** Efeitos visuais das runas, Coroa Solar e marcas da Visão Ancestral. */
@EventBusSubscriber(modid = Relic.MODID, value = Dist.CLIENT)
public final class RuneFxClient {
    private static final class Fx {
        final int kind, rune, entity, life; final Vec3 pos; int age;
        Fx(RuneFxPayload p) { kind = p.kind(); rune = p.rune(); entity = p.entity(); life = Math.max(4, p.life()); pos = new Vec3(p.x(), p.y(), p.z()); }
    }
    private static final class Mark { final boolean hostile; int left; Mark(boolean h, int l) { hostile = h; left = l; } }

    private static final List<Fx> FX = new ArrayList<>();
    private static final Map<Integer, Mark> MARKS = new HashMap<>();
    private static final int MAX = 24;

    public static void handle(RuneFxPayload p) {
        // (5.78.33) aviso de runa consumida: sempre aparece (mesmo com efeitos desligados)
        if (p.kind() == RuneFxPayload.CONSUMED) { RuneConsumidaHud.mostrar(p.rune()); return; }
        if (FxQualidade.desligado()) return;
        if (FX.size() < MAX) FX.add(new Fx(p));
    }

    public static void reveal(RuneRevealPayload p) {
        MARKS.clear();
        for (int id : p.hostile()) MARKS.put(id, new Mark(true, p.duration()));
        for (int id : p.other()) MARKS.put(id, new Mark(false, p.duration()));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        for (Iterator<Fx> it = FX.iterator(); it.hasNext(); ) { Fx f = it.next(); if (++f.age > f.life) it.remove(); }
        for (Iterator<Mark> it = MARKS.values().iterator(); it.hasNext(); ) if (--it.next().left <= 0) it.remove();
    }

    /**
     * (5.78.33) Efeito preso a um jogador/criatura: se ela nao existe pra mim (vanish tira do rastreio)
     * ou esta invisivel pra mim, o efeito NAO aparece — antes caia na posicao fixa e a aureola
     * aparecia para todos mesmo com o jogador em vanish.
     */
    private static Vec3 where(ClientLevel lv, Fx f, float pt) {
        if (f.entity >= 0) {
            Entity en = lv.getEntity(f.entity);
            Minecraft mc = Minecraft.getInstance();
            if (en == null || !en.isAlive()) return null;
            if (en != mc.player && mc.player != null && en.isInvisibleTo(mc.player)) return null;
            return en.getPosition(pt);
        }
        return f.pos;
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel lv = mc.level;
        if (lv == null) return;
        // (5.78.20) runas soltas no chão ganham aura (sol girando, anéis e feixes na cor da runa)
        List<ItemEntity> drops = new ArrayList<>();
        if (!FxQualidade.desligado() && mc.player != null)
            for (Entity en : lv.entitiesForRendering())
                if (en instanceof ItemEntity ie && ie.getItem().getItem() instanceof RuneItem && ie.distanceToSqr(mc.player) < 48 * 48) drops.add(ie);
        if (FX.isEmpty() && MARKS.isEmpty() && drops.isEmpty()) return;
        Vec3 cam = e.getCamera().getPosition();
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Matrix4f m = e.getPoseStack().last().pose();
        MultiBufferSource.BufferSource bs = mc.renderBuffers().bufferSource();

        if ((!FX.isEmpty() || !drops.isEmpty()) && !FxQualidade.desligado()) {
            VertexConsumer vc = bs.getBuffer(RenderType.lightning());
            for (ItemEntity ie : drops) groundAura(vc, m, cam, ie, lv.getGameTime() + pt, pt);
            for (Fx f : FX) {
                float t = f.age + pt;
                Vec3 o = where(lv, f, pt);
                if (o == null || FxQualidade.longePoder(cam, o, 48.0)) continue;
                float[] c = Rune.ALL[Mth.clamp(f.rune, 0, 6)].col;
                switch (f.kind) {
                    case RuneFxPayload.HEAL -> heal(vc, m, cam, o, f, t, c);
                    case RuneFxPayload.PRIDE -> pride(vc, m, cam, o, f, t, c);
                    case RuneFxPayload.SHOCK -> shock(vc, m, cam, o, f, t, c);
                    case RuneFxPayload.BLAST -> blast(vc, m, cam, o, f, t, c);
                    case RuneFxPayload.DOME -> dome(vc, m, cam, o, f, t, c);
                    case RuneFxPayload.HALO -> halo(vc, m, cam, o, f, t, c);
                    case RuneFxPayload.SAVE -> save(vc, m, cam, o, f, t, c);
                    case RuneFxPayload.DRAIN -> drain(vc, m, cam, o, f, t, c);
                    case RuneFxPayload.BURST -> burst(vc, m, cam, o, f, t, c);
                    case RuneFxPayload.CROWN -> crown(vc, m, cam, o, f, t, c);
                    default -> { }
                }
            }
            bs.endBatch(RenderType.lightning());
        }
        if (!MARKS.isEmpty()) {
            VertexConsumer vc = bs.getBuffer(RuneRenderTypes.XRAY);
            marks(lv, vc, m, cam, pt);
            bs.endBatch(RuneRenderTypes.XRAY);
        }
    }

    // ---- I Origem: anéis dourados e raios subindo, sol no chão
    private static void heal(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 o, Fx f, float t, float[] c) {
        float k = t / f.life;
        for (int i = 0; i < 3; i++) {
            float tt = Mth.clamp((t - i * 5f) / 26f, 0f, 1f);
            if (tt <= 0f || tt >= 1f) continue;
            ring(vc, m, cam, o.add(0, ease(tt) * 2.3, 0), FLAT, 0.95 - 0.3 * tt, 0.95 - 0.3 * tt, 0.07f, 28, t * 0.1f, 14, 0.6f, c, Mth.sin(tt * Mth.PI));
        }
        int rays = FxQualidade.baixoOuMenos() ? 5 : 10;
        for (int i = 0; i < rays; i++) {
            float ang = i * Mth.TWO_PI / rays + t * 0.05f, r = 0.55f + 0.25f * hash(i);
            float h = ease(Mth.clamp((t - hash(i + 9) * 8f) / 28f, 0f, 1f)) * (1.4f + hash(i + 3));
            Vec3 b = o.add(Math.cos(ang) * r, 0.05, Math.sin(ang) * r);
            glow(vc, m, cam, b.add(0, Math.max(0, h - 0.7), 0), b.add(0, h, 0), 0.05f, c, (1f - k) * 0.9f);
        }
        sun(vc, m, cam, o.add(0, 0.06, 0), FLAT, 0.8f + ease(k) * 0.6f, 8, t * 0.08f, 0.06f, c, Mth.sin(Mth.clamp(k, 0, 1) * Mth.PI) * 0.9f);
    }

    // ---- III Orgulho: placas de armadura douradas girando + dois anéis
    private static void pride(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 o, Fx f, float t, float[] c) {
        float fade = Math.min(1f, Math.min(t / 10f, (f.life - t) / 20f));
        if (fade <= 0f) return;
        float pulse = 0.65f + 0.35f * Mth.sin(t * 0.2f);
        for (int i = 0; i < 6; i++) {
            float ang = t * 0.03f + i * Mth.TWO_PI / 6f;
            Vec3 b = o.add(Math.cos(ang) * 0.82, 0, Math.sin(ang) * 0.82);
            glow(vc, m, cam, b.add(0, 0.25, 0), b.add(0, 1.75, 0), 0.06f, c, fade * pulse * 0.8f);
            if (i % 2 == 0) {
                float a2 = ang + Mth.PI / 6f;
                Vec3 q = o.add(Math.cos(a2) * 0.82, 1.0, Math.sin(a2) * 0.82);
                glow(vc, m, cam, b.add(0, 1.0, 0), q, 0.04f, c, fade * 0.5f);
            }
        }
        ring(vc, m, cam, o.add(0, 0.2, 0), FLAT, 0.85, 0.85, 0.06f, 30, -t * 0.05f, 12, 0.65f, c, fade * 0.8f);
        ring(vc, m, cam, o.add(0, 1.8, 0), FLAT, 0.7, 0.7, 0.05f, 30, t * 0.06f, 10, 0.65f, c, fade * 0.7f);
    }

    // ---- IV Memória: onda azul que varre o raio inteiro + olho que abre sobre o jogador
    private static void shock(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 o, Fx f, float t, float[] c) {
        float k = Mth.clamp(t / f.life, 0f, 1f);
        double r = ease(k) * 24.0;
        ring(vc, m, cam, o.add(0, 0.12, 0), FLAT, r, r, 0.22f, 72, 0f, 0, 1f, c, (1f - k) * 0.9f);
        ring(vc, m, cam, o.add(0, 0.12, 0), FLAT, r * 0.7, r * 0.7, 0.12f, 56, 0f, 28, 0.5f, c, (1f - k) * 0.5f);
        Vec3 eye = o.add(0, 2.7, 0);
        Vec3[] b = facing(cam, eye);
        float open = Mth.sin(Mth.clamp(k * 1.6f, 0f, 1f) * Mth.PI);
        ring(vc, m, cam, eye, b, 0.7, 0.28 * open + 0.02, 0.05f, 28, 0f, 0, 1f, c, Math.min(1f, (1f - k) * 1.6f));
        ring(vc, m, cam, eye, b, 0.13, 0.13 * open, 0.04f, 12, 0f, 0, 1f, c, (1f - k));
    }

    // ---- V Conflito: onda de fogo no chão, raios e coluna de luz
    private static void blast(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 o, Fx f, float t, float[] c) {
        float k = Mth.clamp(t / f.life, 0f, 1f);
        for (int i = 0; i < 3; i++) {
            float tt = Mth.clamp((t - i * 3f) / (f.life - 6f), 0f, 1f);
            double r = ease(tt) * 6.2;
            ring(vc, m, cam, o.add(0, 0.15, 0), FLAT, r, r, 0.3f - 0.07f * i, 56, i, 0, 1f, c, (1f - tt) * 0.9f);
        }
        int rays = FxQualidade.baixoOuMenos() ? 8 : 16;
        for (int i = 0; i < rays; i++) {
            float ang = i * Mth.TWO_PI / rays + 0.2f * hash(i);
            double r0 = ease(k) * 1.0, r1 = ease(k) * (3.5 + 3.0 * hash(i + 4));
            Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            glow(vc, m, cam, o.add(d.scale(r0)).add(0, 0.18, 0), o.add(d.scale(r1)).add(0, 0.18, 0), 0.1f, c, (1f - k) * 0.9f);
        }
        float h = 4.5f * ease(k * 2f);
        glow(vc, m, cam, o.add(0, 0.1, 0), o.add(0, 0.1 + h, 0), 0.5f * (1f - k), c, (1f - k));
        sun(vc, m, cam, o.add(0, 0.2, 0), FLAT, 2.2f * ease(k), 12, t * 0.2f, 0.12f, c, (1f - k));
    }

    // ---- VI Sacrifício: cúpula de linhas claras + anel no chão + halo junto ao dono
    private static void dome(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 o, Fx f, float t, float[] c) {
        float fade = Math.min(1f, Math.min(t / 12f, (f.life - t) / 24f));
        if (fade <= 0f) return;
        float grow = ease(Math.min(1f, t / 14f));
        double R = 10.0 * grow;
        for (int i = 1; i <= 3; i++) {
            double ang = i * Math.PI / 8.0, rr = R * Math.cos(ang), y = R * Math.sin(ang);
            ring(vc, m, cam, o.add(0, y, 0), FLAT, rr, rr, 0.07f, 48, t * 0.01f * i, 0, 1f, c, fade * 0.35f);
        }
        ring(vc, m, cam, o.add(0, 0.1, 0), FLAT, R, R, 0.16f, 72, t * 0.01f, 36, 0.6f, c, fade * 0.8f);
        int arcs = FxQualidade.baixoOuMenos() ? 4 : 8;
        for (int i = 0; i < arcs; i++) {
            float az = i * Mth.TWO_PI / arcs + t * 0.004f;
            Vec3 prev = null;
            for (int k = 0; k <= 8; k++) {
                double el = k * (Math.PI / 2) / 8.0;
                Vec3 p = o.add(Math.cos(az) * R * Math.cos(el), R * Math.sin(el), Math.sin(az) * R * Math.cos(el));
                if (prev != null) glow(vc, m, cam, prev, p, 0.05f, c, fade * 0.3f);
                prev = p;
            }
        }
        Vec3 core = o.add(0, 1.0, 0);
        float pulse = 0.8f + 0.2f * Mth.sin(t * 0.25f);
        ring(vc, m, cam, core, facing(cam, core), 1.0 * pulse, 1.0 * pulse, 0.05f, 28, t * 0.04f, 14, 0.7f, c, fade * 0.8f);
        ring(vc, m, cam, core, FLAT, 0.9 * pulse, 0.9 * pulse, 0.04f, 28, -t * 0.04f, 14, 0.7f, c, fade * 0.6f);
    }

    // ---- VII Segundo Sol: sol atrás da cabeça enquanto a runa está armada
    private static void halo(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 o, Fx f, float t, float[] c) {
        float fade = Math.min(1f, Math.min(t / 14f, (f.life - t) / 30f));
        if (fade <= 0f) return;
        if (f.life - t < 100 && ((int) t / 3) % 2 == 0) fade *= 0.5f;
        Vec3 at = o.add(0, 2.95 + 0.06 * Mth.sin(t * 0.1f), 0);
        Vec3[] b = facing(cam, at);
        sun(vc, m, cam, at, b, 0.6f, 8, t * 0.03f, 0.05f, c, fade);
        ring(vc, m, cam, at, b, 0.95, 0.95, 0.035f, 36, -t * 0.02f, 18, 0.55f, c, fade * 0.6f);
        ring(vc, m, cam, o.add(0, 0.12, 0), FLAT, 0.9, 0.9, 0.05f, 28, t * 0.05f, 12, 0.6f, c, fade * 0.5f);
    }

    // ---- VII salvo pelo Sol: explosão radiante
    private static void save(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 o, Fx f, float t, float[] c) {
        float k = Mth.clamp(t / f.life, 0f, 1f);
        Vec3 ch = o.add(0, 1.0, 0);
        int rays = FxQualidade.baixoOuMenos() ? 12 : 24;
        for (int i = 0; i < rays; i++) {
            float az = i * Mth.TWO_PI / rays, el = (hash(i) - 0.5f) * 1.6f;
            Vec3 d = new Vec3(Math.cos(az) * Math.cos(el), Math.sin(el), Math.sin(az) * Math.cos(el));
            double r0 = 0.4 + ease(k) * 1.0, r1 = 0.8 + ease(k) * (4.0 + 2.5 * hash(i + 7));
            glow(vc, m, cam, ch.add(d.scale(r0)), ch.add(d.scale(r1)), 0.12f, c, (1f - k) * 0.95f);
        }
        for (int i = 0; i < 3; i++) {
            float tt = Mth.clamp((t - i * 4f) / (f.life - 8f), 0f, 1f);
            Vec3[] b = facing(cam, ch);
            ring(vc, m, cam, ch, b, ease(tt) * 3.4, ease(tt) * 3.4, 0.14f, 56, 0f, 0, 1f, c, (1f - tt));
        }
        glow(vc, m, cam, o.add(0, 0, 0), o.add(0, 7.0 * ease(k * 1.5f), 0), 0.7f * (1f - k), c, (1f - k));
        sun(vc, m, cam, ch.add(0, 0.4, 0), facing(cam, ch), 1.6f * ease(k), 8, t * 0.1f, 0.1f, c, (1f - k));
    }

    // ---- II Sangue: filetes vermelhos sobem do corpo
    private static void drain(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 o, Fx f, float t, float[] c) {
        float k = Mth.clamp(t / f.life, 0f, 1f);
        ring(vc, m, cam, o.add(0, 0.2 + ease(k) * 1.5, 0), FLAT, 0.7 - 0.3 * k, 0.7 - 0.3 * k, 0.05f, 24, t * 0.2f, 8, 0.6f, c, 1f - k);
        for (int i = 0; i < 6; i++) {
            float ang = i * Mth.TWO_PI / 6f + hash(i) * 0.5f;
            Vec3 b = o.add(Math.cos(ang) * 0.5, 0.3, Math.sin(ang) * 0.5);
            glow(vc, m, cam, b.add(0, ease(k) * 0.9, 0), b.add(0, 0.3 + ease(k) * 1.2, 0), 0.04f, c, (1f - k) * 0.9f);
        }
    }

    // ---- pesquisa concluída: estrela radiante com a cor da runa
    private static void burst(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 o, Fx f, float t, float[] c) {
        float k = Mth.clamp(t / f.life, 0f, 1f);
        Vec3 at = o.add(0, 1.2, 0);
        Vec3[] b = facing(cam, at);
        sun(vc, m, cam, at, b, 0.5f + 1.8f * ease(k), 8, t * 0.06f, 0.08f, c, Mth.sin(k * Mth.PI));
        for (int i = 0; i < 3; i++) {
            float tt = Mth.clamp((t - i * 6f) / 36f, 0f, 1f);
            ring(vc, m, cam, o.add(0, 0.12 + tt * 2.4, 0), FLAT, 1.0 - 0.4 * tt, 1.0 - 0.4 * tt, 0.07f, 30, t * 0.1f, 15, 0.6f, c, Mth.sin(tt * Mth.PI));
        }
    }

    // ---- Coroa Solar (7/7): coroa dourada suave flutuando sobre a cabeça
    private static void crown(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 o, Fx f, float t, float[] c) {
        if (FxQualidade.minimoOuMenos()) return;
        float fade = Mth.sin(Mth.clamp(t / f.life, 0f, 1f) * Mth.PI) * 0.55f;
        if (fade <= 0.02f) return;
        Vec3 at = o.add(0, 2.22 + 0.04 * Mth.sin(t * 0.12f), 0);
        ring(vc, m, cam, at, FLAT, 0.38, 0.38, 0.03f, 24, t * 0.03f, 7, 0.65f, c, fade);
    }

    // ---- Visão Ancestral: marcas através das paredes (vermelho = hostil/vulnerável, azul claro = neutro)
    private static void marks(ClientLevel lv, VertexConsumer vc, Matrix4f m, Vec3 cam, float pt) {
        float tm = lv.getGameTime() + pt;
        for (Iterator<Map.Entry<Integer, Mark>> it = MARKS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Mark> en = it.next();
            Entity ent = lv.getEntity(en.getKey());
            if (ent == null || !ent.isAlive()) { it.remove(); continue; }
            Mark mk = en.getValue();
            float[] c = mk.hostile ? new float[]{1f, 0.25f, 0.12f, 1f} : new float[]{0.55f, 0.82f, 1f, 1f};
            float a = Math.min(1f, mk.left / 25f) * (0.75f + 0.25f * Mth.sin(tm * 0.2f));
            Vec3 pos = ent.getPosition(pt);
            double h = ent.getBbHeight(), w = Math.max(0.5, ent.getBbWidth());
            ring(vc, m, cam, pos.add(0, 0.05, 0), FLAT, w * 0.9, w * 0.9, 0.05f, 24, tm * 0.04f, 10, 0.6f, c, a * 0.8f);
            Vec3 head = pos.add(0, h + 0.5 + 0.05 * Mth.sin(tm * 0.15f), 0);
            Vec3[] hb = facing(cam, head);
            ring(vc, m, cam, head, hb, 0.2, 0.08, 0.025f, 14, 0f, 0, 1f, c, a);
            ring(vc, m, cam, head, hb, 0.04, 0.04, 0.02f, 8, 0f, 0, 1f, c, a);
            if (mk.hostile) {
                Vec3 wp = pos.add(0, h * 0.62, 0);
                Vec3[] b = facing(cam, wp);
                float s = (float) Math.max(0.22, w * 0.35) * (1f + 0.12f * Mth.sin(tm * 0.3f));
                ring(vc, m, cam, wp, b, s, s, 0.03f, 20, tm * 0.05f, 0, 1f, c, a);
                ring(vc, m, cam, wp, b, s * 0.45, s * 0.45, 0.025f, 14, 0f, 0, 1f, c, a);
                for (int i = 0; i < 4; i++) {
                    Vec3 d = b[0].scale(Math.cos(i * Math.PI / 2)).add(b[1].scale(Math.sin(i * Math.PI / 2)));
                    glow(vc, m, cam, wp.add(d.scale(s * 0.6)), wp.add(d.scale(s * 1.5)), 0.03f, c, a);
                }
            }
        }
    }

    private RuneFxClient() {}

    // ---- runa solta no chão: sol girando, anel e feixes de luz subindo (cor da runa)
    private static void groundAura(VertexConsumer vc, Matrix4f m, Vec3 cam, ItemEntity ie, float t, float pt) {
        Rune r = Rune.of(ie.getItem());
        if (r == null) return;
        float[] c = r.col;
        Vec3 o = ie.getPosition(pt);
        Vec3 core = o.add(0, 0.55 + 0.08 * Mth.sin(t * 0.1f), 0);
        sun(vc, m, cam, core, facing(cam, core), 0.42f, 8, t * 0.03f, 0.03f, c, 0.55f);
        ring(vc, m, cam, o.add(0, 0.04, 0), FLAT, 0.55, 0.55, 0.04f, 24, t * 0.04f, 12, 0.6f, c, 0.6f);
        ring(vc, m, cam, o.add(0, 0.04, 0), FLAT, 0.8, 0.8, 0.025f, 28, -t * 0.03f, 14, 0.5f, c, 0.35f);
        for (int i = 0; i < 4; i++) {
            float ang = t * 0.02f + i * Mth.HALF_PI, h = 0.9f + 0.7f * (0.5f + 0.5f * Mth.sin(t * 0.07f + i * 1.7f));
            Vec3 b = o.add(Math.cos(ang) * 0.5, 0.05, Math.sin(ang) * 0.5);
            glow(vc, m, cam, b, b.add(0, h, 0), 0.03f, c, 0.4f);
        }
        for (int i = 0; i < 3; i++) {
            float ang = -t * 0.06f + i * Mth.TWO_PI / 3f;
            Vec3 p0 = core.add(Math.cos(ang) * 0.5, 0.1 * Mth.sin(t * 0.2f + i), Math.sin(ang) * 0.5);
            Vec3 p1 = core.add(Math.cos(ang + 0.35f) * 0.5, 0.1 * Mth.sin(t * 0.2f + i + 0.4f), Math.sin(ang + 0.35f) * 0.5);
            glow(vc, m, cam, p0, p1, 0.04f, c, 0.9f);
        }
    }
}
