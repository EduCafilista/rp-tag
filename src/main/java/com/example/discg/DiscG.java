package com.example.discg;

import com.mojang.logging.LogUtils;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.JukeboxSong;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

@Mod(DiscG.MOD_ID)
public final class DiscG {
	public static final String MOD_ID = "discg";
	public static final Logger LOGGER = LogUtils.getLogger();

	public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
	public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, MOD_ID);

	public static final ResourceKey<JukeboxSong> SILENT_SONG =
		ResourceKey.create(Registries.JUKEBOX_SONG, ResourceLocation.fromNamespaceAndPath(MOD_ID, "silent"));

	public static final DeferredHolder<SoundEvent, SoundEvent> SILENT = SOUNDS.register("silent",
		() -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MOD_ID, "silent")));

	/** Mantém o ID "custom_discg" da 1.1.5 para os discos já salvos continuarem válidos. */
	public static final DeferredItem<Item> CUSTOM_DISC = ITEMS.register("custom_discg",
		() -> new DiscGItem(new Item.Properties().stacksTo(1).jukeboxPlayable(SILENT_SONG), DiscGItem.Kind.YOUTUBE));

	/** Disco vindo do Custom Music Disc: configurado por tela, com link direto de áudio. */
	public static final DeferredItem<Item> CUSTOM_MUSIC_DISC = ITEMS.register("custom_music_disc",
		() -> new DiscGItem(new Item.Properties().stacksTo(1).jukeboxPlayable(SILENT_SONG), DiscGItem.Kind.DIRECT_URL));

	/** true quando o Sophisticated Core está instalado e a integração foi ligada. */
	public static volatile boolean sophisticatedActive = false;

	public DiscG(IEventBus modBus) {
		ITEMS.register(modBus);
		SOUNDS.register(modBus);
		modBus.addListener(DiscGNet::register);
		modBus.addListener(DiscG::addToCreativeTab);
		modBus.addListener(FMLCommonSetupEvent.class, event -> event.enqueueWork(() -> {
			if (ModList.get().isLoaded("sophisticatedcore")) {
				try {
					com.example.discg.compat.DiscGSophisticated.init();
					sophisticatedActive = true;
				} catch (Throwable t) {
					LOGGER.error("DiscG: falha ao ligar a integração com o Sophisticated (versão antiga do Sophisticated Core?)", t);
				}
			}
			LOGGER.info("DiscG 1.1.9 pronto (protocolo {}, Sophisticated: {})", DiscGNet.PROTOCOL, sophisticatedActive ? "sim" : "não");
		}));

		IEventBus bus = NeoForge.EVENT_BUS;
		bus.addListener(DiscGCommands::register);
		bus.addListener(DiscGServerAudio::onRightClickBlock);
		bus.addListener(DiscGServerAudio::onBlockBreak);
		bus.addListener(DiscGServerAudio::onNeighborNotify);
		bus.addListener(DiscGServerAudio::onServerTick);
		bus.addListener(DiscGServerAudio::onPlayerLogout);
		bus.addListener(DiscGServerAudio::onServerStopping);

		if (FMLEnvironment.dist == Dist.CLIENT) {
			com.example.discg.client.DiscGClient.init();
		}
	}

	private static void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
		if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
			event.accept(CUSTOM_DISC.get());
			event.accept(CUSTOM_MUSIC_DISC.get());
		}
	}
}
