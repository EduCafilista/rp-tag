package dev.rptag.ceu;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** (5.78.42) o que cai do céu na Chuva de Estrelas: item de lore/ritual, brilha no inventário. */
public final class FragmentoEstrelaItem extends Item {
    public FragmentoEstrelaItem(Properties p) {
        super(p);
    }

    @Override public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal("Caiu do céu numa Chuva de Estrelas.").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }
}
