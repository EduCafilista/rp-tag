package dev.rptag.bastao.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;

/**
 * (5.78.29) Render dos raios do Bastão: brilho ADITIVO igual ao do raio vanilla, mas SEM CULL (as fitas finas
 * eram descartadas pelo RenderType.lightning(), que esconde a face "de costas" — por isso os raios não
 * apareciam no jogo) e sem gravar profundidade (raio na frente de raio não some).
 */
public final class ChoqueRenderType extends RenderType {
    private ChoqueRenderType(String n, VertexFormat f, VertexFormat.Mode m, int b, boolean c, boolean s, Runnable a, Runnable z) {
        super(n, f, m, b, c, s, a, z);
    }

    public static final RenderType CHOQUE = create("rptag_choque", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS,
            131072, false, false,
            CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(LIGHTNING_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setOutputState(TRANSLUCENT_TARGET)
                    .createCompositeState(false));
}
