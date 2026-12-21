package dev.rptag;

import java.util.List;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

/**
 * (5.78.41) O PERGAMINHO DO ALUNO — substitui o tablet.
 *
 * <p>Pedido do dono: <i>"vamos fazer um pergaminho, aonde vai ser contado a história da pessoa,
 * mostrando a skin do lado também... com uma maneira das pessoas se conhecerem"</i>.
 *
 * <ul>
 *   <li>clique direito no ar: abre o pergaminho de <b>quem é o dono do item</b> (o seu, para
 *       escrever; o de outra pessoa, se você estiver com o dela, só para ler);</li>
 *   <li>clique direito <b>em outro jogador</b>: abre o pergaminho dele (só leitura);</li>
 *   <li>dentro do pergaminho tem o <b>Mural dos alunos</b> com todos os pergaminhos selados.</li>
 * </ul>
 *
 * <p>O item é só a chave: o texto fica no mundo ({@link RPWorldData}).
 */
public final class PergaminhoItem extends Item {

    public static final String TAG_DONO = "PergaminhoDono";
    public static final String TAG_NOME = "PergaminhoNome";

    public PergaminhoItem(Properties properties) {
        super(properties);
    }

    public static UUID dono(ItemStack stack) {
        CustomData dados = stack.get(DataComponents.CUSTOM_DATA);
        if (dados == null) {
            return null;
        }
        CompoundTag tag = dados.copyTag();
        return tag.hasUUID(TAG_DONO) ? tag.getUUID(TAG_DONO) : null;
    }

    public static String donoNome(ItemStack stack) {
        CustomData dados = stack.get(DataComponents.CUSTOM_DATA);
        return dados == null ? "" : dados.copyTag().getString(TAG_NOME);
    }

    public static void batizar(ItemStack stack, UUID id, String nome) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.putUUID(TAG_DONO, id);
            tag.putString(TAG_NOME, nome == null ? "" : nome);
        });
    }

    public static boolean ehDo(ItemStack stack, UUID id) {
        UUID dono = dono(stack);
        return dono != null && dono.equals(id);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer) {
            PergaminhoService.open(serverPlayer, stack);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** clique direito em outro jogador: lê o pergaminho dele. */
    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target,
            InteractionHand hand) {
        if (!(target instanceof Player alvo) || alvo == player) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer viewer) {
            PergaminhoService.abrirDeOutro(viewer, alvo.getUUID(), alvo.getGameProfile().getName());
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip,
            TooltipFlag flag) {
        String nome = donoNome(stack);
        if (dono(stack) == null) {
            tooltip.add(Component.literal("Pergaminho em branco").withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.literal("Pergaminho de " + (nome.isEmpty() ? "alguém" : nome))
                    .withStyle(ChatFormatting.GOLD));
        }
        tooltip.add(Component.literal("Clique direito: abrir").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Clique num jogador: ler o pergaminho dele").withStyle(ChatFormatting.GRAY));
    }
}
