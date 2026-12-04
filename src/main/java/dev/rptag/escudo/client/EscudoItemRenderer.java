package dev.rptag.escudo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.rptag.escudo.Escudo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ShieldModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * (5.78.25) Desenha o Escudo Carmesim com o MESMO modelo do escudo vanilla e a textura
 * {@code rptag:textures/entity/escudo_carmesim.png} (mesmo layout do shield_base do vanilla, em 4x).
 * Troque a textura (ou use CEM/resource pack) para mudar o visual.
 */
public final class EscudoItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final ResourceLocation TEXTURA = Escudo.rl("textures/entity/escudo_carmesim.png");
    private ShieldModel modelo;

    public EscudoItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack ps, MultiBufferSource buf, int luz, int overlay) {
        if (modelo == null) modelo = new ShieldModel(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.SHIELD));
        ps.pushPose();
        ps.scale(1.0F, -1.0F, -1.0F);
        VertexConsumer vc = ItemRenderer.getFoilBufferDirect(buf, modelo.renderType(TEXTURA), true, stack.hasFoil());
        modelo.handle().render(ps, vc, luz, overlay);
        modelo.plate().render(ps, vc, luz, overlay);
        ps.popPose();
    }
}
