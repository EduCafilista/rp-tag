package com.example.discg.client;

import com.example.discg.DiscGItem;
import com.example.discg.DiscGNet;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;

/** Liga o lado cliente. Só é chamado quando FMLEnvironment.dist == CLIENT. */
public final class DiscGClient {
	private DiscGClient() {
	}

	public static void init() {
		DiscGNet.clientSink = DiscGClientAudio.INSTANCE;
		DiscGItem.openConfigScreen = (stack, hand) ->
			Minecraft.getInstance().setScreen(new DiscGConfigScreen(stack, hand));

		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> DiscGClientAudio.INSTANCE.tick());
		NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> DiscGClientAudio.INSTANCE.reset());
		NeoForge.EVENT_BUS.addListener(LevelEvent.Unload.class, e -> {
			if (e.getLevel().isClientSide()) {
				DiscGClientAudio.INSTANCE.stopAll();
			}
		});
	}
}
