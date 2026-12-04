package com.example.discg.client;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.example.discg.DiscG;
import com.example.discg.DiscGNet;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Lado cliente. Tudo aqui roda na thread principal do cliente (os pacotes chegam via enqueueWork),
 * menos o laço de áudio, que roda numa thread própria por sessão.
 *
 * Proteções contra "música que não para":
 *  - sessões identificadas pelo ID da reprodução (cada jukebox tem a sua);
 *  - sessões paradas entram numa lista negra: pedaços ou inícios atrasados dessa sessão são ignorados;
 *  - todo tick o cliente confere se a jukebox ainda existe e ainda tem disco na posição; se não, para;
 *  - parar é idempotente e acontece antes de a linha de áudio abrir (sem corrida com a thread).
 */
public final class DiscGClientAudio implements DiscGNet.ClientSink {
	public static final DiscGClientAudio INSTANCE = new DiscGClientAudio();

	/** Ticks de tolerância antes do áudio começar (a atualização do bloco pode chegar junto com o início). */
	private static final int PENDING_GRACE_TICKS = 40;
	private static final int STOPPED_MEMORY = 512;

	private final Map<UUID, DiscGPlayback> sessions = new HashMap<>();
	private final LinkedHashSet<UUID> stopped = new LinkedHashSet<>();

	private DiscGClientAudio() {
	}

	private static Path cacheDir() throws IOException {
		Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("discg_cache");
		Files.createDirectories(dir);
		return dir;
	}

	private void markStopped(UUID id) {
		stopped.add(id);
		while (stopped.size() > STOPPED_MEMORY) {
			UUID oldest = stopped.iterator().next();
			stopped.remove(oldest);
		}
	}

	// ------------------------------------------------------------ pacotes

	@Override
	public void begin(DiscGNet.Begin msg) {
		if (stopped.contains(msg.session()) || sessions.containsKey(msg.session())) {
			return;
		}
		// Uma origem = uma faixa: se já havia outra sessão na mesma jukebox/storage, ela para.
		for (DiscGPlayback other : new ArrayList<>(sessions.values())) {
			boolean sameAnchor = other.anchor == msg.anchor() && other.dimension.equals(msg.dimension())
				&& (msg.anchor() == DiscGNet.ANCHOR_ENTITY ? other.entityId == msg.entityId() : other.pos.equals(msg.pos()));
			if (sameAnchor) {
				stop(other.id);
			}
		}
		try {
			Path file = cacheDir().resolve(msg.session() + (msg.format() == DiscGNet.FORMAT_WAV ? ".wav" : ".ogg") + ".part");
			OutputStream out = new BufferedOutputStream(Files.newOutputStream(file));
			DiscG.LOGGER.info("DiscG: recebendo \"{}\" ({} KB, origem {})", msg.title(), msg.size() / 1024, msg.anchor());
			sessions.put(msg.session(), new DiscGPlayback(msg.session(), msg.anchor(), msg.pos(), msg.entityId(), msg.dimension(),
				msg.format(), msg.title(), file, out));
		} catch (IOException e) {
			DiscG.LOGGER.error("DiscG: não foi possível preparar o cache de áudio", e);
		}
	}

	@Override
	public void chunk(DiscGNet.Chunk msg) {
		if (stopped.contains(msg.session())) {
			return; // pacote atrasado de uma faixa já parada: nunca reinicia
		}
		DiscGPlayback s = sessions.get(msg.session());
		if (s == null || s.out == null || s.isStopped()) {
			return;
		}
		if (msg.index() != s.nextIndex) {
			DiscG.LOGGER.warn("DiscG: pedaço fora de ordem ({} != {}), descartando a faixa", msg.index(), s.nextIndex);
			stop(s.id);
			return;
		}
		try {
			s.out.write(msg.bytes());
			s.nextIndex++;
			if (msg.last()) {
				s.out.close();
				s.out = null;
				startPlayback(s);
			}
		} catch (IOException e) {
			DiscG.LOGGER.error("DiscG: erro ao receber áudio", e);
			stop(s.id);
		}
	}

	@Override
	public void stop(DiscGNet.Stop msg) {
		if (DiscGNet.ALL.equals(msg.session())) {
			stopAll();
		} else {
			stop(msg.session());
		}
	}

	// ------------------------------------------------------------ controle

	private void startPlayback(DiscGPlayback s) {
		if (s.isStopped() || !anchorOk(Minecraft.getInstance().level, s)) {
			DiscG.LOGGER.info("DiscG: áudio chegou, mas a origem já não existe; não vai tocar");
			stop(s.id);
			return;
		}
		DiscG.LOGGER.info("DiscG: tocando \"{}\" (volume {})", s.title, String.format(java.util.Locale.ROOT, "%.2f", s.gain));
		updateGain(s);
		s.playing = true;
		if (!s.title.isBlank()) {
			Minecraft.getInstance().gui.setNowPlaying(Component.literal(s.title));
		}
		Thread thread = new Thread(() -> s.run(() -> Minecraft.getInstance().execute(() -> finished(s))),
			"DiscG-playback-" + s.id);
		thread.setDaemon(true);
		thread.start();
	}

	private void finished(DiscGPlayback s) {
		// Música chegou ao fim sozinha: some do mapa e não pode recomeçar com pacotes velhos.
		if (sessions.remove(s.id, s)) {
			markStopped(s.id);
		}
	}

	public void stop(UUID id) {
		markStopped(id);
		DiscGPlayback s = sessions.remove(id);
		if (s != null) {
			s.stopNow();
		}
	}

	public void stopAll() {
		for (UUID id : new ArrayList<>(sessions.keySet())) {
			stop(id);
		}
	}

	/** Saiu do mundo / desconectou. */
	public void reset() {
		stopAll();
		stopped.clear();
	}

	// ------------------------------------------------------------ conferência por tick

	public void tick() {
		if (sessions.isEmpty()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) {
			stopAll();
			return;
		}
		boolean paused = mc.isPaused();
		List<UUID> toStop = new ArrayList<>();
		for (DiscGPlayback s : sessions.values()) {
			if (!anchorOk(mc.level, s)) {
				s.missingTicks++;
				// Tocando: para na hora. Ainda recebendo: dá uma pequena tolerância.
				if (s.playing || s.missingTicks > PENDING_GRACE_TICKS) {
					DiscG.LOGGER.info("DiscG: parando \"{}\" (jukebox/storage não está mais lá)", s.title);
					toStop.add(s.id);
				}
				continue;
			}
			s.missingTicks = 0;
			s.paused = paused;
			updateGain(s);
		}
		for (UUID id : toStop) {
			stop(id);
		}
	}

	/** A origem da faixa (jukebox com disco, bloco do storage ou entidade) ainda existe na mesma dimensão? */
	private static boolean anchorOk(Level level, DiscGPlayback s) {
		if (level == null || !level.dimension().location().equals(s.dimension)) {
			return false;
		}
		if (s.anchor == DiscGNet.ANCHOR_ENTITY) {
			Entity e = level.getEntity(s.entityId);
			return e != null && !e.isRemoved();
		}
		if (!level.isLoaded(s.pos)) {
			return false;
		}
		BlockState state = level.getBlockState(s.pos);
		if (s.anchor == DiscGNet.ANCHOR_BLOCK) {
			return !state.isAir(); // o servidor confere o upgrade; aqui só se o bloco ainda está lá
		}
		return state.is(Blocks.JUKEBOX) && state.hasProperty(JukeboxBlock.HAS_RECORD) && state.getValue(JukeboxBlock.HAS_RECORD);
	}

	private static Vec3 anchorPos(Level level, DiscGPlayback s) {
		if (s.anchor == DiscGNet.ANCHOR_ENTITY && level != null) {
			Entity e = level.getEntity(s.entityId);
			if (e != null) {
				return e.position();
			}
		}
		return Vec3.atCenterOf(s.pos);
	}

	/** Volume = Geral × "Jukebox/Blocos musicais" × distância (linear até 64 blocos, como a jukebox vanilla). */
	private static void updateGain(DiscGPlayback s) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			s.gain = 0f;
			return;
		}
		double dist = Math.sqrt(mc.player.distanceToSqr(anchorPos(mc.level, s)));
		double attenuation = Math.max(0.0, 1.0 - dist / 64.0);
		float master = mc.options.getSoundSourceVolume(SoundSource.MASTER);
		float records = mc.options.getSoundSourceVolume(SoundSource.RECORDS);
		s.gain = (float) (master * records * attenuation);
	}
}
