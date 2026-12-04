package com.example.discg;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Lado servidor da reprodução.
 *
 * Cada reprodução é uma SESSÃO com ID próprio. Ela pode estar presa a:
 *  - uma jukebox (ANCHOR_JUKEBOX);
 *  - um bloco do Sophisticated Storage/Backpacks com upgrade de jukebox (ANCHOR_BLOCK);
 *  - uma entidade, ex.: jogador com a mochila nas costas (ANCHOR_ENTITY).
 * Todo tick o servidor confere se a origem ainda existe e ainda toca aquele disco; se não,
 * manda parar a sessão para TODOS os jogadores.
 */
public final class DiscGServerAudio {
	/** Alcance em que os jogadores recebem a faixa (igual ao das jukeboxes vanilla). */
	public static final double RANGE = 64.0;
	private static final int CHUNKS_PER_TICK = 2;

	/** Preenchido pela integração com o Sophisticated: "o upgrade desse storage ainda está tocando?". */
	public interface StorageCheck {
		boolean stillPlaying(ServerLevel level, UUID storageUuid, Vec3 at);
	}

	public static volatile StorageCheck storageStillPlaying = (level, uuid, at) -> false;

	static final class Session {
		final UUID id = UUID.randomUUID();
		final Object key;
		final int anchor;
		final UUID discId;
		final ServerLevel level;
		final BlockPos pos;
		final int entityId;
		final UUID storageUuid;
		final Path file;
		final int format;
		final String title;
		final Set<UUID> listeners = new HashSet<>();
		InputStream in;
		long size;
		long sent;
		int index;
		boolean begun;
		boolean done;

		Session(Object key, int anchor, UUID discId, ServerLevel level, BlockPos pos, int entityId, UUID storageUuid,
			Path file, int format, String title) {
			this.key = key;
			this.anchor = anchor;
			this.discId = discId;
			this.level = level;
			this.pos = pos;
			this.entityId = entityId;
			this.storageUuid = storageUuid;
			this.file = file;
			this.format = format;
			this.title = title;
		}

		String where() {
			return switch (anchor) {
				case DiscGNet.ANCHOR_JUKEBOX -> "jukebox " + pos.toShortString();
				case DiscGNet.ANCHOR_BLOCK -> "storage (bloco) " + pos.toShortString();
				default -> "storage (entidade #" + entityId + ")";
			} + " em " + level.dimension().location();
		}
	}

	private record Key(ResourceKey<Level> dimension, BlockPos pos) {
	}

	private record StorageKey(UUID storageUuid) {
	}

	/** Só acessado na thread do servidor. */
	private static final Map<Object, Session> SESSIONS = new HashMap<>();
	/** Jukeboxes para reavaliar no fim do tick (depois da interação/quebra/funil já ter acontecido). */
	private static final Map<Key, ServerLevel> PENDING = new HashMap<>();
	/** Jukeboxes com disco cujo áudio ainda está sendo baixado. */
	private static final Map<Key, UUID> WAITING = new HashMap<>();

	private DiscGServerAudio() {
	}

	private static Key key(ServerLevel level, BlockPos pos) {
		return new Key(level.dimension(), pos.immutable());
	}

	// ---------------------------------------------------------------- eventos

	public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
		if (!(event.getLevel() instanceof ServerLevel level)) {
			return;
		}
		BlockPos pos = event.getPos().immutable();
		if (!(level.getBlockEntity(pos) instanceof JukeboxBlockEntity)) {
			return;
		}
		// Reavalia no fim do tick, depois da interação vanilla (o disco já entrou ou saiu da jukebox).
		schedule(level, pos);
	}

	public static void onBlockBreak(BlockEvent.BreakEvent event) {
		if (event.getLevel() instanceof ServerLevel level) {
			BlockPos pos = event.getPos().immutable();
			if (SESSIONS.containsKey(key(level, pos)) || WAITING.containsKey(key(level, pos))) {
				schedule(level, pos);
			}
		}
	}

	/** A jukebox chama updateNeighborsAt quando o disco entra ou sai (também por funil). */
	public static void onNeighborNotify(BlockEvent.NeighborNotifyEvent event) {
		if (event.getLevel() instanceof ServerLevel level && event.getState().is(Blocks.JUKEBOX)) {
			schedule(level, event.getPos());
		}
	}

	private static void schedule(ServerLevel level, BlockPos pos) {
		PENDING.put(key(level, pos), level);
	}

	public static void onServerTick(ServerTickEvent.Post event) {
		if (!PENDING.isEmpty()) {
			List<Map.Entry<Key, ServerLevel>> todo = new ArrayList<>(PENDING.entrySet());
			PENDING.clear();
			for (Map.Entry<Key, ServerLevel> e : todo) {
				refresh(e.getValue(), e.getKey().pos());
			}
		}
		if (SESSIONS.isEmpty()) {
			return;
		}
		List<Session> invalid = new ArrayList<>();
		for (Session s : SESSIONS.values()) {
			String why = whyInvalid(s);
			if (why != null) {
				DiscG.LOGGER.info("DiscG: parando {} ({})", s.where(), why);
				invalid.add(s);
				continue;
			}
			try {
				pump(s);
			} catch (IOException e) {
				DiscG.LOGGER.error("DiscG: erro ao enviar áudio {}", s.file, e);
				invalid.add(s);
			}
		}
		for (Session s : invalid) {
			stop(s);
		}
	}

	public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
		UUID id = event.getEntity().getUUID();
		for (Session s : SESSIONS.values()) {
			s.listeners.remove(id);
		}
	}

	public static void onServerStopping(ServerStoppingEvent event) {
		for (Session s : new ArrayList<>(SESSIONS.values())) {
			stop(s);
		}
		SESSIONS.clear();
		WAITING.clear();
		PENDING.clear();
	}

	// ---------------------------------------------------------------- jukebox

	/** Disco DiscG que está na jukebox agora, ou EMPTY. */
	private static ItemStack discIn(ServerLevel level, BlockPos pos) {
		if (!level.isLoaded(pos)) {
			return ItemStack.EMPTY;
		}
		BlockEntity be = level.getBlockEntity(pos);
		if (be instanceof JukeboxBlockEntity jukebox && jukebox.getSongPlayer().isPlaying()) {
			ItemStack stack = jukebox.getTheItem();
			if (DiscGData.isDiscG(stack)) {
				return stack;
			}
		}
		return ItemStack.EMPTY;
	}

	/** null = continua válida; senão o motivo para parar. */
	private static String whyInvalid(Session s) {
		switch (s.anchor) {
			case DiscGNet.ANCHOR_JUKEBOX -> {
				return s.discId.equals(DiscGData.id(discIn(s.level, s.pos))) ? null : "disco saiu / jukebox quebrada";
			}
			case DiscGNet.ANCHOR_BLOCK -> {
				if (!s.level.isLoaded(s.pos) || s.level.getBlockState(s.pos).isAir()) {
					return "bloco do storage removido";
				}
			}
			default -> {
				Entity e = s.level.getEntity(s.entityId);
				if (e == null || e.isRemoved()) {
					return "entidade saiu";
				}
			}
		}
		return storageStillPlaying.stillPlaying(s.level, s.storageUuid, anchorPos(s)) ? null : "upgrade de jukebox parou";
	}

	private static String titleFor(MinecraftServer server, ItemStack disc, UUID discId) {
		String title = DiscGData.get(disc, DiscGData.TITLE);
		if (title.isBlank()) {
			title = DiscGDownloads.storedTitle(server, discId);
		}
		return DiscGData.displayTitle(title, DiscGData.get(disc, DiscGData.ARTIST));
	}

	private static int formatOf(Path file) {
		return file.getFileName().toString().endsWith(".wav") ? DiscGNet.FORMAT_WAV : DiscGNet.FORMAT_OGG;
	}

	/** Reavalia uma jukebox: começa a sessão do disco que está nela ou para a sessão antiga. */
	static void refresh(ServerLevel level, BlockPos pos) {
		Key key = key(level, pos);
		ItemStack disc = discIn(level, pos);
		UUID discId = DiscGData.id(disc);
		Session current = SESSIONS.get(key);

		if (current != null && !Objects.equals(current.discId, discId)) {
			DiscG.LOGGER.info("DiscG: parando {} (disco trocado/retirado)", current.where());
			stop(current);
			current = null;
		}
		if (discId == null) {
			WAITING.remove(key);
			if (DiscGData.isDiscG(disc)) {
				DiscG.LOGGER.info("DiscG: disco sem música colocado na jukebox {} (use /discg add antes)", pos.toShortString());
			}
			return;
		}
		if (current != null) {
			return; // já tocando este disco
		}
		Path file = DiscGDownloads.audioFile(level.getServer(), discId);
		if (file == null) {
			WAITING.put(key, discId);
			DiscG.LOGGER.info("DiscG: jukebox {} esperando o áudio {} ({})", pos.toShortString(), discId,
				DiscGDownloads.isRunning(discId) ? "download em andamento" : "arquivo não existe no servidor");
			return;
		}
		WAITING.remove(key);
		Session s = new Session(key, DiscGNet.ANCHOR_JUKEBOX, discId, level, pos.immutable(), -1, null, file, formatOf(file),
			titleFor(level.getServer(), disc, discId));
		SESSIONS.put(key, s);
	}

	/** Chamado quando um download termina: toca nas jukeboxes que estavam esperando esse disco. */
	static void audioReady(MinecraftServer server, UUID discId) {
		List<Key> keys = new ArrayList<>();
		for (Map.Entry<Key, UUID> e : WAITING.entrySet()) {
			if (e.getValue().equals(discId)) {
				keys.add(e.getKey());
			}
		}
		for (Key k : keys) {
			ServerLevel level = server.getLevel(k.dimension());
			WAITING.remove(k);
			if (level != null) {
				refresh(level, k.pos());
			}
		}
	}

	// ---------------------------------------------------------------- Sophisticated (upgrade de jukebox)

	/**
	 * Começa a tocar um disco DiscG num storage do Sophisticated. Devolve false se o áudio ainda
	 * não existe no servidor (a integração então pula para o próximo disco).
	 */
	public static boolean startStorage(ServerLevel level, UUID storageUuid, ItemStack disc, BlockPos pos, int entityId) {
		StorageKey key = new StorageKey(storageUuid);
		Session old = SESSIONS.get(key);
		if (old != null) {
			stop(old);
		}
		UUID discId = DiscGData.id(disc);
		if (discId == null) {
			DiscG.LOGGER.info("DiscG: disco sem música no upgrade de jukebox do storage {}", storageUuid);
			return false;
		}
		Path file = DiscGDownloads.audioFile(level.getServer(), discId);
		if (file == null) {
			DiscG.LOGGER.info("DiscG: storage {} pediu o áudio {}, mas ele não existe no servidor", storageUuid, discId);
			return false;
		}
		int anchor = entityId >= 0 ? DiscGNet.ANCHOR_ENTITY : DiscGNet.ANCHOR_BLOCK;
		BlockPos at = pos != null ? pos.immutable() : BlockPos.ZERO;
		SESSIONS.put(key, new Session(key, anchor, discId, level, at, entityId, storageUuid, file, formatOf(file),
			titleFor(level.getServer(), disc, discId)));
		return true;
	}

	// ---------------------------------------------------------------- envio

	static void stop(Session s) {
		SESSIONS.remove(s.key, s);
		closeQuietly(s);
		if (s.begun) {
			// Para todo mundo, não só quem está perto: quem se afastou também para.
			PacketDistributor.sendToAllPlayers(new DiscGNet.Stop(s.id));
		}
	}

	private static Vec3 anchorPos(Session s) {
		if (s.anchor == DiscGNet.ANCHOR_ENTITY) {
			Entity e = s.level.getEntity(s.entityId);
			if (e != null) {
				return e.position();
			}
		}
		return Vec3.atCenterOf(s.pos);
	}

	/** Envia o início e alguns pedaços por tick (não entope a conexão; o Stop nunca fica preso atrás de MBs de áudio). */
	private static void pump(Session s) throws IOException {
		if (!s.begun) {
			s.size = Files.size(s.file);
			s.in = Files.newInputStream(s.file);
			Vec3 at = anchorPos(s);
			for (ServerPlayer p : s.level.players()) {
				if (p.distanceToSqr(at) <= RANGE * RANGE) {
					s.listeners.add(p.getUUID());
				}
			}
			s.begun = true;
			DiscG.LOGGER.info("DiscG: tocando \"{}\" na {} para {} jogador(es) ({} KB)",
				s.title.isBlank() ? s.discId : s.title, s.where(), s.listeners.size(), s.size / 1024);
			DiscGNet.Begin begin = new DiscGNet.Begin(s.id, s.anchor, s.pos, s.entityId, s.level.dimension().location(),
				s.format, s.size, s.title);
			forEachListener(s, p -> PacketDistributor.sendToPlayer(p, begin));
		}
		if (s.done) {
			return;
		}
		for (int i = 0; i < CHUNKS_PER_TICK && !s.done; i++) {
			byte[] bytes = s.in.readNBytes(DiscGNet.Chunk.MAX);
			s.sent += bytes.length;
			boolean last = bytes.length < DiscGNet.Chunk.MAX || s.sent >= s.size;
			DiscGNet.Chunk chunk = new DiscGNet.Chunk(s.id, s.index++, last, bytes);
			forEachListener(s, p -> PacketDistributor.sendToPlayer(p, chunk));
			if (last) {
				s.done = true;
				closeQuietly(s);
			}
		}
	}

	private static void forEachListener(Session s, java.util.function.Consumer<ServerPlayer> action) {
		MinecraftServer server = s.level.getServer();
		Iterator<UUID> it = s.listeners.iterator();
		while (it.hasNext()) {
			ServerPlayer p = server.getPlayerList().getPlayer(it.next());
			if (p == null) {
				it.remove();
			} else {
				action.accept(p);
			}
		}
	}

	private static void closeQuietly(Session s) {
		if (s.in != null) {
			try {
				s.in.close();
			} catch (IOException ignored) {
			}
			s.in = null;
		}
	}

	/** /discg stop: para tudo só para quem pediu. */
	static void stopFor(ServerPlayer player) {
		PacketDistributor.sendToPlayer(player, new DiscGNet.Stop(DiscGNet.ALL));
	}

	/** Linhas para o /discg debug. */
	static List<String> describeSessions() {
		List<String> out = new ArrayList<>();
		for (Session s : SESSIONS.values()) {
			out.add((s.title.isBlank() ? s.discId.toString() : s.title) + " — " + s.where() + " — "
				+ (s.done ? "enviado" : s.begun ? "enviando " + (s.size == 0 ? 0 : s.sent * 100 / s.size) + "%" : "começando")
				+ ", " + s.listeners.size() + " ouvinte(s)");
		}
		for (Map.Entry<Key, UUID> e : WAITING.entrySet()) {
			out.add("esperando áudio " + e.getValue() + " — jukebox " + e.getKey().pos().toShortString());
		}
		return out;
	}
}
