package com.example.discg;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/** Configuração persistente do mundo: <mundo>/discg/settings.properties (mesmo arquivo da 1.1.5). */
public final class DiscGSettings {
	private static final String KEY_MUSIC = "musicEnabled";

	private DiscGSettings() {
	}

	public static Path dataDir(MinecraftServer server) {
		return server.getWorldPath(LevelResource.ROOT).resolve(DiscG.MOD_ID);
	}

	private static Path file(MinecraftServer server) {
		return dataDir(server).resolve("settings.properties");
	}

	private static Properties load(MinecraftServer server) {
		Properties props = new Properties();
		Path file = file(server);
		if (Files.isRegularFile(file)) {
			try (InputStream in = Files.newInputStream(file)) {
				props.load(in);
			} catch (IOException e) {
				DiscG.LOGGER.warn("DiscG: não foi possível ler {}", file, e);
			}
		}
		return props;
	}

	public static boolean musicEnabled(MinecraftServer server) {
		return Boolean.parseBoolean(load(server).getProperty(KEY_MUSIC, "true"));
	}

	public static void setMusicEnabled(MinecraftServer server, boolean enabled) throws IOException {
		Properties props = load(server); // preserva outras chaves
		props.setProperty(KEY_MUSIC, Boolean.toString(enabled));
		Path file = file(server);
		Files.createDirectories(file.getParent());
		Path tmp = file.resolveSibling("settings.properties.tmp");
		try (OutputStream out = Files.newOutputStream(tmp)) {
			props.store(out, "DiscG server settings");
		}
		Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
	}
}
