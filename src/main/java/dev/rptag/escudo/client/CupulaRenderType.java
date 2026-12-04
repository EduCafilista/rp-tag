package dev.rptag.escudo.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;

/**
 * (5.78.25) Render da cúpula: cor por vértice, translúcido NORMAL (fica vermelho em qualquer fundo),
 * sem cull (vê de dentro e de fora) e sem gravar profundidade (a parte de trás aparece através da da frente).
 */
public final class CupulaRenderType extends RenderType {
    private CupulaRenderType(String n, VertexFormat f, VertexFormat.Mode m, int b, boolean c, boolean s, Runnable a, Runnable z) {
        super(n, f, m, b, c, s, a, z);
    }

    public static final RenderType CUPULA = create("rptag_cupula", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS,
            262144, false, false,
            CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER)
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setOutputState(TRANSLUCENT_TARGET)
                    .createCompositeState(false));
}
