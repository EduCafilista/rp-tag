package com.example.discg.client;

import com.example.discg.DiscGData;
import com.example.discg.DiscGNet;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Tela do Custom Music Disc (veio do mod Custom Music Disc): título, artista e link direto do áudio. */
public final class DiscGConfigScreen extends Screen {
	private final InteractionHand hand;
	private final String initialTitle;
	private final String initialArtist;
	private final String initialUrl;
	private EditBox titleBox;
	private EditBox artistBox;
	private EditBox urlBox;

	public DiscGConfigScreen(ItemStack stack, InteractionHand hand) {
		super(Component.translatable("screen.discg.configure"));
		this.hand = hand;
		this.initialTitle = DiscGData.get(stack, DiscGData.TITLE);
		this.initialArtist = DiscGData.get(stack, DiscGData.ARTIST);
		this.initialUrl = DiscGData.get(stack, DiscGData.URL);
	}

	@Override
	protected void init() {
		int w = Math.min(300, this.width - 40);
		int x = (this.width - w) / 2;
		int y = this.height / 2 - 70;

		titleBox = new EditBox(this.font, x, y + 12, w, 20, Component.translatable("screen.discg.title"));
		titleBox.setMaxLength(128);
		titleBox.setValue(initialTitle);
		addRenderableWidget(titleBox);

		artistBox = new EditBox(this.font, x, y + 50, w, 20, Component.translatable("screen.discg.artist"));
		artistBox.setMaxLength(128);
		artistBox.setValue(initialArtist);
		addRenderableWidget(artistBox);

		urlBox = new EditBox(this.font, x, y + 88, w, 20, Component.translatable("screen.discg.url"));
		urlBox.setMaxLength(2048);
		urlBox.setValue(initialUrl);
		addRenderableWidget(urlBox);

		int bw = (w - 10) / 2;
		addRenderableWidget(Button.builder(Component.translatable("screen.discg.save"), b -> save())
			.bounds(x, y + 130, bw, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("screen.discg.cancel"), b -> onClose())
			.bounds(x + bw + 10, y + 130, bw, 20).build());
		setFocused(urlBox.getValue().isEmpty() ? urlBox : titleBox);
	}

	private void save() {
		String url = urlBox.getValue().strip();
		if (!url.isEmpty()) {
			PacketDistributor.sendToServer(new DiscGNet.Configure(hand == InteractionHand.MAIN_HAND,
				titleBox.getValue().strip(), artistBox.getValue().strip(), url));
		}
		onClose();
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		super.render(g, mouseX, mouseY, partialTick);
		int w = Math.min(300, this.width - 40);
		int x = (this.width - w) / 2;
		int y = this.height / 2 - 70;
		g.drawCenteredString(this.font, this.title, this.width / 2, y - 16, 0xFFFFFF);
		g.drawString(this.font, Component.translatable("screen.discg.title"), x, y, 0xA0A0A0);
		g.drawString(this.font, Component.translatable("screen.discg.artist"), x, y + 38, 0xA0A0A0);
		g.drawString(this.font, Component.translatable("screen.discg.url"), x, y + 76, 0xA0A0A0);
		g.drawString(this.font, Component.translatable("screen.discg.hint"), x, y + 114, 0x808080);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
