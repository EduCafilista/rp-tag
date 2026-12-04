package com.example.discg;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Path;
import java.util.Map;
import java.util.OptionalInt;
import java.util.concurrent.ConcurrentHashMap;

/** Duração das faixas em ticks (para o upgrade de jukebox do Sophisticated saber quando passar para a próxima). */
public final class DiscGAudioInfo {
	private static final Map<Path, Integer> CACHE = new ConcurrentHashMap<>();

	private DiscGAudioInfo() {
	}

	public static OptionalInt lengthTicks(Path file) {
		Integer cached = CACHE.get(file);
		if (cached != null) {
			return OptionalInt.of(cached);
		}
		try {
			double seconds = file.getFileName().toString().endsWith(".wav") ? wavSeconds(file) : oggSeconds(file);
			if (seconds <= 0) {
				return OptionalInt.empty();
			}
			int ticks = (int) Math.ceil(seconds * 20.0) + 20; // +1 s de folga
			CACHE.put(file, ticks);
			return OptionalInt.of(ticks);
		} catch (IOException | RuntimeException e) {
			DiscG.LOGGER.warn("DiscG: não consegui ler a duração de {}", file.getFileName(), e);
			return OptionalInt.empty();
		}
	}

	/** Vorbis: taxa no cabeçalho de identificação; total de amostras = granule da última página Ogg. */
	private static double oggSeconds(Path file) throws IOException {
		try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "r")) {
			byte[] head = new byte[(int) Math.min(raf.length(), 8192)];
			raf.readFully(head);
			int rate = 0;
			for (int i = 0; i + 16 < head.length; i++) {
				if (head[i] == 1 && head[i + 1] == 'v' && head[i + 2] == 'o' && head[i + 3] == 'r'
					&& head[i + 4] == 'b' && head[i + 5] == 'i' && head[i + 6] == 's') {
					rate = le32(head, i + 12);
					break;
				}
			}
			if (rate <= 0) {
				return -1;
			}
			int tailLen = (int) Math.min(raf.length(), 65536);
			byte[] tail = new byte[tailLen];
			raf.seek(raf.length() - tailLen);
			raf.readFully(tail);
			for (int i = tailLen - 14; i >= 0; i--) {
				if (tail[i] == 'O' && tail[i + 1] == 'g' && tail[i + 2] == 'g' && tail[i + 3] == 'S') {
					long granule = 0;
					for (int b = 7; b >= 0; b--) {
						granule = (granule << 8) | (tail[i + 6 + b] & 0xFFL);
					}
					return granule > 0 ? (double) granule / rate : -1;
				}
			}
			return -1;
		}
	}

	/** WAV: tamanho do bloco "data" / bytes por segundo do bloco "fmt ". */
	private static double wavSeconds(Path file) throws IOException {
		try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "r")) {
			byte[] h = new byte[12];
			raf.readFully(h);
			long byteRate = 0;
			long pos = 12;
			byte[] chunk = new byte[8];
			while (pos + 8 <= raf.length()) {
				raf.seek(pos);
				raf.readFully(chunk);
				String id = new String(chunk, 0, 4, java.nio.charset.StandardCharsets.US_ASCII);
				long size = le32(chunk, 4) & 0xFFFFFFFFL;
				if (id.equals("fmt ")) {
					byte[] fmt = new byte[16];
					raf.readFully(fmt);
					byteRate = le32(fmt, 8) & 0xFFFFFFFFL;
				} else if (id.equals("data")) {
					if (size == 0 || size == 0xFFFFFFFFL) {
						size = raf.length() - pos - 8;
					}
					return byteRate > 0 ? (double) size / byteRate : -1;
				}
				pos += 8 + size + (size & 1);
			}
			return -1;
		}
	}

	private static int le32(byte[] b, int o) {
		return (b[o] & 0xFF) | (b[o + 1] & 0xFF) << 8 | (b[o + 2] & 0xFF) << 16 | (b[o + 3] & 0xFF) << 24;
	}
}
