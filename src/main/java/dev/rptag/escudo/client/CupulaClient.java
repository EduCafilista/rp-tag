package dev.rptag.escudo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rptag.RPTagMod;
import dev.rptag.escudo.CupulaPayload;
import dev.rptag.escudo.EscudoEstado;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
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

/** (5.78.25) Cúpulas vistas por este cliente (estado vem do servidor; desenho em {@link CupulaGeometry}). */
@EventBusSubscriber(modid = RPTagMod.MODID, value = Dist.CLIENT)
public final class CupulaClient {
    private static final class Estado {
        double x, y, z;
        float raio, hp, max;
        long nasceu, ultimoSync, acabou;
        boolean quebrou;
        final List<float[]> golpes = new ArrayList<>(); // {dx,dy,dz,inicioMs}
    }

    private static final Map<Integer, Estado> CUPULAS = new HashMap<>();
    private static final CupulaGeometry.Frame FRAME = new CupulaGeometry.Frame();

    public static void receber(CupulaPayload p) {
        long agora = System.currentTimeMillis();
        Estado s = CUPULAS.get(p.id());
        if (p.op() == CupulaPayload.FIM) {
            if (s != null && s.acabou == 0) { s.acabou = agora; s.quebrou = p.hp() <= 0; }
            return;
        }
        if (s == null) {
            s = new Estado();
            s.nasceu = agora;
            CUPULAS.put(p.id(), s);
        }
        s.x = p.x(); s.y = p.y(); s.z = p.z();
        s.raio = p.raio(); s.hp = p.hp(); s.max = p.max();
        s.ultimoSync = agora;
        if (p.op() == CupulaPayload.GOLPE) {
            s.golpes.add(new float[]{p.dx(), p.dy(), p.dz(), agora});
            if (s.golpes.size() > 8) s.golpes.remove(0);
        }
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || CUPULAS.isEmpty()) return;
        long agora = System.currentTimeMillis();
        Vec3 cam = e.getCamera().getPosition();
        MultiBufferSource.BufferSource bs = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer vc = null;
        PoseStack ps = e.getPoseStack();
        Iterator<Estado> it = CUPULAS.values().iterator();
        while (it.hasNext()) {
            Estado s = it.next();
            if ((s.acabou > 0 && agora - s.acabou > 700) || (s.acabou == 0 && agora - s.ultimoSync > 6000)) { it.remove(); continue; }
            double dx = s.x - cam.x, dy = s.y - cam.y, dz = s.z - cam.z;
            if (dx * dx + dy * dy + dz * dz > 128 * 128) continue;
            CupulaGeometry.Frame f = FRAME;
            f.raio = s.raio;
            f.t = (agora - s.nasceu) / 1000f;
            f.nascer = f.t / 0.6f;
            f.vida = s.max > 0 ? Math.max(0f, s.hp / s.max) : 1f;
            f.quebrou = s.quebrou;
            f.sumir = s.acabou > 0 ? Math.min(1f, (agora - s.acabou) / 650f) : 0f;
            f.camX = (float) -dx; f.camY = (float) -dy; f.camZ = (float) -dz;
            s.golpes.removeIf(g -> agora - (long) g[3] > 1000);
            float[][] gs = new float[s.golpes.size()][];
            for (int i = 0; i < gs.length; i++) {
                float[] g = s.golpes.get(i);
                gs[i] = new float[]{g[0], g[1], g[2], (agora - (long) g[3]) / 1000f};
            }
            f.golpes = gs;
            if (vc == null) vc = bs.getBuffer(CupulaRenderType.CUPULA);
            ps.pushPose();
            ps.translate(dx, dy, dz);
            Matrix4f m = ps.last().pose();
            final VertexConsumer out = vc;
            CupulaGeometry.build(f, (x, y, z, c) -> out.addVertex(m, x, y, z).setColor(c));
            ps.popPose();
        }
        if (vc != null) bs.endBatch(CupulaRenderType.CUPULA);
    }

    @SubscribeEvent
    public static void saiu(ClientPlayerNetworkEvent.LoggingOut e) {
        CUPULAS.clear();
        EscudoEstado.receber(new dev.rptag.escudo.EscudoHudPayload(0, 9, 0, 0, 0));
    }

    private CupulaClient() {}
}
