package dev.rptag.eclipse;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;

import dev.rptag.RPTagMod;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * (5.78.35) <b>ECLIPSE MÁGICO</b> — evento de céu chamado por adm.
 *
 * <ul>
 *   <li>{@code /rp admin evento eclipse} — 21 min (3 noites do jogo), na dimensão inteira do adm;</li>
 *   <li>{@code /rp admin evento eclipse <minutos>} — duração escolhida (1 a 120);</li>
 *   <li>{@code /rp admin evento eclipse <minutos> <raio>} — só quem está até {@code raio} blocos do adm;</li>
 *   <li>{@code /rp admin evento parar} — acaba na hora.</li>
 * </ul>
 * O servidor só controla QUEM vê e QUANDO; o céu é desenhado no cliente ({@code EclipseClient}).
 * O horário do mundo, mobs e plantações não mudam.
 */
@EventBusSubscriber(modid = RPTagMod.MODID)
public final class EclipseServer {
    public static final int MIN_PADRAO = 21;

    private static ResourceKey<Level> dim;
    private static long inicio;
    private static int duracao;
    private static Vec3 centro = Vec3.ZERO;
    private static double raio;           // <= 0 = dimensão toda
    private static final Set<UUID> vendo = new HashSet<>();

    public static boolean ativo() { return dim != null; }

    @SubscribeEvent
    public static void comandos(RegisterCommandsEvent ev) {
        ev.getDispatcher().register(Commands.literal("rp")
                .then(Commands.literal("admin").requires(s -> s.hasPermission(2))
                        .then(Commands.literal("evento").requires(s -> s.hasPermission(2))
                                .then(Commands.literal("eclipse")
                                        .executes(c -> iniciar(c, MIN_PADRAO, 0))
                                        .then(Commands.argument("minutos", IntegerArgumentType.integer(1, 120))
                                                .executes(c -> iniciar(c, IntegerArgumentType.getInteger(c, "minutos"), 0))
                                                .then(Commands.argument("raio", IntegerArgumentType.integer(16, 100000))
                                                        .executes(c -> iniciar(c, IntegerArgumentType.getInteger(c, "minutos"),
                                                                IntegerArgumentType.getInteger(c, "raio"))))))
                                .then(Commands.literal("parar").executes(c -> {
                                    boolean tinha = ativo() || dev.rptag.ceu.CeuServer.ativo();
                                    parar(c.getSource().getServer());
                                    dev.rptag.ceu.CeuServer.pararTudo(c.getSource().getServer());
                                    c.getSource().sendSuccess(() -> Component.literal(tinha ? "☀ Evento encerrado." : "Nenhum evento acontecendo.")
                                            .withStyle(ChatFormatting.GRAY), true);
                                    return 1;
                                })))));
    }

    private static int iniciar(CommandContext<CommandSourceStack> c, int minutos, int r) {
        CommandSourceStack src = c.getSource();
        parar(src.getServer());
        dev.rptag.ceu.CeuServer.pararEventoAdm(src.getServer());
        ServerLevel lv = src.getLevel();
        dim = lv.dimension();
        inicio = lv.getGameTime();
        duracao = minutos * 60 * 20;
        centro = src.getPosition();
        raio = r;
        tick(src.getServer());
        String onde = r > 0 ? "até " + r + " blocos de você" : "na dimensão inteira";
        src.sendSuccess(() -> Component.literal("☀ Eclipse Mágico começou: " + minutos + " min, " + onde
                + ". Para acabar: /rp admin evento parar").withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return 1;
    }

    public static void parar(MinecraftServer srv) {
        if (srv != null) for (UUID id : vendo) {
            ServerPlayer p = srv.getPlayerList().getPlayer(id);
            if (p != null) PacketDistributor.sendToPlayer(p, new EclipsePayload(0, 0));
        }
        vendo.clear();
        dim = null;
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post e) {
        if (dim == null || e.getServer().getTickCount() % 20 != 0) return;
        tick(e.getServer());
    }

    private static void tick(MinecraftServer srv) {
        ServerLevel lv = srv.getLevel(dim);
        if (lv == null || lv.getGameTime() > inicio + duracao) { parar(srv); return; }
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
            boolean dentro = p.level() == lv && (raio <= 0 || p.position().distanceToSqr(centro) <= raio * raio);
            boolean ja = vendo.contains(p.getUUID());
            if (dentro && !ja) { vendo.add(p.getUUID()); PacketDistributor.sendToPlayer(p, new EclipsePayload(inicio, duracao)); }
            else if (!dentro && ja) { vendo.remove(p.getUUID()); PacketDistributor.sendToPlayer(p, new EclipsePayload(0, 0)); }
        }
    }

    @SubscribeEvent
    public static void saiu(PlayerEvent.PlayerLoggedOutEvent e) {
        vendo.remove(e.getEntity().getUUID());
    }

    private EclipseServer() {}
}
