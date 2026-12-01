package dev.rptag.yumaho.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.rptag.yumaho.YuMaho;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import org.joml.Matrix4f;

/**
 * Visual da Dimensão Branca: luz sempre cheia, sem sol/lua/estrelas vanilla e sem nuvens vanilla (altura de nuvem NaN).
 * (5.78.20) Céu próprio: abóbada de blocos amarelos, núcleo de luz, estrelas douradas e nuvens de blocos
 * brancos — geometria em {@link YuSkyGeometry} (a mesma usada pela prévia em tools/ceu-yumaho).
 */
@EventBusSubscriber(modid = YuMaho.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class YuWhiteEffects extends DimensionSpecialEffects {
    private YuWhiteEffects() {
        super(Float.NaN, true, SkyType.NONE, true, true);
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) { return color; }

    @Override
    public boolean isFoggyAt(int x, int z) { return false; }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f modelViewMatrix, Camera camera,
                             Matrix4f projectionMatrix, boolean isFoggy, Runnable setupFog) {
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);

        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        YuSkyGeometry.build(ticks + partialTick, (x, y, z, argb) -> bb.addVertex(modelViewMatrix, x, y, z).setColor(argb));
        MeshData mesh = bb.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);

        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        return true; // céu desenhado: o vanilla não desenha por cima
    }


    @SubscribeEvent
    public static void register(RegisterDimensionSpecialEffectsEvent e) {
        e.register(YuMaho.rl("white"), new YuWhiteEffects());
    }
}
