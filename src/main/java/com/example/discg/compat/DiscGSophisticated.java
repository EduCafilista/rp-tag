package com.example.discg.compat;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

import com.example.discg.DiscG;
import com.example.discg.DiscGAudioInfo;
import com.example.discg.DiscGData;
import com.example.discg.DiscGDownloads;
import com.example.discg.DiscGServerAudio;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.p3pp3rf1y.sophisticatedcore.api.IDiscHandler;
import net.p3pp3rf1y.sophisticatedcore.upgrades.jukebox.DiscHandlerRegistry;
import net.p3pp3rf1y.sophisticatedcore.upgrades.jukebox.ServerStorageSoundHandler;

/**
 * Integração com o upgrade de jukebox do Sophisticated Backpacks / Sophisticated Storage
 * (API IDiscHandler do Sophisticated Core 1.4.2+).
 *
 * Sem isso, um disco DiscG no upgrade cairia no tratamento "vanilla" e tocaria a faixa silenciosa.
 * Com isso, o upgrade toca o áudio personalizado: da mochila nas costas (segue o jogador),
 * de uma mochila colocada no chão ou de um baú/barril do Sophisticated Storage.
 *
 * Esta classe só é carregada quando o sophisticatedcore está instalado.
 */
public final class DiscGSophisticated implements IDiscHandler<UUID> {
	private static final int UNKNOWN_LENGTH_TICKS = 20 * 60 * 5;
	private static Field soundInfosField;

	private DiscGSophisticated() {
	}

	public static void init() {
		// Na frente do tratamento vanilla (que aceitaria o disco por ter jukebox_playable).
		DiscHandlerRegistry.getHandlers().add(0, new DiscGSophisticated());
		try {
			soundInfosField = ServerStorageSoundHandler.class.getDeclaredField("worldStorageSoundInfos");
			soundInfosField.setAccessible(true);
		} catch (ReflectiveOperationException | RuntimeException e) {
			soundInfosField = null;
			DiscG.LOGGER.warn("DiscG: não achei o controle de som do Sophisticated Core; usando a checagem por posição", e);
		}
		DiscGServerAudio.storageStillPlaying = DiscGSophisticated::stillPlaying;
		DiscG.LOGGER.info("DiscG: integração com o upgrade de jukebox do Sophisticated ativa");
	}

	/** O Sophisticated ainda tem esse storage registrado como tocando? (o botão parar / retirar o disco removem o registro) */
	private static boolean stillPlaying(ServerLevel level, UUID storageUuid, Vec3 at) {
		if (soundInfosField != null) {
			try {
				Map<?, ?> byDimension = (Map<?, ?>) soundInfosField.get(null);
				Map<?, ?> infos = (Map<?, ?>) byDimension.get(level.dimension());
				return infos != null && infos.containsKey(storageUuid);
			} catch (ReflectiveOperationException | RuntimeException e) {
				soundInfosField = null;
			}
		}
		return ServerStorageSoundHandler.isStorageSoundPlayingNear(level, at, 1.5);
	}

	@Override
	public Optional<UUID> getSongInfo(ItemStack itemStack, Level level) {
		return Optional.ofNullable(DiscGData.id(itemStack));
	}

	@Override
	public void playDisc(ServerLevel level, BlockPos position, UUID storageUuid, ItemStack disc, Runnable onFinished) {
		if (DiscGServerAudio.startStorage(level, storageUuid, disc, position, -1)) {
			ServerStorageSoundHandler.putSoundInfo(level, storageUuid, onFinished, Vec3.atCenterOf(position),
				level.getGameTime() + length(level, disc));
		}
	}

	@Override
	public void playDisc(ServerLevel level, Vec3 position, UUID storageUuid, ItemStack disc, int entityId, Runnable onFinished) {
		if (DiscGServerAudio.startStorage(level, storageUuid, disc, BlockPos.containing(position), entityId)) {
			ServerStorageSoundHandler.putSoundInfo(level, storageUuid, onFinished, position, level.getGameTime() + length(level, disc));
		}
	}

	private static int length(ServerLevel level, ItemStack disc) {
		UUID id = DiscGData.id(disc);
		if (id == null) {
			return UNKNOWN_LENGTH_TICKS;
		}
		var file = DiscGDownloads.audioFile(level.getServer(), id);
		OptionalInt ticks = file == null ? OptionalInt.empty() : DiscGAudioInfo.lengthTicks(file);
		return ticks.orElse(UNKNOWN_LENGTH_TICKS);
	}

	@Override
	public Optional<Integer> getMusicLengthInTicks(ItemStack itemStack, Level level) {
		if (level instanceof ServerLevel serverLevel && DiscGData.hasMusic(itemStack)) {
			return Optional.of(length(serverLevel, itemStack));
		}
		return Optional.empty();
	}

	@Override
	public boolean supports(ItemStack itemStack) {
		return DiscGData.isDiscG(itemStack);
	}

	@Override
	public Optional<ItemStack> getRandomDisc(RandomSource randomSource) {
		return Optional.empty();
	}

	@Override
	public int getMusicDiscSize() {
		return 0;
	}
}
