package com.example.discg;

import java.util.UUID;
import java.util.function.Consumer;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Dados da música guardados no item (componente minecraft:custom_data).
 * As chaves DiscGId e DiscGUrl são as mesmas da 1.1.5, então discos antigos continuam funcionando.
 */
public final class DiscGData {
	public static final String ID = "DiscGId";
	public static final String URL = "DiscGUrl";
	public static final String TITLE = "DiscGTitle";
	public static final String ARTIST = "DiscGArtist";
	public static final String SOURCE = "DiscGSource";

	private DiscGData() {
	}

	public static boolean isCustomDisc(ItemStack stack) {
		return !stack.isEmpty() && stack.is(DiscG.CUSTOM_DISC.get());
	}

	public static boolean isMusicDisc(ItemStack stack) {
		return !stack.isEmpty() && stack.is(DiscG.CUSTOM_MUSIC_DISC.get());
	}

	/** Qualquer um dos dois discos do DiscG. */
	public static boolean isDiscG(ItemStack stack) {
		return isCustomDisc(stack) || isMusicDisc(stack);
	}

	public static CompoundTag tag(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data == null ? new CompoundTag() : data.copyTag();
	}

	public static UUID id(ItemStack stack) {
		if (!isDiscG(stack)) {
			return null;
		}
		String raw = tag(stack).getString(ID);
		if (raw.isEmpty()) {
			return null;
		}
		try {
			return UUID.fromString(raw);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	public static String get(ItemStack stack, String key) {
		return tag(stack).getString(key);
	}

	public static boolean hasMusic(ItemStack stack) {
		return id(stack) != null;
	}

	public static void edit(ItemStack stack, Consumer<CompoundTag> editor) {
		CompoundTag tag = tag(stack);
		editor.accept(tag);
		if (tag.isEmpty()) {
			stack.remove(DataComponents.CUSTOM_DATA);
		} else {
			stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		}
	}

	/** Grava uma nova música no disco. Não mexe no nome dado na bigorna nem em outros componentes. */
	public static void write(ItemStack stack, UUID id, String url, String title, String artist, String source) {
		edit(stack, tag -> {
			tag.putString(ID, id.toString());
			tag.putString(URL, url);
			putOrRemove(tag, TITLE, title);
			putOrRemove(tag, ARTIST, artist);
			tag.putString(SOURCE, source);
		});
	}

	/** Remove só os dados de música (outros dados de custom_data de outros mods ficam). */
	public static void clear(ItemStack stack) {
		edit(stack, tag -> {
			tag.remove(ID);
			tag.remove(URL);
			tag.remove(TITLE);
			tag.remove(ARTIST);
			tag.remove(SOURCE);
		});
	}

	private static void putOrRemove(CompoundTag tag, String key, String value) {
		if (value == null || value.isBlank()) {
			tag.remove(key);
		} else {
			tag.putString(key, value.strip());
		}
	}

	/** "Artista - Título", "Título" ou "" */
	public static String displayTitle(String title, String artist) {
		boolean t = title != null && !title.isBlank();
		boolean a = artist != null && !artist.isBlank();
		if (t && a) {
			return artist.strip() + " - " + title.strip();
		}
		return t ? title.strip() : "";
	}
}
