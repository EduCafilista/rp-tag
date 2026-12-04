package com.example.discg;

import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Pacotes do DiscG. Versão "4": cliente e servidor precisam da 1.1.7
 * (versões diferentes são recusadas pelo NeoForge com uma mensagem clara).
 */
public final class DiscGNet {
	public static final String PROTOCOL = "4";
	public static final UUID ALL = new UUID(0L, 0L);

	public static final int FORMAT_OGG = 0;
	public static final int FORMAT_WAV = 1;

	/** De onde a faixa sai. */
	public static final int ANCHOR_JUKEBOX = 0;
	public static final int ANCHOR_BLOCK = 1;
	public static final int ANCHOR_ENTITY = 2;

	/** Lado cliente se registra aqui; no servidor dedicado nunca é chamado. */
	public interface ClientSink {
		void begin(Begin msg);

		void chunk(Chunk msg);

		void stop(Stop msg);
	}

	public static volatile ClientSink clientSink = null;

	private DiscGNet() {
	}

	private static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(DiscG.MOD_ID, path);
	}

	/**
	 * Início de uma faixa. session = ID único desta reprodução (não do disco).
	 * anchor diz se a música sai de uma jukebox, de um bloco do Sophisticated ou de uma entidade (entityId).
	 */
	public record Begin(UUID session, int anchor, BlockPos pos, int entityId, ResourceLocation dimension, int format, long size,
		String title) implements CustomPacketPayload {
		public static final Type<Begin> TYPE = new Type<>(id("audio_begin"));
		public static final StreamCodec<FriendlyByteBuf, Begin> CODEC = CustomPacketPayload.codec(Begin::write, Begin::read);

		private static Begin read(FriendlyByteBuf buf) {
			return new Begin(buf.readUUID(), buf.readVarInt(), buf.readBlockPos(), buf.readVarInt(), buf.readResourceLocation(),
				buf.readVarInt(), buf.readVarLong(), buf.readUtf(512));
		}

		private void write(FriendlyByteBuf buf) {
			buf.writeUUID(session);
			buf.writeVarInt(anchor);
			buf.writeBlockPos(pos);
			buf.writeVarInt(entityId);
			buf.writeResourceLocation(dimension);
			buf.writeVarInt(format);
			buf.writeVarLong(size);
			buf.writeUtf(title.length() > 512 ? title.substring(0, 512) : title, 512);
		}

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record Chunk(UUID session, int index, boolean last, byte[] bytes) implements CustomPacketPayload {
		public static final int MAX = 256 * 1024;
		public static final Type<Chunk> TYPE = new Type<>(id("audio_chunk"));
		public static final StreamCodec<FriendlyByteBuf, Chunk> CODEC = CustomPacketPayload.codec(Chunk::write, Chunk::read);

		private static Chunk read(FriendlyByteBuf buf) {
			return new Chunk(buf.readUUID(), buf.readVarInt(), buf.readBoolean(), buf.readByteArray(MAX));
		}

		private void write(FriendlyByteBuf buf) {
			buf.writeUUID(session);
			buf.writeVarInt(index);
			buf.writeBoolean(last);
			buf.writeByteArray(bytes);
		}

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Para uma sessão. session = ALL para tudo (comando /discg stop). */
	public record Stop(UUID session) implements CustomPacketPayload {
		public static final Type<Stop> TYPE = new Type<>(id("audio_stop"));
		public static final StreamCodec<FriendlyByteBuf, Stop> CODEC = CustomPacketPayload.codec(Stop::write, Stop::read);

		private static Stop read(FriendlyByteBuf buf) {
			return new Stop(buf.readUUID());
		}

		private void write(FriendlyByteBuf buf) {
			buf.writeUUID(session);
		}

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	/** Cliente -> servidor: configuração do Custom Music Disc pela tela. */
	public record Configure(boolean mainHand, String title, String artist, String url) implements CustomPacketPayload {
		public static final Type<Configure> TYPE = new Type<>(id("configure_disc"));
		public static final StreamCodec<FriendlyByteBuf, Configure> CODEC = CustomPacketPayload.codec(Configure::write, Configure::read);

		private static Configure read(FriendlyByteBuf buf) {
			return new Configure(buf.readBoolean(), buf.readUtf(128), buf.readUtf(128), buf.readUtf(2048));
		}

		private void write(FriendlyByteBuf buf) {
			buf.writeBoolean(mainHand);
			buf.writeUtf(title, 128);
			buf.writeUtf(artist, 128);
			buf.writeUtf(url, 2048);
		}

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	static void register(RegisterPayloadHandlersEvent event) {
		PayloadRegistrar reg = event.registrar(PROTOCOL);
		reg.playToClient(Begin.TYPE, Begin.CODEC, (msg, ctx) -> ctx.enqueueWork(() -> {
			ClientSink sink = clientSink;
			if (sink != null) {
				sink.begin(msg);
			}
		}));
		reg.playToClient(Chunk.TYPE, Chunk.CODEC, (msg, ctx) -> ctx.enqueueWork(() -> {
			ClientSink sink = clientSink;
			if (sink != null) {
				sink.chunk(msg);
			}
		}));
		reg.playToClient(Stop.TYPE, Stop.CODEC, (msg, ctx) -> ctx.enqueueWork(() -> {
			ClientSink sink = clientSink;
			if (sink != null) {
				sink.stop(msg);
			}
		}));
		reg.playToServer(Configure.TYPE, Configure.CODEC, (msg, ctx) -> ctx.enqueueWork(() -> {
			if (ctx.player() instanceof ServerPlayer player) {
				DiscGCommands.configureMusicDisc(player, msg);
			}
		}));
	}
}
