package dev.rptag.relic;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;

import java.util.List;

/**
 * Item de cada uma das Sete Runas do Sol.
 *
 * <ul>
 *   <li><b>Não pesquisada:</b> Clique Direito (ou tecla N) abre direto a tela da Constelação!</li>
 *   <li><b>Pesquisada:</b>
 *     <ul>
 *       <li><b>Clique Direito:</b> equipa no Porta-Runas Solar interno (consumindo o item para o encaixe solar);
 *           se já estiver equipada e for runa ativa, dispara a runa na hora!</li>
 *       <li><b>Shift + Clique Direito:</b> abre a Roda das Runas (para gerenciar/desequipar ou ativar qualquer runa).</li>
 *     </ul>
 *   </li>
 * </ul>
 */
public final class RuneItem extends Item {
    public final Rune rune;

    public RuneItem(Properties p, Rune rune) { super(p); this.rune = rune; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        boolean res = (player.getData(RelicAttachments.RESEARCH.get()) & rune.bit()) != 0;

        if (!res) {
            if (level.isClientSide && FMLEnvironment.dist == Dist.CLIENT) {
                dev.rptag.relic.client.RelicClient.openConstellation(rune);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        if (player.isShiftKeyDown()) {
            if (level.isClientSide && FMLEnvironment.dist == Dist.CLIENT) {
                dev.rptag.relic.client.RelicClient.openWheel();
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            if (!RelicSlots.isEquipped(sp, rune) && RelicSlots.hasCurios()) {
                // (5.78.34) com Curios a runa e uma reliquia: vai no slot de Runas, nao e consumida
                sp.displayClientMessage(Component.translatable("msg.rune.put_curios",
                        Component.translatable(rune.key())).withStyle(ChatFormatting.YELLOW), true);
            } else if (!RelicSlots.isEquipped(sp, rune)) {
                RelicSlots.setNativeEquipped(sp, rune, true);
                if (!sp.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                level.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                        SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0f, 1.25f);
                sp.displayClientMessage(Component.translatable("msg.rune.equipped",
                        Component.translatable(rune.key())).withStyle(ChatFormatting.GOLD), true);
            } else if (rune.active) {
                RuneLogic.activate(sp, rune.ordinal());
            } else {
                sp.displayClientMessage(Component.translatable("msg.rune.passive",
                        Component.translatable(rune.key())).withStyle(ChatFormatting.YELLOW), true);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable(rune.key() + ".title").withStyle(ChatFormatting.GOLD));
        String cd = rune.active
                ? " · " + (rune.cooldownTicks / 20) + "s"
                : " · Passiva";
        tip.add(Component.translatable(rune.key() + ".type").append(Component.literal(cd)).withStyle(ChatFormatting.GRAY));
        tip.add(Component.empty());
        tip.add(Component.translatable(rune.key() + ".effect").withStyle(ChatFormatting.YELLOW));
        tip.add(Component.empty());
        tip.add(Component.translatable(rune.key() + ".quote").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        if (FMLEnvironment.dist == Dist.CLIENT) dev.rptag.relic.client.RelicClient.appendStatus(rune, tip);
    }

    // (5.78.20) sem brilho de encantamento: o roxo sujava o dourado do modelo 3D (o status de pesquisa segue no tooltip)
    @Override
    public boolean isFoil(ItemStack stack) {
        return false;
    }
}
