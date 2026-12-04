package com.example.discg;

import java.io.IOException;
import java.net.URI;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

public final class DiscGCommands {
	private static final String RECIPE_HINT = "Receita do Custom Disc: disco vanilla no meio, 4 diamantes, 1 bloco de ouro, 2 fragmentos de ametista e 1 bloco musical.";

	private DiscGCommands() {
	}

	static void register(RegisterCommandsEvent event) {
		CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
		d.register(Commands.literal("discg")
			.executes(c -> help(c.getSource()))
			.then(Commands.literal("add")
				.then(Commands.argument("url", StringArgumentType.greedyString())
					.executes(c -> add(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "url")))))
			.then(Commands.literal("info").executes(c -> info(c.getSource().getPlayerOrException())))
			.then(Commands.literal("clear").executes(c -> clear(c.getSource().getPlayerOrException())))
			.then(Commands.literal("remove").executes(c -> remove(c.getSource().getPlayerOrException())))
			.then(Commands.literal("stop").executes(c -> stop(c.getSource().getPlayerOrException())))
			.then(Commands.literal("help").executes(c -> help(c.getSource())))
			.then(Commands.literal("give")
				.requires(s -> s.hasPermission(2))
				.executes(c -> giveSelf(c, "custom"))
				.then(Commands.argument("jogador", EntityArgument.players())
					.executes(c -> give(c.getSource(), EntityArgument.getPlayers(c, "jogador"), "custom"))
					.then(Commands.argument("tipo", StringArgumentType.word())
						.suggests((c, b) -> SharedSuggestionProvider.suggest(List.of("custom", "music"), b))
						.executes(c -> give(c.getSource(), EntityArgument.getPlayers(c, "jogador"),
							StringArgumentType.getString(c, "tipo"))))))
			.then(Commands.literal("debug")
				.requires(s -> s.hasPermission(2))
				.executes(c -> debug(c.getSource())))
			.then(Commands.literal("admin")
				.requires(s -> s.hasPermission(2))
				.then(Commands.literal("music")
					.then(Commands.literal("on").executes(c -> setMusic(c.getSource(), true)))
					.then(Commands.literal("off").executes(c -> setMusic(c.getSource(), false)))
					.then(Commands.literal("status").executes(c -> musicStatus(c.getSource()))))));
	}

	private static MutableComponent msg(String text, ChatFormatting color) {
		return Component.literal(text).withStyle(color);
	}

	// ------------------------------------------------------------ add / configurar

	private static boolean mayAddMusic(ServerPlayer player) {
		return player.hasPermissions(2) || DiscGSettings.musicEnabled(player.server);
	}

	static boolean isYouTube(String url) {
		try {
			URI uri = URI.create(url.strip());
			String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
			return "https".equalsIgnoreCase(uri.getScheme())
				&& (host.equals("youtu.be") || host.equals("youtube.com") || host.endsWith(".youtube.com"));
		} catch (Exception e) {
			return false;
		}
	}

	static boolean isHttpUrl(String url) {
		try {
			URI uri = URI.create(url.strip());
			String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
			return (scheme.equals("http") || scheme.equals("https")) && uri.getHost() != null && !uri.getHost().isBlank();
		} catch (Exception e) {
			return false;
		}
	}

	private static int add(ServerPlayer player, String url) {
		ItemStack held = player.getMainHandItem();
		DiscG.LOGGER.info("DiscG: {} usou /discg add {} segurando {}", player.getGameProfile().getName(), url,
			held.isEmpty() ? "nada" : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(held.getItem()));
		if (DiscGData.isMusicDisc(held)) {
			player.sendSystemMessage(msg("Esse é um Custom Music Disc: clique com o botão direito com ele na mão para colocar um link direto de áudio. O /discg add é só para o Custom Disc.", ChatFormatting.YELLOW));
			return 0;
		}
		if (!DiscGData.isCustomDisc(held)) {
			if (!held.isEmpty() && held.has(DataComponents.JUKEBOX_PLAYABLE)) {
				player.sendSystemMessage(msg("Discos vanilla não podem ser personalizados. Use um Custom Disc. " + RECIPE_HINT, ChatFormatting.RED));
			} else {
				player.sendSystemMessage(msg("Segure um Custom Disc na mão principal. " + RECIPE_HINT, ChatFormatting.RED));
			}
			return 0;
		}
		if (!mayAddMusic(player)) {
			player.sendSystemMessage(msg("DiscG: o admin desativou novos discos para quem não é OP.", ChatFormatting.RED));
			return 0;
		}
		boolean spotify = DiscGSpotify.isSpotify(url);
		if (spotify && !DiscGSpotify.looksLikeTrack(url)) {
			player.sendSystemMessage(msg("Do Spotify só dá para usar link de música (open.spotify.com/track/...), não playlist, álbum ou artista.", ChatFormatting.RED));
			return 0;
		}
		if (!spotify && !isYouTube(url)) {
			player.sendSystemMessage(msg("Use um link HTTPS do YouTube (youtube.com / youtu.be) ou de uma música do Spotify.", ChatFormatting.RED));
			return 0;
		}
		UUID id = UUID.randomUUID();
		ItemStack updated = held.copy();
		DiscGData.write(updated, id, url.strip(), "", "", spotify ? "spotify" : "youtube");
		player.setItemInHand(InteractionHand.MAIN_HAND, updated);
		player.sendSystemMessage(msg(spotify
			? "DiscG: procurando essa música do Spotify no YouTube e baixando…"
			: "DiscG: baixando a música… (a primeira vez pode demorar)", ChatFormatting.LIGHT_PURPLE));
		DiscGDownloads.start(player.server, player, id, url.strip());
		return 1;
	}

	/** Pacote da tela do Custom Music Disc. */
	static void configureMusicDisc(ServerPlayer player, DiscGNet.Configure data) {
		InteractionHand hand = data.mainHand() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
		ItemStack held = player.getItemInHand(hand);
		DiscG.LOGGER.info("DiscG: {} configurou um Custom Music Disc com {}", player.getGameProfile().getName(), data.url());
		if (!DiscGData.isMusicDisc(held)) {
			player.sendSystemMessage(msg("Segure o Custom Music Disc para salvar a configuração.", ChatFormatting.RED));
			return;
		}
		if (!mayAddMusic(player)) {
			player.sendSystemMessage(msg("DiscG: o admin desativou novos discos para quem não é OP.", ChatFormatting.RED));
			return;
		}
		String url = data.url().strip();
		if (!isHttpUrl(url) && !DiscGSpotify.isSpotify(url)) {
			player.sendSystemMessage(msg("O link do áudio precisa começar com http:// ou https://", ChatFormatting.RED));
			return;
		}
		UUID id = UUID.randomUUID();
		ItemStack updated = held.copy();
		DiscGData.write(updated, id, url, data.title(), data.artist(), "url");
		player.setItemInHand(hand, updated);
		player.sendSystemMessage(msg("DiscG: processando o áudio…", ChatFormatting.LIGHT_PURPLE));
		DiscGDownloads.start(player.server, player, id, url);
	}

	// ------------------------------------------------------------ info / clear / remove

	private static ItemStack heldDisc(ServerPlayer player) {
		ItemStack main = player.getMainHandItem();
		if (DiscGData.isDiscG(main)) {
			return main;
		}
		player.sendSystemMessage(msg("Segure um Custom Disc ou Custom Music Disc na mão principal.", ChatFormatting.RED));
		return null;
	}

	private static int info(ServerPlayer player) {
		ItemStack disc = heldDisc(player);
		if (disc == null) {
			return 0;
		}
		player.sendSystemMessage(msg("— " + disc.getHoverName().getString() + " —", ChatFormatting.LIGHT_PURPLE));
		UUID id = DiscGData.id(disc);
		if (id == null) {
			player.sendSystemMessage(msg(DiscGData.isCustomDisc(disc)
				? "Sem música. Use /discg add <link do YouTube>."
				: "Sem música. Clique com o botão direito para configurar.", ChatFormatting.GRAY));
			return 1;
		}
		String title = DiscGData.get(disc, DiscGData.TITLE);
		if (title.isBlank()) {
			title = DiscGDownloads.storedTitle(player.server, id);
			if (!title.isBlank()) {
				DiscGDownloads.fillTitle(disc, id, title);
			}
		}
		String artist = DiscGData.get(disc, DiscGData.ARTIST);
		player.sendSystemMessage(msg("Título: " + (title.isBlank() ? "(desconhecido)" : title), ChatFormatting.AQUA));
		if (!artist.isBlank()) {
			player.sendSystemMessage(msg("Artista: " + artist, ChatFormatting.AQUA));
		}
		player.sendSystemMessage(msg("URL: " + DiscGData.get(disc, DiscGData.URL), ChatFormatting.GRAY));
		String status;
		if (DiscGDownloads.isRunning(id)) {
			status = "baixando…";
		} else if (DiscGDownloads.audioFile(player.server, id) != null) {
			status = "pronto";
		} else {
			status = "áudio não encontrado no servidor (use /discg add de novo)";
		}
		player.sendSystemMessage(msg("Status: " + status, ChatFormatting.GRAY));
		return 1;
	}

	/** Limpa a música, mas o item continua sendo Custom Disc / Custom Music Disc (nome da bigorna mantido). */
	private static int clear(ServerPlayer player) {
		ItemStack disc = heldDisc(player);
		if (disc == null) {
			return 0;
		}
		if (!DiscGData.hasMusic(disc)) {
			player.sendSystemMessage(msg("Esse disco já está sem música.", ChatFormatting.GRAY));
			return 0;
		}
		ItemStack updated = disc.copy();
		DiscGData.clear(updated);
		player.setItemInHand(InteractionHand.MAIN_HAND, updated);
		player.sendSystemMessage(msg("Música removida. O disco continua sendo um " + updated.getHoverName().getString() + ".", ChatFormatting.GREEN));
		return 1;
	}

	/** Desfaz o disco: vira um disco vanilla de novo (comportamento da 1.1.5, agora mantendo o nome da bigorna). */
	private static int remove(ServerPlayer player) {
		ItemStack disc = heldDisc(player);
		if (disc == null) {
			return 0;
		}
		Item vanilla = DiscGData.isMusicDisc(disc) ? Items.MUSIC_DISC_11 : Items.MUSIC_DISC_13;
		ItemStack result = new ItemStack(vanilla);
		Component customName = disc.get(DataComponents.CUSTOM_NAME);
		if (customName != null) {
			result.set(DataComponents.CUSTOM_NAME, customName);
		}
		player.setItemInHand(InteractionHand.MAIN_HAND, result);
		player.sendSystemMessage(msg("Disco DiscG desfeito: virou " + result.getHoverName().getString()
			+ ". Para só apagar a música, use /discg clear.", ChatFormatting.GREEN));
		return 1;
	}

	private static int stop(ServerPlayer player) {
		DiscGServerAudio.stopFor(player);
		player.sendSystemMessage(msg("DiscG: áudio parado para você.", ChatFormatting.GRAY));
		return 1;
	}

	private static int help(CommandSourceStack source) {
		source.sendSystemMessage(msg("DiscG: /discg add <link do YouTube ou do Spotify>, info, clear, remove, stop, help", ChatFormatting.LIGHT_PURPLE));
		source.sendSystemMessage(msg("Spotify: o DiscG lê o nome da música e baixa a mesma do YouTube (o Spotify não permite baixar).", ChatFormatting.GRAY));
		source.sendSystemMessage(msg("Custom Disc = YouTube (/discg add). Custom Music Disc = link direto (botão direito com o disco).", ChatFormatting.GRAY));
		source.sendSystemMessage(msg(RECIPE_HINT, ChatFormatting.GRAY));
		source.sendSystemMessage(msg("Custom Music Disc: disco vanilla no meio, 4 esmeraldas, 1 bloco de ouro, 2 fragmentos de eco e 1 jukebox.", ChatFormatting.GRAY));
		if (source.hasPermission(2)) {
			source.sendSystemMessage(msg("Se o YouTube recusar (\"not a bot\"), coloque um cookies.txt do YouTube em <mundo>/discg/cookies.txt.", ChatFormatting.GOLD));
			source.sendSystemMessage(msg("Admin: /discg give [jogador] [custom|music], /discg admin music <on|off|status>, /discg debug", ChatFormatting.GOLD));
		}
		return 1;
	}

	// ------------------------------------------------------------ give

	private static int giveSelf(CommandContext<CommandSourceStack> c, String type) throws CommandSyntaxException {
		ServerPlayer self = c.getSource().getPlayer();
		if (self == null) {
			c.getSource().sendFailure(Component.literal("No console, informe o jogador: /discg give <jogador> [custom|music]"));
			return 0;
		}
		return give(c.getSource(), List.of(self), type);
	}

	private static int give(CommandSourceStack source, Collection<ServerPlayer> targets, String type) {
		Item item;
		switch (type.toLowerCase(Locale.ROOT)) {
			case "custom" -> item = DiscG.CUSTOM_DISC.get();
			case "music" -> item = DiscG.CUSTOM_MUSIC_DISC.get();
			default -> {
				source.sendFailure(Component.literal("Tipo inválido: use custom ou music."));
				return 0;
			}
		}
		for (ServerPlayer p : targets) {
			ItemStack stack = new ItemStack(item);
			if (!p.getInventory().add(stack)) {
				p.drop(stack, false);
			}
		}
		String name = new ItemStack(item).getHoverName().getString();
		int count = targets.size();
		source.sendSuccess(() -> Component.literal("DiscG: " + name + " entregue para " + count + " jogador(es)."), true);
		return count;
	}

	// ------------------------------------------------------------ debug

	private static int debug(CommandSourceStack source) {
		MinecraftServer server = source.getServer();
		source.sendSystemMessage(msg("— DiscG debug —", ChatFormatting.LIGHT_PURPLE));
		source.sendSystemMessage(msg("Novos discos para não-OP: " + (DiscGSettings.musicEnabled(server) ? "liberados" : "bloqueados"), ChatFormatting.GRAY));
		source.sendSystemMessage(msg("Ferramentas: " + DiscGTools.status(DiscGSettings.dataDir(server).resolve("tools")), ChatFormatting.GRAY));
		source.sendSystemMessage(msg("Pasta de áudio: " + DiscGSettings.dataDir(server).toAbsolutePath(), ChatFormatting.GRAY));
		source.sendSystemMessage(msg("cookies.txt do YouTube: " + (java.nio.file.Files.isRegularFile(DiscGDownloads.cookiesFile(server))
			? "encontrado" : "não existe (" + DiscGDownloads.cookiesFile(server).toAbsolutePath() + ")"), ChatFormatting.GRAY));
		source.sendSystemMessage(msg("Sophisticated (upgrade de jukebox): "
			+ (com.example.discg.DiscG.sophisticatedActive ? "integração ativa" : "não instalado"), ChatFormatting.GRAY));
		List<String> sessions = DiscGServerAudio.describeSessions();
		source.sendSystemMessage(msg("Tocando agora: " + (sessions.isEmpty() ? "nada" : sessions.size()), ChatFormatting.GRAY));
		for (String line : sessions) {
			source.sendSystemMessage(msg(" • " + line, ChatFormatting.DARK_GRAY));
		}
		ServerPlayer player = source.getPlayer();
		if (player != null && DiscGData.isDiscG(player.getMainHandItem())) {
			UUID id = DiscGData.id(player.getMainHandItem());
			source.sendSystemMessage(msg("Disco na mão: " + (id == null ? "sem música"
				: id + " → " + (DiscGDownloads.isRunning(id) ? "baixando"
					: DiscGDownloads.audioFile(server, id) != null ? "arquivo ok" : "ARQUIVO FALTANDO")), ChatFormatting.GRAY));
		}
		source.sendSystemMessage(msg("Detalhes de cada passo ficam no latest.log (linhas \"DiscG:\").", ChatFormatting.DARK_GRAY));
		return 1;
	}

	// ------------------------------------------------------------ admin

	private static int setMusic(CommandSourceStack source, boolean enabled) {
		MinecraftServer server = source.getServer();
		try {
			DiscGSettings.setMusicEnabled(server, enabled);
		} catch (IOException e) {
			DiscG.LOGGER.error("DiscG: falha ao salvar configuração", e);
			source.sendFailure(Component.literal("DiscG: falha ao salvar a configuração."));
			return 0;
		}
		source.sendSuccess(() -> msg("DiscG: novos discos " + (enabled ? "liberados para todos." : "bloqueados para quem não é OP."),
			ChatFormatting.GREEN), true);
		return 1;
	}

	private static int musicStatus(CommandSourceStack source) {
		boolean enabled = DiscGSettings.musicEnabled(source.getServer());
		source.sendSuccess(() -> Component.literal("DiscG: /discg add está "
			+ (enabled ? "ligado para todos." : "desligado para quem não é OP.")), false);
		return 1;
	}
}
