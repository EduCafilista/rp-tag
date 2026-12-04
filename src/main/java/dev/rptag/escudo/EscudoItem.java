package dev.rptag.escudo;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** (5.78.25) Escudo Carmesim: defesa em área (botão direito) e Cúpula (agachar + botão direito). */
public class EscudoItem extends ShieldItem {
    public EscudoItem(Properties p) { super(p); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack st = player.getItemInHand(hand);
        // Agachado + cúpula pronta = cria a cúpula. Se ela não estiver pronta, defende normalmente.
        // (o cliente prevê pelo estado do HUD; o servidor decide pelo estado real — mesma regra dos dois lados)
        if (player.isShiftKeyDown()) {
            boolean pronta = level.isClientSide ? EscudoEstado.cupulaPronta() : EscudoLogic.cupulaPronta(player);
            if (pronta) {
                if (!level.isClientSide && player instanceof ServerPlayer sp) EscudoLogic.ativarCupula(sp);
                return InteractionResultHolder.sidedSuccess(st, level.isClientSide);
            }
        }
        return super.use(level, player, hand);
    }

    @Override
    public void appendHoverText(ItemStack st, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("item.rptag.escudo_carmesim.tip1").withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("item.rptag.escudo_carmesim.tip2").withStyle(ChatFormatting.RED));
    }

    @Override
    public boolean isValidRepairItem(ItemStack a, ItemStack b) { return false; }
}
