package dev.rptag.bastao.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rptag.RPTagMod;
import dev.rptag.bastao.ChoqueFxPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** (5.78.26) Desenha os choques do Bastão (geometria em {@link ChoqueGeometry}, aditivo). */
@EventBusSubscriber(modid = RPTagMod.MODID, value = Dist.CLIENT)
public final class ChoqueClient {
    private static final class Corpo { long inicio, fim; boolean atordoado; }
    private static final class Pancada { double x, y, z; float raio; long inicio; int[] alvos; }

    private static final Map<Integer, Corpo> CORPOS = new HashMap<>();
    private static final List<Pancada> PANCADAS = new ArrayList<>();

    private static boolean logou;

    public static void receber(ChoqueFxPayload p) {
        if (!logou) { logou = true; RPTagMod.LOGGER.info("RP Tag: primeiro choque do bastão recebido (tipo {}) — desenhando raios", p.tipo()); }
        long agora = System.currentTimeMillis();
        if (p.tipo() == ChoqueFxPayload.PANCADA) {
            Pancada k = new Pancada();
            k.x = p.x(); k.y = p.y(); k.z = p.z(); k.raio = p.raio(); k.inicio = agora; k.alvos = p.alvos();
            PANCADAS.add(k);
            if (PANCADAS.size() > 8) PANCADAS.remove(0);
            return;
        }
        Corpo c = CORPOS.computeIfAbsent(p.entidade(), k -> new Corpo());
        long fim = agora + p.ticks() * 50L;
        if (p.tipo() == ChoqueFxPayload.ATORDOADO) c.atordoado = true;
        if (fim > c.fim) c.fim = fim;
        c.inicio = agora;
        if (CORPOS.size() > 64) CORPOS.clear();
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || (CORPOS.isEmpty() && PANCADAS.isEmpty())) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel lv = mc.level;
        if (lv == null) return;
        long agora = System.currentTimeMillis();
        long semente = agora / 80L;                                  // os raios "pulam" ~12x por segundo
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = e.getCamera().getPosition();
        Matrix4f m = e.getPoseStack().last().pose();
        MultiBufferSource.BufferSource bs = mc.renderBuffers().bufferSource();
        VertexConsumer vc = bs.getBuffer(ChoqueRenderType.CHOQUE);
        ChoqueGeometry.Sink s = (x, y, z, c) -> vc.addVertex(m, x, y, z).setColor(c);

        Iterator<Map.Entry<Integer, Corpo>> it = CORPOS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Corpo> en = it.next();
            Corpo c = en.getValue();
            Entity ent = lv.getEntity(en.getKey());
            if (ent == null || agora > c.fim) { it.remove(); continue; }
            if (ent.distanceToSqr(cam) > 64 * 64) continue;
            if (ent == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) continue; // não tapa a própria visão
            float forca, idade = (agora - c.inicio) / 1000f;
            int n;
            if (!c.atordoado || idade < 0.6f) { forca = Math.max(0f, 1f - idade / 0.6f) + (c.atordoado ? 0.3f : 0f); n = 6; }
            else { forca = (semente % 4 == 0) ? 0.9f : 0.22f; n = 3; }     // atordoado: faíscas em rajadas
            AABB b = caixa(ent, pt);
            ChoqueGeometry.corpo(s, (float) (b.minX - cam.x), (float) (b.minY - cam.y), (float) (b.minZ - cam.z),
                    (float) (b.maxX - cam.x), (float) (b.maxY - cam.y), (float) (b.maxZ - cam.z), semente * 31 + en.getKey(), Math.min(1f, forca), n);
        }

        Iterator<Pancada> ip = PANCADAS.iterator();
        while (ip.hasNext()) {
            Pancada k = ip.next();
            float t = (agora - k.inicio) / 1000f;
            if (t > 0.8f) { ip.remove(); continue; }
            float cx = (float) (k.x - cam.x), cy = (float) (k.y - cam.y), cz = (float) (k.z - cam.z);
            float cresce = 1f - (float) Math.pow(1f - Math.min(1f, t / 0.35f), 3);
            float some = Math.max(0f, 1f - Math.max(0f, t - 0.3f) / 0.5f);
            ChoqueGeometry.anel(s, cx, cy, cz, k.raio * cresce, semente + k.inicio, some);
            ChoqueGeometry.anel(s, cx, cy, cz, k.raio * cresce * 0.55f, semente * 7 + k.inicio, some * 0.6f);
            if (t < 0.35f)
                for (int id : k.alvos) {
                    Entity a = lv.getEntity(id);
                    if (a == null) continue;
                    AABB b = caixa(a, pt);
                    Vec3 meio = b.getCenter();
                    ChoqueGeometry.arco(s, cx, cy + 0.2f, cz, (float) (meio.x - cam.x), (float) (meio.y - cam.y), (float) (meio.z - cam.z),
                            semente * 13 + id, 1f - t / 0.35f, 0.9f);
                }
        }
        bs.endBatch(ChoqueRenderType.CHOQUE);
    }

    private static AABB caixa(Entity ent, float pt) {
        Vec3 interp = ent.getPosition(pt);
        return ent.getBoundingBox().move(interp.subtract(ent.position()));
    }

    @SubscribeEvent
    public static void saiu(ClientPlayerNetworkEvent.LoggingOut e) {
        CORPOS.clear();
        PANCADAS.clear();
    }

    private ChoqueClient() {}
}
