package dev.rptag.relic;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * O Oitavo Selo. Botão direito: Plenitude Solar (as sete essências de uma vez para todos num raio de 24 blocos)
 * + Libertação Completa (barreiras da tag rptag:prison_barrier somem, luz dourada, o Sol renasce). Não gasta; recarga de 5 min.
 */
public class SolarSealItem extends Item {
    public SolarSealItem(Properties p) { super(p); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack s = player.getItemInHand(hand);
        if (!level.isClientSide && player instanceof ServerPlayer sp) RuneLogic.plenitude(sp);
        return InteractionResultHolder.sidedSuccess(s, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("seal.title").withStyle(ChatFormatting.GOLD));
        tip.add(Component.translatable("seal.type").withStyle(ChatFormatting.DARK_AQUA));
        tip.add(Component.empty());
        tip.add(Component.translatable("seal.effect").withStyle(ChatFormatting.YELLOW));
        for (int i = 1; i <= 7; i++) tip.add(Component.translatable("seal.effect." + i).withStyle(ChatFormatting.GRAY));
        tip.add(Component.empty());
        tip.add(Component.translatable("seal.main").withStyle(ChatFormatting.GOLD));
        tip.add(Component.empty());
        tip.add(Component.translatable("seal.quote").withStyle(ChatFormatting.ITALIC, ChatFormatting.DARK_GRAY));
        tip.add(Component.translatable("seal.ritual").withStyle(ChatFormatting.DARK_PURPLE));
    }
}
