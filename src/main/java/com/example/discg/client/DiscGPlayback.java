package com.example.discg.client;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.SourceDataLine;

import com.example.discg.DiscG;
import com.example.discg.DiscGNet;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.stb.STBVorbis;
import org.lwjgl.stb.STBVorbisInfo;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/** Uma reprodução (uma jukebox). O laço de áudio roda numa thread própria. */
final class DiscGPlayback {
	final UUID id;
	final int anchor;
	final int entityId;
	final BlockPos pos;
	final ResourceLocation dimension;
	final int format;
	final String title;
	final Path file;

	// Só thread principal
	OutputStream out;
	int nextIndex;
	int missingTicks;
	boolean playing;

	// Compartilhado com a thread de áudio
	volatile float gain = 1f;
	volatile boolean paused;
	private volatile boolean stopped;
	private SourceDataLine line;

	DiscGPlayback(UUID id, int anchor, BlockPos pos, int entityId, ResourceLocation dimension, int format, String title, Path file,
		OutputStream out) {
		this.id = id;
		this.anchor = anchor;
		this.entityId = entityId;
		this.pos = pos;
		this.dimension = dimension;
		this.format = format;
		this.title = title == null ? "" : title;
		this.file = file;
		this.out = out;
	}

	boolean isStopped() {
		return stopped;
	}

	/** Para já. Pode ser chamado mais de uma vez e antes de a thread abrir a linha (ela confere ao abrir). */
	void stopNow() {
		SourceDataLine l;
		synchronized (this) {
			stopped = true;
			l = line;
			line = null;
		}
		if (out != null) {
			try {
				out.close();
			} catch (IOException ignored) {
			}
			out = null;
		}
		if (l != null) {
			try {
				l.stop();
				l.flush();
				l.close();
			} catch (Exception ignored) {
			}
		}
		if (!playing) {
			deleteFile();
		}
	}

	private void deleteFile() {
		try {
			Files.deleteIfExists(file);
		} catch (IOException ignored) {
		}
	}

	/** Corpo da thread de áudio. */
	void run(Runnable onNaturalEnd) {
		boolean natural = false;
		try (PcmSource source = format == DiscGNet.FORMAT_WAV ? new WavSource(file) : new OggSource(file)) {
			AudioFormat fmt = new AudioFormat(source.sampleRate(), 16, source.channels(), true, false);
			SourceDataLine l = AudioSystem.getSourceDataLine(fmt);
			// Buffer pequeno (~0,25 s): parar e mudar o volume ficam quase instantâneos.
			int frameBytes = 2 * source.channels();
			l.open(fmt, Math.max(4096, (int) (source.sampleRate() / 4) * frameBytes));
			synchronized (this) {
				if (stopped) {
					l.close();
					return;
				}
				line = l;
			}
			l.start();
			DiscG.LOGGER.info("DiscG: saída de áudio aberta ({} Hz, {} canal(is), {})", (int) source.sampleRate(), source.channels(),
				format == DiscGNet.FORMAT_WAV ? "WAV" : "OGG");
			byte[] buffer = new byte[2048 * frameBytes];
			while (!stopped) {
				if (paused) {
					if (l.isRunning()) {
						l.stop();
					}
					Thread.sleep(50);
					continue;
				}
				if (!l.isRunning()) {
					l.start();
				}
				applyGain(l);
				int n = source.read(buffer);
				if (n <= 0) {
					natural = true;
					break;
				}
				l.write(buffer, 0, n - (n % frameBytes));
			}
			if (natural && !stopped) {
				l.drain();
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (Exception e) {
			if (!stopped) {
				DiscG.LOGGER.error("DiscG: não foi possível tocar o áudio", e);
			}
		} finally {
			SourceDataLine l;
			synchronized (this) {
				l = line;
				line = null;
			}
			if (l != null) {
				try {
					l.close();
				} catch (Exception ignored) {
				}
			}
			deleteFile();
			if (!stopped) {
				onNaturalEnd.run();
			}
		}
	}

	private void applyGain(SourceDataLine l) {
		if (!l.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
			return;
		}
		FloatControl control = (FloatControl) l.getControl(FloatControl.Type.MASTER_GAIN);
		float g = gain;
		float db = g <= 0.0001f ? control.getMinimum() : (float) (20.0 * Math.log10(g));
		control.setValue(Math.max(control.getMinimum(), Math.min(control.getMaximum(), db)));
	}

	// ------------------------------------------------------------ decodificadores (PCM 16 bits little-endian)

	private interface PcmSource extends AutoCloseable {
		float sampleRate();

		int channels();

		/** Preenche bytes PCM; devolve quantos bytes, ou <= 0 no fim. */
		int read(byte[] dst) throws IOException;

		@Override
		void close();
	}

	/** WAV dos discos da 1.1.5 (Java Sound converte para PCM 16 bits). */
	private static final class WavSource implements PcmSource {
		private final AudioInputStream stream;

		WavSource(Path file) throws Exception {
			AudioInputStream raw = AudioSystem.getAudioInputStream(file.toFile());
			AudioFormat base = raw.getFormat();
			AudioFormat target = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, base.getSampleRate(), 16,
				base.getChannels(), base.getChannels() * 2, base.getSampleRate(), false);
			stream = AudioSystem.getAudioInputStream(target, raw);
		}

		@Override
		public float sampleRate() {
			return stream.getFormat().getSampleRate();
		}

		@Override
		public int channels() {
			return stream.getFormat().getChannels();
		}

		@Override
		public int read(byte[] dst) throws IOException {
			return stream.read(dst, 0, dst.length);
		}

		@Override
		public void close() {
			try {
				stream.close();
			} catch (IOException ignored) {
			}
		}
	}

	/** OGG Vorbis decodificado com o stb_vorbis que já vem no Minecraft (LWJGL). */
	private static final class OggSource implements PcmSource {
		private final ByteBuffer data;
		private final long handle;
		private final int channels;
		private final int sampleRate;
		private final ShortBuffer pcm;

		OggSource(Path file) throws IOException {
			byte[] bytes = Files.readAllBytes(file);
			data = MemoryUtil.memAlloc(bytes.length);
			data.put(bytes).flip();
			long h;
			int ch;
			int rate;
			try (MemoryStack stack = MemoryStack.stackPush()) {
				IntBuffer error = stack.mallocInt(1);
				h = STBVorbis.stb_vorbis_open_memory(data, error, null);
				if (h == MemoryUtil.NULL) {
					MemoryUtil.memFree(data);
					throw new IOException("OGG inválido (erro stb " + error.get(0) + ")");
				}
				STBVorbisInfo info = STBVorbisInfo.malloc(stack);
				STBVorbis.stb_vorbis_get_info(h, info);
				ch = info.channels();
				rate = info.sample_rate();
			}
			handle = h;
			channels = Math.max(1, ch);
			sampleRate = rate;
			pcm = MemoryUtil.memAllocShort(2048 * channels);
		}

		@Override
		public float sampleRate() {
			return sampleRate;
		}

		@Override
		public int channels() {
			return channels;
		}

		@Override
		public int read(byte[] dst) {
			int maxFrames = Math.min(2048, dst.length / (2 * channels));
			pcm.clear();
			pcm.limit(maxFrames * channels);
			int frames = STBVorbis.stb_vorbis_get_samples_short_interleaved(handle, channels, pcm);
			int samples = frames * channels;
			for (int i = 0; i < samples; i++) {
				short v = pcm.get(i);
				dst[i * 2] = (byte) v;
				dst[i * 2 + 1] = (byte) (v >> 8);
			}
			return samples * 2;
		}

		@Override
		public void close() {
			STBVorbis.stb_vorbis_close(handle);
			MemoryUtil.memFree(pcm);
			MemoryUtil.memFree(data);
		}
	}
}
