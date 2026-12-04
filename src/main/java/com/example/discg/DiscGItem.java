package com.example.discg;

import java.util.List;
import java.util.function.BiConsumer;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public final class DiscGItem extends Item {
	public enum Kind { YOUTUBE, DIRECT_URL }

	/** Preenchido pelo lado cliente (abre a tela de configuração). No servidor dedicado fica vazio. */
	public static volatile BiConsumer<ItemStack, InteractionHand> openConfigScreen = (stack, hand) -> { };

	private final Kind kind;

	public DiscGItem(Properties properties, Kind kind) {
		super(properties);
		this.kind = kind;
	}

	public Kind kind() {
		return kind;
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (kind != Kind.DIRECT_URL) {
			return super.use(level, player, hand);
		}
		if (level.isClientSide()) {
			openConfigScreen.accept(stack, hand);
		}
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
		super.appendHoverText(stack, context, lines, flag);
		if (!DiscGData.hasMusic(stack)) {
			lines.add(Component.literal(kind == Kind.YOUTUBE
					? "Sem música. Segure e use /discg add <link do YouTube>"
					: "Sem música. Clique com o botão direito para configurar")
				.withStyle(ChatFormatting.GRAY));
			return;
		}
		String title = DiscGData.get(stack, DiscGData.TITLE);
		String artist = DiscGData.get(stack, DiscGData.ARTIST);
		if (!title.isBlank()) {
			lines.add(Component.literal("♪ " + title).withStyle(ChatFormatting.AQUA));
		} else {
			lines.add(Component.literal("♪ Música personalizada").withStyle(ChatFormatting.AQUA));
		}
		if (!artist.isBlank()) {
			lines.add(Component.literal(artist).withStyle(ChatFormatting.GRAY));
		}
		if (flag.isAdvanced()) {
			lines.add(Component.literal(DiscGData.get(stack, DiscGData.URL)).withStyle(ChatFormatting.DARK_GRAY));
		}
	}
}
