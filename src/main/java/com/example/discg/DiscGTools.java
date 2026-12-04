package com.example.discg;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.time.Duration;
import java.util.EnumSet;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.tukaani.xz.XZInputStream;

/**
 * Baixa e instala, só no servidor, as ferramentas usadas para pegar o áudio:
 * yt-dlp, deno (JS que o YouTube exige no yt-dlp atual) e ffmpeg (conversão para OGG).
 * Ficam em <mundo>/discg/tools e são baixadas uma vez só.
 */
final class DiscGTools {
	record Tools(Path ytDlp, Path deno, Path ffmpeg) {
	}

	private record Platform(boolean windows, String ytDlpUrl, String denoUrl, String ffmpegUrl, String ffmpegArchive) {
		private static final String YT_DLP = "https://github.com/yt-dlp/yt-dlp/releases/latest/download/";
		private static final String DENO = "https://github.com/denoland/deno/releases/latest/download/";
		private static final String FFMPEG = "https://github.com/BtbN/FFmpeg-Builds/releases/download/latest/";

		static Platform current() throws IOException {
			String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
			String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
			boolean x64 = arch.equals("amd64") || arch.equals("x86_64");
			boolean arm64 = arch.equals("aarch64") || arch.equals("arm64");
			if (os.contains("win") && x64) {
				return new Platform(true, YT_DLP + "yt-dlp.exe", DENO + "deno-x86_64-pc-windows-msvc.zip",
					FFMPEG + "ffmpeg-master-latest-win64-lgpl.zip", "ffmpeg.zip");
			}
			if (os.contains("linux") && x64) {
				return new Platform(false, YT_DLP + "yt-dlp_linux", DENO + "deno-x86_64-unknown-linux-gnu.zip",
					FFMPEG + "ffmpeg-master-latest-linux64-lgpl.tar.xz", "ffmpeg.tar.xz");
			}
			if (os.contains("linux") && arm64) {
				return new Platform(false, YT_DLP + "yt-dlp_linux_aarch64", DENO + "deno-aarch64-unknown-linux-gnu.zip",
					FFMPEG + "ffmpeg-master-latest-linuxarm64-lgpl.tar.xz", "ffmpeg.tar.xz");
			}
			throw new IOException("Sistema não suportado pelo instalador automático do DiscG: " + os + " / " + arch);
		}
	}

	private static final Object INSTALL_LOCK = new Object();
	private static final HttpClient HTTP = HttpClient.newBuilder()
		.followRedirects(HttpClient.Redirect.ALWAYS)
		.connectTimeout(Duration.ofSeconds(30))
		.build();

	private DiscGTools() {
	}

	/** Para o /discg debug: o que já está instalado. */
	static String status(Path dir) {
		try {
			Platform p = Platform.current();
			String exe = p.windows() ? ".exe" : "";
			return "yt-dlp " + (isInstalled(dir.resolve("yt-dlp" + exe)) ? "ok" : "faltando")
				+ ", deno " + (isInstalled(dir.resolve("deno" + exe)) ? "ok" : "faltando")
				+ ", ffmpeg " + (isInstalled(dir.resolve("ffmpeg" + exe)) ? "ok" : "faltando")
				+ " (instalados no 1º /discg add)";
		} catch (IOException e) {
			return e.getMessage();
		}
	}

	static Tools ensure(Path dir) throws IOException, InterruptedException {
		synchronized (INSTALL_LOCK) {
			Files.createDirectories(dir);
			Platform p = Platform.current();
			String exe = p.windows() ? ".exe" : "";
			Path ytDlp = dir.resolve("yt-dlp" + exe);
			Path deno = dir.resolve("deno" + exe);
			Path ffmpeg = dir.resolve("ffmpeg" + exe);

			if (!isInstalled(ytDlp)) {
				DiscG.LOGGER.info("DiscG: instalando yt-dlp em {}", dir);
				Path tmp = dir.resolve("yt-dlp.download");
				download(p.ytDlpUrl(), tmp);
				replace(tmp, ytDlp);
				makeExecutable(ytDlp, p.windows());
			}
			if (!isInstalled(deno)) {
				DiscG.LOGGER.info("DiscG: instalando deno em {}", dir);
				Path zip = dir.resolve("deno.zip");
				Path tmp = dir.resolve("deno.extract");
				download(p.denoUrl(), zip);
				extractZipEntry(zip, "deno" + exe, tmp);
				replace(tmp, deno);
				Files.deleteIfExists(zip);
				makeExecutable(deno, p.windows());
			}
			if (!isInstalled(ffmpeg)) {
				DiscG.LOGGER.info("DiscG: instalando ffmpeg em {} (download grande, pode demorar)", dir);
				Path archive = dir.resolve(p.ffmpegArchive());
				Path tmp = dir.resolve("ffmpeg.extract");
				download(p.ffmpegUrl(), archive);
				if (p.windows()) {
					extractZipEntry(archive, "ffmpeg.exe", tmp);
				} else {
					extractTarXzEntry(archive, "ffmpeg", tmp);
				}
				replace(tmp, ffmpeg);
				Files.deleteIfExists(archive);
				makeExecutable(ffmpeg, p.windows());
			}
			selfUpdate(ytDlp);
			return new Tools(ytDlp, deno, ffmpeg);
		}
	}

	/** O YouTube muda sempre; o yt-dlp antigo quebra. Atualiza no máximo uma vez a cada 2 dias. */
	private static void selfUpdate(Path ytDlp) {
		try {
			long age = System.currentTimeMillis() - Files.getLastModifiedTime(ytDlp).toMillis();
			if (age < 2L * 24 * 60 * 60 * 1000) {
				return;
			}
			DiscG.LOGGER.info("DiscG: atualizando o yt-dlp (yt-dlp -U)");
			Process p = new ProcessBuilder(ytDlp.toString(), "-U").redirectErrorStream(true).start();
			String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
			boolean done = p.waitFor(3, java.util.concurrent.TimeUnit.MINUTES);
			DiscG.LOGGER.info("DiscG: yt-dlp -U: {}", out.isEmpty() ? (done ? "ok" : "demorou demais") : out.replace('\n', ' '));
			Files.setLastModifiedTime(ytDlp, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis()));
		} catch (Exception e) {
			DiscG.LOGGER.warn("DiscG: não consegui atualizar o yt-dlp (segue com a versão atual): {}", e.toString());
		}
	}

	private static boolean isInstalled(Path file) {
		try {
			return Files.isRegularFile(file) && Files.size(file) > 1_000_000L;
		} catch (IOException e) {
			return false;
		}
	}

	private static void download(String url, Path target) throws IOException, InterruptedException {
		Files.deleteIfExists(target);
		HttpRequest request = HttpRequest.newBuilder(URI.create(url))
			.timeout(Duration.ofMinutes(30))
			.header("User-Agent", "DiscG-Minecraft-Mod/1.1.9")
			.header("Accept", "application/octet-stream")
			.GET()
			.build();
		HttpResponse<Path> response = HTTP.send(request, HttpResponse.BodyHandlers.ofFile(target));
		int code = response.statusCode();
		if (code < 200 || code >= 300 || !Files.isRegularFile(target) || Files.size(target) == 0L) {
			Files.deleteIfExists(target);
			throw new IOException("HTTP " + code + " ao baixar " + url);
		}
	}

	private static void extractZipEntry(Path zip, String name, Path target) throws IOException {
		Files.deleteIfExists(target);
		try (ZipInputStream in = new ZipInputStream(Files.newInputStream(zip))) {
			ZipEntry entry;
			while ((entry = in.getNextEntry()) != null) {
				String entryName = entry.getName().replace('\\', '/');
				if (!entry.isDirectory() && (entryName.equals(name) || entryName.endsWith("/" + name))) {
					try (OutputStream out = Files.newOutputStream(target)) {
						in.transferTo(out);
					}
					return;
				}
			}
		}
		throw new IOException(name + " não encontrado em " + zip.getFileName());
	}

	private static void extractTarXzEntry(Path archive, String name, Path target) throws IOException {
		Files.deleteIfExists(target);
		try (InputStream in = new XZInputStream(Files.newInputStream(archive))) {
			byte[] header = new byte[512];
			while (readBlock(in, header) && !isZeroBlock(header)) {
				String entryName = tarString(header, 0, 100);
				String prefix = tarString(header, 345, 155);
				if (!prefix.isEmpty()) {
					entryName = prefix + "/" + entryName;
				}
				long size = tarOctal(header, 124, 12);
				int type = header[156] & 0xFF;
				boolean regular = type == 0 || type == '0';
				if (regular && (entryName.equals(name) || entryName.endsWith("/" + name))) {
					try (OutputStream out = Files.newOutputStream(target)) {
						copyExactly(in, out, size);
					}
					return;
				}
				in.skipNBytes((size + 511L) / 512L * 512L);
			}
		}
		throw new IOException(name + " não encontrado em " + archive.getFileName());
	}

	private static boolean readBlock(InputStream in, byte[] block) throws IOException {
		int read = 0;
		while (read < block.length) {
			int n = in.read(block, read, block.length - read);
			if (n < 0) {
				if (read == 0) {
					return false;
				}
				throw new IOException("Cabeçalho TAR incompleto");
			}
			read += n;
		}
		return true;
	}

	private static boolean isZeroBlock(byte[] block) {
		for (byte b : block) {
			if (b != 0) {
				return false;
			}
		}
		return true;
	}

	private static String tarString(byte[] block, int offset, int length) {
		int end = offset;
		while (end < offset + length && block[end] != 0) {
			end++;
		}
		return new String(block, offset, end - offset, StandardCharsets.UTF_8).trim();
	}

	private static long tarOctal(byte[] block, int offset, int length) throws IOException {
		String text = tarString(block, offset, length).trim();
		try {
			return text.isEmpty() ? 0L : Long.parseLong(text, 8);
		} catch (NumberFormatException e) {
			throw new IOException("Tamanho inválido no TAR", e);
		}
	}

	private static void copyExactly(InputStream in, OutputStream out, long size) throws IOException {
		byte[] buffer = new byte[65536];
		long remaining = size;
		while (remaining > 0) {
			int n = in.read(buffer, 0, (int) Math.min(buffer.length, remaining));
			if (n < 0) {
				throw new IOException("Executável incompleto no TAR");
			}
			out.write(buffer, 0, n);
			remaining -= n;
		}
	}

	private static void makeExecutable(Path file, boolean windows) throws IOException {
		if (windows) {
			return;
		}
		try {
			Files.setPosixFilePermissions(file, EnumSet.of(
				PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE,
				PosixFilePermission.GROUP_READ, PosixFilePermission.GROUP_EXECUTE,
				PosixFilePermission.OTHERS_READ, PosixFilePermission.OTHERS_EXECUTE));
		} catch (UnsupportedOperationException e) {
			if (!file.toFile().setExecutable(true, false)) {
				throw new IOException("Não foi possível tornar executável: " + file.getFileName());
			}
		}
	}

	private static void replace(Path from, Path to) throws IOException {
		try {
			Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
		}
	}
}
