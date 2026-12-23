package dev.rptag.ceu.client;

import org.joml.Matrix4f;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * (5.78.43) DESENHO DE TEXTURA NO CÉU — do mesmo jeito que o vanilla desenha o sol.
 *
 * <p>Na 5.78.35..42 as texturas do céu (brilho, coroa, círculo, brasão) usavam a "tinta" de
 * entidade do Minecraft ({@code entityTranslucentEmissive}). Ela passa pela NÉVOA: a 100 blocos de
 * distância a névoa cobria tudo de cinza e o brilho virava um disco cinza que ESCONDIA o sol
 * (foto do dono no eclipse). Aqui é o shader simples de posição+textura+cor, sem névoa, e o brilho
 * é ADITIVO (soma luz, como o sol): fica claro e não apaga nada por baixo.
 */
public final class CeuDesenho {
    private CeuDesenho() {}

    /**
     * (5.78.44) COMEÇA A DESENHAR NO CÉU com a rotação da câmera aplicada UMA vez só.
     *
     * <p>Até a 5.78.43 o desenho usava a PoseStack do evento AFTER_SKY, e o jogo também aplicava a
     * rotação da câmera na matriz global: o céu girava duas vezes e o brasão "girava junto"
     * quando o jogador virava (foto do dono). Aqui a matriz global vira identidade e a rotação
     * da câmera entra só na PoseStack nova. Chame {@link #terminarCeu()} no finally.
     */
    public static PoseStack comecarCeu(net.neoforged.neoforge.client.event.RenderLevelStageEvent ev) {
        // (5.78.46) a MESMA matriz de câmera que o vanilla usa para desenhar o sol (o NeoForge
        // entrega no evento), e as matrizes globais definidas aqui — não dependemos do que
        // Iris/Sodium/vanilla deixaram nelas.
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new org.joml.Matrix4f(ev.getProjectionMatrix()),
                com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
        org.joml.Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.identity();
        RenderSystem.applyModelViewMatrix();
        PoseStack pose = new PoseStack();
        pose.mulPose(new org.joml.Matrix4f(ev.getModelViewMatrix()));
        return pose;
    }

    public static void terminarCeu() {
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
    }

    /** (5.78.48) começa uma leva de geometria colorida (auroras, fitas, fenda). */
    public static BufferBuilder cores() {
        return Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
    }

    /**
     * Desenha a leva: {@code aditivo} soma luz (aurora, estrelas, cometa), senão mistura normal
     * (o "outro céu" escuro dentro da fenda). Respeita blocos na frente, não grava profundidade.
     */
    public static void fimCores(com.mojang.blaze3d.vertex.VertexConsumer vc, boolean aditivo) {
        if (!(vc instanceof BufferBuilder bb)) return;
        com.mojang.blaze3d.vertex.MeshData mesh = bb.build();
        if (mesh == null) return;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.enableBlend();
        if (aditivo) {
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        } else {
            RenderSystem.defaultBlendFunc();
        }
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        BufferUploader.drawWithShader(mesh);
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
    }

    /**
     * Um quad com textura. {@code cantos} = 4 linhas {x, y, z, u, v} na ordem do contorno.
     * {@code aditivo}: soma luz (brilhos); senão mistura normal com alfa (brasão, lua, lanterna).
     * {@code profundidade}: respeita blocos na frente (lanternas no mundo); no céu vai false.
     */
    public static void quad(ResourceLocation tex, Matrix4f m, float[][] cantos, int a, int r, int g, int b,
                            boolean aditivo, boolean profundidade) {
        if (a <= 2) return;
        a = Math.min(255, a);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, tex);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.enableBlend();
        if (aditivo) {
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        } else {
            RenderSystem.defaultBlendFunc();
        }
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        if (profundidade) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (float[] c : cantos) {
            bb.addVertex(m, c[0], c[1], c[2]).setUv(c[3], c[4]).setColor(r, g, b, a);
        }
        BufferUploader.drawWithShader(bb.buildOrThrow());
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
    }
}
