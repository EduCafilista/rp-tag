package com.example.discg;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Download no servidor com yt-dlp (serve para YouTube e para links diretos de áudio).
 * O resultado é <mundo>/discg/<id>.ogg (Vorbis, ~10x menor que o WAV da 1.1.5).
 * Discos antigos com <id>.wav continuam tocando.
 */
public final class DiscGDownloads {
	private static final ExecutorService POOL = Executors.newCachedThreadPool(r -> {
		Thread t = new Thread(r, "DiscG-Download");
		t.setDaemon(true);
		return t;
	});
	private static final Set<UUID> RUNNING = ConcurrentHashMap.newKeySet();

	private DiscGDownloads() {
	}

	public static Path oggFile(MinecraftServer server, UUID id) {
		return DiscGSettings.dataDir(server).resolve(id + ".ogg");
	}

	public static Path wavFile(MinecraftServer server, UUID id) {
		return DiscGSettings.dataDir(server).resolve(id + ".wav");
	}

	public static Path titleFile(MinecraftServer server, UUID id) {
		return DiscGSettings.dataDir(server).resolve(id + ".title.txt");
	}

	/** Arquivo pronto para tocar (OGG novo ou WAV da 1.1.5), ou null. */
	public static Path audioFile(MinecraftServer server, UUID id) {
		Path ogg = oggFile(server, id);
		if (Files.isRegularFile(ogg)) {
			return ogg;
		}
		Path wav = wavFile(server, id);
		return Files.isRegularFile(wav) ? wav : null;
	}

	/** <mundo>/discg/cookies.txt (formato Netscape, exportado do navegador). */
	public static Path cookiesFile(MinecraftServer server) {
		return DiscGSettings.dataDir(server).resolve("cookies.txt");
	}

	/**
	 * Só as linhas de cookies do YouTube/Google, no formato Netscape (7 campos separados por TAB).
	 * Assim um cookies.txt exportado com "todos os sites" ou com linhas quebradas não derruba o yt-dlp.
	 */
	static List<String> youtubeCookieLines(Path file) throws IOException {
		List<String> kept = new ArrayList<>();
		for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
			String line = raw.replace("\r", "");
			if (line.isBlank() || (line.startsWith("#") && !line.startsWith("#HttpOnly_"))) {
				continue;
			}
			String[] f = line.split("\t", -1);
			if (f.length != 7) {
				continue;
			}
			String domain = f[0].toLowerCase(java.util.Locale.ROOT).replace("#httponly_", "");
			boolean wanted = domain.endsWith("youtube.com") || domain.endsWith("google.com") || domain.endsWith("youtu.be");
			if (wanted && f[4].matches("-?\\d+")) {
				kept.add(line);
			}
		}
		return kept;
	}

	/** Traduz os erros mais comuns do yt-dlp para uma mensagem que o jogador entende. */
	static String explain(String log, int exit, boolean hasCookies) {
		String l = log.toLowerCase(java.util.Locale.ROOT);
		if (l.contains("invalid netscape format cookies")) {
			return "o cookies.txt está num formato inválido; exporte de novo só os cookies do YouTube";
		}
		if (l.contains("confirm you") && l.contains("not a bot")) {
			return hasCookies
				? "o YouTube bloqueou o servidor mesmo com cookies.txt (cookies vencidos? exporte de novo)"
				: "o YouTube bloqueou o servidor (pede login). Um admin precisa colocar um cookies.txt; veja /discg help. Ou use um Custom Music Disc com link direto";
		}
		if (l.contains("private video")) {
			return "o vídeo é privado";
		}
		if (l.contains("video unavailable") || l.contains("this video is not available")) {
			return "vídeo indisponível (removido ou bloqueado no país do servidor)";
		}
		if (l.contains("sign in to confirm your age") || l.contains("age-restricted")) {
			return "vídeo com restrição de idade (precisa de cookies.txt)";
		}
		if (l.contains("unsupported url")) {
			return "esse link não é suportado; use YouTube ou um link direto de áudio";
		}
		if (l.contains("http error 403")) {
			return "o site recusou o download (HTTP 403)";
		}
		return "yt-dlp saiu com código " + exit;
	}

	public static boolean isRunning(UUID id) {
		return RUNNING.contains(id);
	}

	/** Título descoberto pelo yt-dlp (arquivo .title.txt), ou "". */
	public static String storedTitle(MinecraftServer server, UUID id) {
		try {
			Path file = titleFile(server, id);
			if (Files.isRegularFile(file)) {
				return Files.readString(file, StandardCharsets.UTF_8).strip();
			}
		} catch (IOException ignored) {
		}
		return "";
	}

	public static void start(MinecraftServer server, ServerPlayer requester, UUID id, String url) {
		RUNNING.add(id);
		UUID playerId = requester.getUUID();
		DiscG.LOGGER.info("DiscG: {} pediu a música {} (disco {})", requester.getGameProfile().getName(), url, id);
		POOL.submit(() -> run(server, playerId, id, url));
	}

	private static void run(MinecraftServer server, UUID playerId, UUID id, String url) {
		boolean ok = false;
		String reason = "";
		Path cookieCopy = null;
		try {
			Path dir = DiscGSettings.dataDir(server);
			Files.createDirectories(dir);
			DiscGTools.Tools tools = DiscGTools.ensure(dir.resolve("tools"));
			Path titleFile = titleFile(server, id);
			Files.deleteIfExists(titleFile);

			// Spotify: não dá para baixar de lá (DRM). Lê nome/artista e busca a mesma música no YouTube.
			String target = url;
			String spotifyTitle = null;
			if (DiscGSpotify.isSpotify(url)) {
				DiscGSpotify.Track track = DiscGSpotify.resolve(url);
				target = track.searchQuery();
				spotifyTitle = track.display();
			}

			List<String> cmd = new ArrayList<>(List.of(
				tools.ytDlp().toString(),
				"--no-playlist",
				"--no-progress",
				"--no-mtime",
				"-f", "bestaudio/best",
				"--extract-audio",
				"--audio-format", "vorbis",
				"--audio-quality", "5",
				"--postprocessor-args", "ExtractAudio:-ar 44100 -ac 2",
				"--ffmpeg-location", tools.ffmpeg().toString(),
				"--js-runtimes", "deno:" + tools.deno(),
				"--print-to-file", "after_move:%(title)s", titleFile.toString(),
				"--output", dir.resolve(id + ".%(ext)s").toString(),
				"--", target));

			// Cookies do YouTube (servidor em datacenter costuma receber "Sign in to confirm you're not a bot").
			// Usa uma cópia por download, porque o yt-dlp regrava o arquivo ao terminar.
			Path cookies = cookiesFile(server);
			if (Files.isRegularFile(cookies)) {
				List<String> kept = youtubeCookieLines(cookies);
				if (kept.isEmpty()) {
					DiscG.LOGGER.warn("DiscG: {} não tem nenhum cookie do YouTube válido; baixando sem cookies", cookies.getFileName());
				} else {
					cookieCopy = dir.resolve("cookies-" + id + ".tmp");
					List<String> out = new ArrayList<>();
					out.add("# Netscape HTTP Cookie File");
					out.addAll(kept);
					Files.write(cookieCopy, out, StandardCharsets.UTF_8);
					cmd.addAll(cmd.size() - 2, List.of("--cookies", cookieCopy.toString()));
				}
			}

			Process process = new ProcessBuilder(cmd).redirectErrorStream(true).start();
			StringBuilder log = new StringBuilder();
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
				String line;
				while ((line = reader.readLine()) != null) {
					if (log.length() + line.length() > 6000) {
						log.delete(0, Math.min(log.length(), log.length() + line.length() - 6000));
					}
					log.append(line).append('\n');
				}
			}
			int exit = process.waitFor();
			ok = exit == 0 && Files.isRegularFile(oggFile(server, id));
			if (ok && spotifyTitle != null) {
				Files.writeString(titleFile, spotifyTitle, StandardCharsets.UTF_8); // nome do Spotify, não o do vídeo
			}
			if (exit == 0 && !ok) {
				DiscG.LOGGER.warn("DiscG: yt-dlp terminou sem erro mas {} não foi criado. Saída:\n{}", oggFile(server, id).getFileName(), log);
			}
			if (!ok) {
				reason = explain(log.toString(), exit, Files.isRegularFile(cookiesFile(server)));
				DiscG.LOGGER.warn("DiscG: yt-dlp falhou (exit {}) para {}:\n{}", exit, url, log);
			}
		} catch (Exception e) {
			reason = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
			DiscG.LOGGER.error("DiscG: não foi possível preparar o download de {}", url, e);
		} finally {
			if (cookieCopy != null) {
				try {
					Files.deleteIfExists(cookieCopy);
				} catch (IOException ignored) {
				}
			}
		}

		boolean success = ok;
		String why = reason;
		server.execute(() -> finish(server, playerId, id, success, why));
	}

	private static void finish(MinecraftServer server, UUID playerId, UUID id, boolean ok, String reason) {
		RUNNING.remove(id);
		String title = ok ? storedTitle(server, id) : "";
		if (ok) {
			long kb = 0;
			try {
				kb = Files.size(oggFile(server, id)) / 1024;
			} catch (IOException ignored) {
			}
			DiscG.LOGGER.info("DiscG: áudio pronto para o disco {} ({} KB) \"{}\"", id, kb, title);
		}
		if (ok) {
			fillTitleInInventories(server, id, title);
		}
		ServerPlayer player = server.getPlayerList().getPlayer(playerId);
		if (player != null) {
			if (ok) {
				player.sendSystemMessage(Component.literal("DiscG: áudio pronto!"
					+ (title.isEmpty() ? "" : " ♪ " + title)).withStyle(ChatFormatting.GREEN));
			} else {
				player.sendSystemMessage(Component.literal("DiscG: falha ao baixar a música ("
					+ reason + "). Confira o log do servidor.").withStyle(ChatFormatting.RED));
			}
		}
		if (ok) {
			DiscGServerAudio.audioReady(server, id);
		}
	}

	/** Coloca o título nos discos com esse ID que estão com jogadores online (se ainda não tiverem título). */
	static void fillTitleInInventories(MinecraftServer server, UUID id, String title) {
		if (title.isEmpty()) {
			return;
		}
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			Inventory inv = p.getInventory();
			for (int i = 0; i < inv.getContainerSize(); i++) {
				fillTitle(inv.getItem(i), id, title);
			}
			fillTitle(p.containerMenu.getCarried(), id, title);
		}
	}

	static void fillTitle(ItemStack stack, UUID id, String title) {
		if (id.equals(DiscGData.id(stack)) && DiscGData.get(stack, DiscGData.TITLE).isBlank()) {
			DiscGData.edit(stack, tag -> tag.putString(DiscGData.TITLE, title));
		}
	}
}
