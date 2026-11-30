package dev.rptag.relic.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;

/** Brilho aditivo SEM teste de profundidade: aparece através de paredes (marcas da Visão Ancestral). */
public final class RuneRenderTypes extends RenderType {
    public static final RenderType XRAY = create("rune_xray",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, true,
            CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setDepthTestState(NO_DEPTH_TEST)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    private RuneRenderTypes(String n, VertexFormat f, VertexFormat.Mode m, int s, boolean a, boolean so, Runnable setup, Runnable clear) {
        super(n, f, m, s, a, so, setup, clear);
        throw new IllegalStateException("Não instanciar");
    }
}
