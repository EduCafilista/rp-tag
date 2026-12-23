package dev.rptag.ceu;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import dev.rptag.RPTagMod;
import dev.rptag.eclipse.EclipseServer;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * (5.78.42) <b>OS EVENTOS DO CÉU DO SMP</b> (aprovados na prévia 3D) — o servidor só decide QUEM
 * vê e QUANDO; o céu é desenhado no cliente ({@code CeuClient}).
 *
 * <pre>
 * /rp admin evento estrelas  [minutos] [raio]   Chuva de estrelas (caem Fragmentos de Estrela)
 * /rp admin evento aurora    &lt;casa&gt; [minutos] [raio]   Aurora das Casas, com o brasão no céu
 * /rp admin evento lua       [cor] [minutos] [raio]    Lua colorida (sangue, roxa, dourada... ou #rrggbb)
 * /rp admin evento cometa    [minutos] [raio]
 * /rp admin evento fenda     [minutos] [raio]
 * /rp admin evento lanternas [minutos] [raio]
 * /rp admin evento taca      &lt;velmore&gt; &lt;phoenix&gt; &lt;drakoria&gt; &lt;draven&gt; [raio]   Taça das Casas (3 min)
 * /rp admin evento casa      &lt;jogador&gt; &lt;casa&gt;   testa o céu do Chapéu Seletor (não muda a casa)
 * /rp admin evento chapeu    on|off            liga/desliga o céu automático do Chapéu Seletor
 * /rp admin evento parar                       acaba qualquer evento (inclusive o eclipse)
 * </pre>
 *
 * <p><b>Chapéu Seletor</b>: quando o NepMagic coloca a tag {@code casa_<id>} num jogador
 * (o momento em que o chapéu grita a casa), {@code Casas} chama {@link #escolhido}: quem está
 * até 96 blocos vê a aurora na cor da casa e o brasão no céu por 40 segundos.
 */
@EventBusSubscriber(modid = RPTagMod.MODID)
public final class CeuServer {
    private static final String[] NOMES = {"Chuva de Estrelas", "Aurora das Casas", "Lua", "Cometa Ancestral",
            "Fenda no Céu", "Noite das Lanternas", "Taça das Casas", "Chapéu Seletor"};
    private static final int[] MIN_PADRAO = {7, 7, 7, 7, 5, 7, 3, 0};

    /** um evento em andamento num canal (0 = adm, 1 = Chapéu Seletor). */
    private static final class Ativo {
        ResourceKey<Level> dim;
        CeuPayload dados;
        Vec3 centro = Vec3.ZERO;
        double raio;
        final Set<UUID> vendo = new HashSet<>();
        long proximoFragmento;
    }

    private static final Ativo[] CANAIS = {new Ativo(), new Ativo()};
    private static boolean chapeuLigado = true;

    public static final int ESCOLHA_TICKS = 40 * 20;
    public static final double ESCOLHA_RAIO = 96.0;

    public static boolean ativo() {
        return CANAIS[0].dim != null;
    }

    // ------------------------------------------------------------------ comandos

    private static final SuggestionProvider<CommandSourceStack> SUG_CASAS =
            (c, b) -> SharedSuggestionProvider.suggest(CeuPayload.CASAS, b);
    private static final String[][] CORES_LUA = {
            {"sangue", "c8102e"}, {"roxa", "8a3cff"}, {"dourada", "ffc23a"}, {"verde", "3ddc6a"},
            {"azul", "3a8bff"}, {"branca", "e8ecff"}, {"rosa", "ff6ab5"}};
    private static final SuggestionProvider<CommandSourceStack> SUG_CORES = (c, b) -> {
        for (String[] cor : CORES_LUA) b.suggest(cor[0]);
        b.suggest("#c8102e");
        return b.buildFuture();
    };

    @SubscribeEvent
    public static void comandos(RegisterCommandsEvent ev) {
        LiteralArgumentBuilder<CommandSourceStack> evento = Commands.literal("evento").requires(s -> s.hasPermission(2));
        evento.then(simples("estrelas", CeuPayload.ESTRELAS));
        evento.then(simples("cometa", CeuPayload.COMETA));
        evento.then(simples("fenda", CeuPayload.FENDA));
        evento.then(simples("lanternas", CeuPayload.LANTERNAS));
        evento.then(Commands.literal("aurora")
                .then(Commands.argument("casa", StringArgumentType.word()).suggests(SUG_CASAS)
                        .executes(c -> aurora(c, MIN_PADRAO[1], 0))
                        .then(Commands.argument("minutos", IntegerArgumentType.integer(1, 120))
                                .executes(c -> aurora(c, IntegerArgumentType.getInteger(c, "minutos"), 0))
                                .then(Commands.argument("raio", IntegerArgumentType.integer(16, 100000))
                                        .executes(c -> aurora(c, IntegerArgumentType.getInteger(c, "minutos"),
                                                IntegerArgumentType.getInteger(c, "raio")))))));
        evento.then(Commands.literal("lua")
                .executes(c -> lua(c, "sangue", MIN_PADRAO[2], 0))
                .then(Commands.argument("cor", StringArgumentType.word()).suggests(SUG_CORES)
                        .executes(c -> lua(c, StringArgumentType.getString(c, "cor"), MIN_PADRAO[2], 0))
                        .then(Commands.argument("minutos", IntegerArgumentType.integer(1, 120))
                                .executes(c -> lua(c, StringArgumentType.getString(c, "cor"),
                                        IntegerArgumentType.getInteger(c, "minutos"), 0))
                                .then(Commands.argument("raio", IntegerArgumentType.integer(16, 100000))
                                        .executes(c -> lua(c, StringArgumentType.getString(c, "cor"),
                                                IntegerArgumentType.getInteger(c, "minutos"),
                                                IntegerArgumentType.getInteger(c, "raio")))))));
        evento.then(Commands.literal("taca")
                .then(Commands.argument("velmore", IntegerArgumentType.integer(0, 1_000_000))
                        .then(Commands.argument("phoenix", IntegerArgumentType.integer(0, 1_000_000))
                                .then(Commands.argument("drakoria", IntegerArgumentType.integer(0, 1_000_000))
                                        .then(Commands.argument("draven", IntegerArgumentType.integer(0, 1_000_000))
                                                .executes(c -> taca(c, 0))
                                                .then(Commands.argument("raio", IntegerArgumentType.integer(16, 100000))
                                                        .executes(c -> taca(c, IntegerArgumentType.getInteger(c, "raio")))))))));
        evento.then(Commands.literal("casa")
                .then(Commands.argument("jogador", EntityArgument.player())
                        .then(Commands.argument("casa", StringArgumentType.word()).suggests(SUG_CASAS)
                                .executes(c -> {
                                    ServerPlayer alvo = EntityArgument.getPlayer(c, "jogador");
                                    String casa = StringArgumentType.getString(c, "casa").toLowerCase(java.util.Locale.ROOT);
                                    if (CeuPayload.indiceCasa(casa) < 0) return erroCasa(c);
                                    iniciarEscolha(alvo, casa);
                                    c.getSource().sendSuccess(() -> Component.literal("✦ Céu do Chapéu Seletor para "
                                            + alvo.getGameProfile().getName() + " (" + casa + "). A casa dele não mudou.")
                                            .withStyle(ChatFormatting.LIGHT_PURPLE), true);
                                    return 1;
                                }))));
        evento.then(Commands.literal("chapeu")
                .then(Commands.literal("on").executes(c -> chapeu(c, true)))
                .then(Commands.literal("off").executes(c -> chapeu(c, false)))
                .executes(c -> {
                    c.getSource().sendSuccess(() -> Component.literal("Céu automático do Chapéu Seletor: "
                            + (chapeuLigado ? "LIGADO" : "DESLIGADO")).withStyle(ChatFormatting.GRAY), false);
                    return 1;
                }));
        ev.getDispatcher().register(Commands.literal("rp")
                .then(Commands.literal("admin").requires(s -> s.hasPermission(2)).then(evento)));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> simples(String nome, int tipo) {
        return Commands.literal(nome)
                .executes(c -> iniciarCmd(c, tipo, MIN_PADRAO[tipo], 0, -1, 0, new int[4]))
                .then(Commands.argument("minutos", IntegerArgumentType.integer(1, 120))
                        .executes(c -> iniciarCmd(c, tipo, IntegerArgumentType.getInteger(c, "minutos"), 0, -1, 0, new int[4]))
                        .then(Commands.argument("raio", IntegerArgumentType.integer(16, 100000))
                                .executes(c -> iniciarCmd(c, tipo, IntegerArgumentType.getInteger(c, "minutos"),
                                        IntegerArgumentType.getInteger(c, "raio"), -1, 0, new int[4]))));
    }

    private static int erroCasa(CommandContext<CommandSourceStack> c) {
        c.getSource().sendFailure(Component.literal("Casa inválida. Use: velmore, phoenix, drakoria ou draven."));
        return 0;
    }

    private static int aurora(CommandContext<CommandSourceStack> c, int min, int raio) {
        int casa = CeuPayload.indiceCasa(StringArgumentType.getString(c, "casa").toLowerCase(java.util.Locale.ROOT));
        if (casa < 0) return erroCasa(c);
        return iniciarCmd(c, CeuPayload.AURORA, min, raio, casa, 0, new int[4]);
    }

    private static int lua(CommandContext<CommandSourceStack> c, String cor, int min, int raio) {
        Integer rgb = null;
        for (String[] k : CORES_LUA) if (k[0].equalsIgnoreCase(cor)) rgb = Integer.parseInt(k[1], 16);
        if (rgb == null) {
            String h = cor.startsWith("#") ? cor.substring(1) : cor;
            if (h.matches("[0-9a-fA-F]{6}")) rgb = Integer.parseInt(h, 16);
        }
        if (rgb == null) {
            c.getSource().sendFailure(Component.literal("Cor inválida. Use sangue, roxa, dourada, verde, azul, branca, rosa ou #rrggbb."));
            return 0;
        }
        return iniciarCmd(c, CeuPayload.LUA, min, raio, -1, rgb, new int[4]);
    }

    private static int taca(CommandContext<CommandSourceStack> c, int raio) {
        int[] p = {IntegerArgumentType.getInteger(c, "velmore"), IntegerArgumentType.getInteger(c, "phoenix"),
                IntegerArgumentType.getInteger(c, "drakoria"), IntegerArgumentType.getInteger(c, "draven")};
        int venc = 0;
        for (int i = 1; i < 4; i++) if (p[i] > p[venc]) venc = i;
        return iniciarCmd(c, CeuPayload.TACA, MIN_PADRAO[CeuPayload.TACA], raio, venc, 0, p);
    }

    private static int chapeu(CommandContext<CommandSourceStack> c, boolean on) {
        chapeuLigado = on;
        c.getSource().sendSuccess(() -> Component.literal("Céu automático do Chapéu Seletor "
                + (on ? "LIGADO" : "DESLIGADO") + ".").withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return 1;
    }

    private static int iniciarCmd(CommandContext<CommandSourceStack> c, int tipo, int minutos, int raio,
                                  int casa, int cor, int[] pontos) {
        CommandSourceStack src = c.getSource();
        EclipseServer.parar(src.getServer());
        pararCanal(src.getServer(), 0);
        ServerLevel lv = src.getLevel();
        Ativo a = CANAIS[0];
        a.dim = lv.dimension();
        a.centro = src.getPosition();
        a.raio = raio;
        a.proximoFragmento = 0;
        a.dados = new CeuPayload(0, tipo, lv.getGameTime(), minutos * 60 * 20, casa, cor, pontos, "");
        tick(src.getServer(), 0);
        String onde = raio > 0 ? "até " + raio + " blocos de você" : "na dimensão inteira";
        String extra = casa >= 0 && tipo == CeuPayload.AURORA ? " (" + CeuPayload.CASAS[casa] + ")" : "";
        src.sendSuccess(() -> Component.literal("✦ " + NOMES[tipo] + extra + " começou: " + minutos + " min, " + onde
                + ". Para acabar: /rp admin evento parar").withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return 1;
    }

    // ------------------------------------------------------------------ Chapéu Seletor

    /** chamado por {@code Casas} quando alguém ganha uma casa (o chapéu gritou). */
    public static void escolhido(ServerPlayer p, String casa) {
        if (!chapeuLigado) return;
        // (5.78.47) o mixin do Chapéu e a troca de tag podem avisar o mesmo momento: 1 vez só
        long agora = p.serverLevel().getGameTime();
        String chave = p.getUUID() + ":" + casa;
        Long ultimo = ULTIMA_ESCOLHA.get(chave);
        if (ultimo != null && agora - ultimo < 200) return;
        ULTIMA_ESCOLHA.put(chave, agora);
        iniciarEscolha(p, casa);
    }

    private static final java.util.Map<String, Long> ULTIMA_ESCOLHA = new java.util.HashMap<>();

    private static void iniciarEscolha(ServerPlayer p, String casa) {
        int idx = CeuPayload.indiceCasa(casa);
        if (idx < 0) return;
        pararCanal(p.server, 1);
        Ativo a = CANAIS[1];
        a.dim = p.level().dimension();
        a.centro = p.position();
        a.raio = ESCOLHA_RAIO;
        a.dados = new CeuPayload(1, CeuPayload.ESCOLHA, p.serverLevel().getGameTime(), ESCOLHA_TICKS, idx, 0, new int[4],
                p.getGameProfile().getName());
        tick(p.server, 1);
    }

    // ------------------------------------------------------------------ andamento

    /** para tudo (o "/rp admin evento parar" do eclipse chama aqui também). */
    public static void pararTudo(MinecraftServer srv) {
        pararCanal(srv, 0);
        pararCanal(srv, 1);
    }

    /** o eclipse começou: o evento do adm (canal 0) para. */
    public static void pararEventoAdm(MinecraftServer srv) {
        pararCanal(srv, 0);
    }

    private static void pararCanal(MinecraftServer srv, int canal) {
        Ativo a = CANAIS[canal];
        if (srv != null) for (UUID id : a.vendo) {
            ServerPlayer p = srv.getPlayerList().getPlayer(id);
            if (p != null) PacketDistributor.sendToPlayer(p, CeuPayload.parar(canal));
        }
        a.vendo.clear();
        a.dim = null;
        a.dados = null;
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post e) {
        MinecraftServer srv = e.getServer();
        if (srv.getTickCount() % 20 != 0) return;
        for (int canal = 0; canal < 2; canal++) {
            if (CANAIS[canal].dim == null) continue;
            try {
                tick(srv, canal);
            } catch (RuntimeException erro) {
                RPTagMod.LOGGER.warn("RP Tag: evento do céu encerrado por erro", erro);
                pararCanal(srv, canal);
            }
        }
    }

    private static void tick(MinecraftServer srv, int canal) {
        Ativo a = CANAIS[canal];
        ServerLevel lv = srv.getLevel(a.dim);
        if (lv == null || a.dados == null || lv.getGameTime() > a.dados.inicio() + a.dados.duracao()) {
            pararCanal(srv, canal);
            return;
        }
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
            boolean dentro = p.level() == lv && (a.raio <= 0 || p.position().distanceToSqr(a.centro) <= a.raio * a.raio);
            boolean ja = a.vendo.contains(p.getUUID());
            if (dentro && !ja) {
                a.vendo.add(p.getUUID());
                PacketDistributor.sendToPlayer(p, a.dados);
            } else if (!dentro && ja) {
                a.vendo.remove(p.getUUID());
                PacketDistributor.sendToPlayer(p, CeuPayload.parar(canal));
            }
        }
        if (canal == 0 && a.dados.tipo() == CeuPayload.ESTRELAS) fragmentos(lv, a);
    }

    /** na fase "Fragmentos" (62% a 86%) cai um Fragmento de Estrela perto de alguém a cada ~8 s. */
    private static void fragmentos(ServerLevel lv, Ativo a) {
        float p = (lv.getGameTime() - a.dados.inicio()) / (float) a.dados.duracao();
        if (p < 0.62F || p > 0.86F || lv.getGameTime() < a.proximoFragmento || a.vendo.isEmpty()) return;
        a.proximoFragmento = lv.getGameTime() + 140 + lv.random.nextInt(60);
        UUID[] ids = a.vendo.toArray(new UUID[0]);
        ServerPlayer alvo = lv.getServer().getPlayerList().getPlayer(ids[lv.random.nextInt(ids.length)]);
        if (alvo == null || alvo.level() != lv) return;
        double ang = lv.random.nextDouble() * Math.PI * 2;
        double dist = 10 + lv.random.nextDouble() * 22;
        int x = (int) Math.floor(alvo.getX() + Math.cos(ang) * dist);
        int z = (int) Math.floor(alvo.getZ() + Math.sin(ang) * dist);
        if (!lv.hasChunkAt(new BlockPos(x, 0, z))) return;
        int y = lv.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        ItemEntity item = new ItemEntity(lv, x + 0.5, y + 0.2, z + 0.5,
                new ItemStack(RPTagMod.FRAGMENTO_ESTRELA.get()), 0, 0.1, 0);
        item.setGlowingTag(true);
        item.setUnlimitedLifetime();
        lv.addFreshEntity(item);
        lv.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, x + 0.5, y + 1.0, z + 0.5, 40, 0.3, 1.5, 0.3, 0.05);
        lv.sendParticles(net.minecraft.core.particles.ParticleTypes.FIREWORK, x + 0.5, y + 0.5, z + 0.5, 25, 0.2, 0.2, 0.2, 0.15);
        lv.playSound(null, x + 0.5, y, z + 0.5, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.AMBIENT, 1.2F, 1.4F);
        lv.playSound(null, x + 0.5, y, z + 0.5, SoundEvents.FIREWORK_ROCKET_TWINKLE_FAR, SoundSource.AMBIENT, 1.5F, 1.0F);
    }

    @SubscribeEvent
    public static void saiu(PlayerEvent.PlayerLoggedOutEvent e) {
        for (Ativo a : CANAIS) a.vendo.remove(e.getEntity().getUUID());
    }

    private CeuServer() {}
}
