package dev.rptag.relic.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rptag.client.FxQualidade;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Fitas, anéis, raios e o desenho do Sol. Tudo procedural e otimizado via FxQualidade. */
public final class RuneGfx {
    public static final float[] WHITE = {1f, 0.97f, 0.85f, 1f};

    public static void v(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 p, float[] c, float a) {
        vc.addVertex(m, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z)).setColor(c[0], c[1], c[2], Mth.clamp(a, 0f, 1f));
    }

    public static void ribbon(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 p0, Vec3 p1, float w, float[] c, float a) {
        if (a <= 0.004f) return;
        Vec3 mid = p0.add(p1).scale(0.5).subtract(cam);
        Vec3 side = p1.subtract(p0).cross(mid);
        if (side.lengthSqr() < 1e-12) return;
        side = side.normalize().scale(w * 0.5);
        v(vc, m, cam, p0.add(side), c, a);
        v(vc, m, cam, p0.subtract(side), c, a);
        v(vc, m, cam, p1.subtract(side), c, a);
        v(vc, m, cam, p1.add(side), c, a);
    }

    /** Halo largo + miolo + núcleo claro (reduzido automaticamente em qualidades baixas). */
    public static void glow(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 p0, Vec3 p1, float w, float[] c, float a) {
        if (!FxQualidade.baixoOuMenos()) {
            ribbon(vc, m, cam, p0, p1, w * 2.6f, c, a * 0.18f);
        }
        ribbon(vc, m, cam, p0, p1, w, c, a * 0.75f);
        if (!FxQualidade.minimoOuMenos()) {
            ribbon(vc, m, cam, p0, p1, w * 0.35f, WHITE, a);
        }
    }

    /** Base (direita, cima) voltada para a câmera. */
    public static Vec3[] facing(Vec3 cam, Vec3 at) {
        Vec3 n = cam.subtract(at);
        if (n.lengthSqr() < 1e-6) n = new Vec3(0, 0, 1);
        n = n.normalize();
        Vec3 r = new Vec3(0, 1, 0).cross(n);
        if (r.lengthSqr() < 1e-6) r = new Vec3(1, 0, 0);
        r = r.normalize();
        return new Vec3[]{r, n.cross(r).normalize()};
    }

    public static final Vec3[] FLAT = {new Vec3(1, 0, 0), new Vec3(0, 0, 1)};

    /** Anel (ou elipse) num plano de base b. */
    public static void ring(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 o, Vec3[] b, double rx, double ry, float w, int segs, float rot,
                     int dashes, float dashFrac, float[] c, float a) {
        segs = FxQualidade.segmentos(segs);
        int per = dashes > 0 ? Math.max(1, segs / Math.max(1, dashes)) : segs;
        Vec3 prev = null;
        for (int k = 0; k <= segs; k++) {
            float ang = rot + (float) (Math.PI * 2 * k / segs);
            Vec3 p = o.add(b[0].scale(Math.cos(ang) * rx)).add(b[1].scale(Math.sin(ang) * ry));
            if (prev != null && (dashes <= 0 || ((k - 1) % per) < per * dashFrac)) glow(vc, m, cam, prev, p, w, c, a);
            prev = p;
        }
    }

    /** O Sol: anel + raios alternados longos e curtos (n pares). */
    public static void sun(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 o, Vec3[] b, float r, int n, float rot, float w, float[] c, float a) {
        ring(vc, m, cam, o, b, r * 0.55, r * 0.55, w, 28, rot, 0, 1f, c, a);
        int pairs = FxQualidade.baixoOuMenos() ? Math.max(4, n / 2) : n;
        for (int i = 0; i < pairs * 2; i++) {
            float ang = rot + (float) (Math.PI * i / pairs);
            float r0 = r * 0.62f, r1 = r * (i % 2 == 0 ? 1.15f : 0.85f);
            Vec3 d = b[0].scale(Math.cos(ang)).add(b[1].scale(Math.sin(ang)));
            glow(vc, m, cam, o.add(d.scale(r0)), o.add(d.scale(r1)), w, c, a);
        }
    }

    public static float ease(float t) { t = Mth.clamp(t, 0f, 1f); return 1f - (1f - t) * (1f - t) * (1f - t); }
    public static float hash(int n) { float s = Mth.sin(n * 12.9898f + 78.233f) * 43758.5453f; return s - (float) Math.floor(s); }

    private RuneGfx() {}
}
