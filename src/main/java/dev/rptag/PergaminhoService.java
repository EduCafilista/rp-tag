package dev.rptag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * (5.78.41) O LADO DO SERVIDOR DO PERGAMINHO (era o TabletService).
 *
 * <ul>
 *   <li>entrega um pergaminho para cada jogador (uma vez; quem tinha o tablet recebe também);</li>
 *   <li>abre o próprio (para escrever) ou o de outro (só leitura, e só se ele já selou);</li>
 *   <li>monta o Mural dos alunos com todos os pergaminhos selados;</li>
 *   <li>comandos: {@code /pergaminho}, {@code /pergaminho dar|ver|liberar}, {@code /mural}.</li>
 * </ul>
 */
@EventBusSubscriber(modid = RPTagMod.MODID)
public final class PergaminhoService {
    private static final Map<UUID, Integer> LAST_OPEN = new HashMap<>();
    private static final Map<UUID, Integer> LAST_MURAL = new HashMap<>();
    private static final Map<UUID, int[]> UPDATE_BUDGETS = new HashMap<>();

    private PergaminhoService() {}

    // ------------------------------------------------------------------ o item

    public static boolean tryGive(ServerPlayer player) {
        RPWorldData data = RPWorldData.get(player.server);
        if (temProprio(player)) {
            marcarEntregue(data, player);
            return true;
        }
        ItemStack pergaminho = novo(player);
        if (player.getInventory().add(pergaminho)) {
            FichaRegistro sheet = data.getFicha(player.getUUID());
            if (!sheet.entregue()) {
                data.setFicha(player.getUUID(), sheet.comEntregue());
                player.sendSystemMessage(Component.literal("Você recebeu o ").withStyle(ChatFormatting.GRAY)
                        .append(Component.literal("Pergaminho do Aluno").withStyle(ChatFormatting.GOLD))
                        .append(Component.literal(" — clique direito para escrever a sua história.").withStyle(ChatFormatting.GRAY)));
            }
            return true;
        }
        player.sendSystemMessage(Component.literal("Libere um espaço no inventário e use /pergaminho para receber o seu.")
                .withStyle(ChatFormatting.YELLOW));
        return false;
    }

    private static void marcarEntregue(RPWorldData data, ServerPlayer player) {
        FichaRegistro sheet = data.getFicha(player.getUUID());
        if (!sheet.entregue()) {
            data.setFicha(player.getUUID(), sheet.comEntregue());
        }
    }

    public static ItemStack novo(ServerPlayer dono) {
        ItemStack stack = new ItemStack(RPTagMod.PERGAMINHO.get());
        PergaminhoItem.batizar(stack, dono.getUUID(), dono.getGameProfile().getName());
        return stack;
    }

    public static boolean temProprio(ServerPlayer player) {
        return !proprio(player).isEmpty();
    }

    public static ItemStack proprio(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(RPTagMod.PERGAMINHO.get()) && PergaminhoItem.ehDo(stack, player.getUUID())) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    public static boolean personaLocked(ServerPlayer player) {
        if (!RPWorldData.get(player.server).hasConfirmedFicha(player.getUUID())) return false;
        player.sendSystemMessage(Component.literal("Seu pergaminho já foi selado. Peça a um administrador para liberar e edite pelo pergaminho.")
                .withStyle(ChatFormatting.YELLOW));
        return true;
    }

    // ------------------------------------------------------------------ abrir

    private static boolean cedoDemais(ServerPlayer player) {
        int now = player.server.getTickCount();
        Integer last = LAST_OPEN.get(player.getUUID());
        if (last != null && now - last < 5) return true;
        LAST_OPEN.put(player.getUUID(), now);
        return false;
    }

    /** abre o pergaminho de QUEM É O DONO do item na mão. */
    public static void open(ServerPlayer player, ItemStack stack) {
        if (cedoDemais(player)) return;
        if (stack == null || !stack.is(RPTagMod.PERGAMINHO.get())) {
            send(player, player.getUUID(), player.getGameProfile().getName(), -1, true, false, "");
            return;
        }
        UUID dono = PergaminhoItem.dono(stack);
        if (dono == null) {
            PergaminhoItem.batizar(stack, player.getUUID(), player.getGameProfile().getName());
            dono = player.getUUID();
        }
        if (!dono.equals(player.getUUID())) {
            abrirDeOutroSemLimite(player, dono, PergaminhoItem.donoNome(stack));
            return;
        }
        send(player, dono, player.getGameProfile().getName(), -1, true, false, "");
    }

    /** clicou em outro jogador (ou num cartão do Mural): lê o pergaminho dele. */
    public static void abrirDeOutro(ServerPlayer viewer, UUID alvo, String nome) {
        if (cedoDemais(viewer)) return;
        abrirDeOutroSemLimite(viewer, alvo, nome);
    }

    private static void abrirDeOutroSemLimite(ServerPlayer viewer, UUID alvo, String nome) {
        if (alvo.equals(viewer.getUUID())) {
            send(viewer, alvo, viewer.getGameProfile().getName(), -1, true, false, "");
            return;
        }
        RPWorldData dados = RPWorldData.get(viewer.server);
        FichaRegistro ficha = dados.getFichaDireto(alvo);
        String quem = nome == null || nome.isBlank() ? nomeDe(viewer, alvo) : nome;
        if (ficha == null || ficha.confirmada() == null) {
            viewer.displayClientMessage(Component.literal((quem.isBlank() ? "Essa pessoa" : quem)
                    + " ainda não selou o pergaminho.").withStyle(ChatFormatting.GOLD), true);
            return;
        }
        send(viewer, alvo, quem, -1, true, false, "");
    }

    /**
     * Manda o pergaminho do DONO para quem está abrindo. De outra pessoa vai sempre só leitura.
     * Antes, se o dono estiver online, a casa dele é atualizada (é o Chapéu Seletor que manda).
     */
    private static void send(ServerPlayer viewer, UUID donoId, String donoNome, int request, boolean open,
            boolean adminRead, String error) {
        RPWorldData dados = RPWorldData.get(viewer.server);
        ServerPlayer donoOnline = viewer.server.getPlayerList().getPlayer(donoId);
        if (donoOnline != null) {
            lembrarCasa(donoOnline);
        }
        FichaRegistro sheet = dados.getFicha(donoId);
        boolean deOutro = !donoId.equals(viewer.getUUID());
        boolean readOnly = adminRead || deOutro || !sheet.podeEditar();
        String nome = (donoNome == null || donoNome.isBlank()) ? nomeDe(viewer, donoId) : donoNome;
        PacketDistributor.sendToPlayer(viewer, new PergaminhoSyncPayload(donoId, request, sheet,
                readOnly, open, false, error, nome, deOutro));
    }

    /** guarda no pergaminho a casa atual do jogador (para aparecer mesmo com ele offline). */
    public static void lembrarCasa(ServerPlayer player) {
        try {
            String casa = Casas.casaDe(player);
            RPWorldData dados = RPWorldData.get(player.server);
            FichaRegistro f = dados.getFichaDireto(player.getUUID());
            if (f == null) {
                if (casa == null) return;
                f = dados.getFicha(player.getUUID());
            }
            FichaRegistro novo = f.comCasa(casa == null ? "" : casa);
            if (novo != f) dados.setFicha(player.getUUID(), novo);
        } catch (RuntimeException erro) {
            RPTagMod.LOGGER.warn("RP Tag: casa do pergaminho não guardada", erro);
        }
    }

    private static String nomeDe(ServerPlayer quem, UUID id) {
        ServerPlayer online = quem.server.getPlayerList().getPlayer(id);
        if (online != null) {
            return online.getGameProfile().getName();
        }
        FichaRegistro f = RPWorldData.get(quem.server).getFichaDireto(id);
        if (f != null && f.confirmada() != null && !f.confirmada().nome().isBlank()) {
            return f.confirmada().nome();
        }
        Persona persona = RPWorldData.get(quem.server).getPersona(id);
        return (persona == null || persona.name() == null) ? "" : persona.name();
    }

    // ------------------------------------------------------------------ mural

    public static void enviarMural(ServerPlayer viewer) {
        int now = viewer.server.getTickCount();
        Integer last = LAST_MURAL.get(viewer.getUUID());
        if (last != null && now - last < 10) return;
        LAST_MURAL.put(viewer.getUUID(), now);
        for (ServerPlayer p : viewer.server.getPlayerList().getPlayers()) {
            lembrarCasa(p);
        }
        List<MuralPayload.Aluno> alunos = new ArrayList<>();
        RPWorldData.get(viewer.server).todasFichas().forEach((id, f) -> {
            FichaPersonagem c = f.confirmada();
            if (c == null) return;
            boolean online = viewer.server.getPlayerList().getPlayer(id) != null;
            alunos.add(new MuralPayload.Aluno(id, c.nome(), c.idade(), c.ano(), f.casa(),
                    FichaPersonagem.primeiraFrase(c.historia(), 110), f.skinUrl(), online));
        });
        alunos.sort(Comparator.comparing((MuralPayload.Aluno a) -> !a.online())
                .thenComparing(a -> a.nome().toLowerCase(java.util.Locale.ROOT)));
        PacketDistributor.sendToPlayer(viewer, new MuralPayload(
                alunos.size() > MuralPayload.MAX ? alunos.subList(0, MuralPayload.MAX) : alunos));
    }

    // ------------------------------------------------------------------ pacotes

    public static void handlePedido(PergaminhoPedidoPayload packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            try {
                if (!(context.player() instanceof ServerPlayer player)) return;
                switch (packet.tipo()) {
                    case PergaminhoPedidoPayload.MURAL -> enviarMural(player);
                    case PergaminhoPedidoPayload.VER -> abrirDeOutro(player, packet.alvo(), "");
                    case PergaminhoPedidoPayload.MEU -> {
                        if (!cedoDemais(player)) {
                            send(player, player.getUUID(), player.getGameProfile().getName(), -1, true, false, "");
                        }
                    }
                    default -> { }
                }
            } catch (RuntimeException erro) {
                RPTagMod.LOGGER.warn("RP Tag: pedido do pergaminho ignorado", erro);
            }
        });
    }

    /** a skin que o jogador está usando quando escreve fica guardada no pergaminho. */
    public static void handleSkin(FichaSkinPayload packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            try {
                if (!(context.player() instanceof ServerPlayer player)) return;
                if (!SkinFicha.urlValida(packet.url()) || !SkinFicha.modeloValido(packet.modelo())) return;
                RPWorldData data = RPWorldData.get(player.server);
                FichaRegistro ficha = data.getFicha(player.getUUID());
                if (!ficha.podeEditar()) return;
                data.setFicha(player.getUUID(), ficha.comSkin(packet.url(), packet.modelo()));
            } catch (RuntimeException erro) {
                RPTagMod.LOGGER.warn("RP Tag: skin do pergaminho ignorada (o jogo segue)", erro);
            }
        });
    }

    /** até 20 salvamentos por segundo, para não abrir espaço para flood. */
    private static boolean aceitaUpdate(ServerPlayer player) {
        int tick = player.server.getTickCount();
        int[] b = UPDATE_BUDGETS.computeIfAbsent(player.getUUID(), id -> new int[]{Integer.MIN_VALUE, 0});
        if (b[0] == Integer.MIN_VALUE || tick < b[0] || tick - b[0] >= 20) {
            b[0] = tick;
            b[1] = 0;
        }
        if (b[1] >= 20) return false;
        b[1]++;
        return true;
    }

    public static void handleUpdate(PergaminhoUpdatePayload packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            RPWorldData data = RPWorldData.get(player.server);
            if (!aceitaUpdate(player)) {
                FichaRegistro sheet = data.getFicha(player.getUUID());
                PacketDistributor.sendToPlayer(player, new PergaminhoSyncPayload(player.getUUID(), packet.requestId(), sheet,
                        !sheet.podeEditar(), false, true,
                        "Aguarde um instante. O pergaminho será salvo de novo.",
                        player.getGameProfile().getName(), false));
                return;
            }
            try {
                if (packet.requestId() < 0) throw new IllegalArgumentException("Pedido inválido.");
                FichaRegistro sheet = data.getFicha(player.getUUID())
                        .atualizar(packet.respostas(), packet.etapa(), packet.revisao(), packet.confirmar());
                data.setFicha(player.getUUID(), sheet);
                if (packet.confirmar()) {
                    Persona previous = data.getPersona(player.getUUID());
                    ServerEvents.setPersona(player, new Persona(sheet.confirmada().nome(),
                            Integer.parseInt(sheet.confirmada().idade()), previous.desc()));
                    player.sendSystemMessage(Component.literal("Seu pergaminho foi selado. Agora ele aparece no Mural dos alunos.")
                            .withStyle(ChatFormatting.GOLD));
                }
                send(player, player.getUUID(), player.getGameProfile().getName(),
                        packet.requestId(), false, false, "");
            } catch (IllegalArgumentException | IllegalStateException | ArithmeticException exception) {
                send(player, player.getUUID(), player.getGameProfile().getName(),
                        packet.requestId(), false, false, exception.getMessage());
            }
        });
    }

    // ------------------------------------------------------------------ eventos

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        try {
            if (!RPWorldData.get(player.server).getFicha(player.getUUID()).entregue()) {
                tryGive(player);
            }
            lembrarCasa(player);
        } catch (RuntimeException erro) {
            RPTagMod.LOGGER.warn("RP Tag: pergaminho não entregue no login", erro);
        }
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_OPEN.remove(event.getEntity().getUUID());
        LAST_MURAL.remove(event.getEntity().getUUID());
        UPDATE_BUDGETS.remove(event.getEntity().getUUID());
    }

    // ------------------------------------------------------------------ comandos

    @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("mural").executes(ctx -> {
            enviarMural(ctx.getSource().getPlayerOrException());
            return 1;
        }));
        event.getDispatcher().register(Commands.literal("pergaminho").executes(ctx -> {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            tryGive(player);
            ItemStack naMao = player.getMainHandItem().is(RPTagMod.PERGAMINHO.get())
                    ? player.getMainHandItem() : proprio(player);
            open(player, naMao);
            return 1;
        }).then(Commands.literal("ver").requires(s -> s.hasPermission(2))
                .then(Commands.argument("jogador", EntityArgument.player()).executes(ctx -> {
                    ServerPlayer alvo = EntityArgument.getPlayer(ctx, "jogador");
                    send(ctx.getSource().getPlayerOrException(), alvo.getUUID(),
                            alvo.getGameProfile().getName(), -1, true, true, "");
                    return 1;
                })))
        .then(Commands.literal("dar").requires(s -> s.hasPermission(2))
                .then(Commands.argument("jogador", EntityArgument.player())
                        .executes(ctx -> {
                            ServerPlayer alvo = EntityArgument.getPlayer(ctx, "jogador");
                            ItemStack stack = novo(alvo);
                            if (!alvo.getInventory().add(stack)) {
                                alvo.drop(stack, false);
                            }
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    "Pergaminho de " + alvo.getGameProfile().getName() + " entregue."), false);
                            return 1;
                        })
                        .then(Commands.argument("dono", EntityArgument.player()).executes(ctx -> {
                            ServerPlayer alvo = EntityArgument.getPlayer(ctx, "jogador");
                            ServerPlayer dono = EntityArgument.getPlayer(ctx, "dono");
                            ItemStack stack = new ItemStack(RPTagMod.PERGAMINHO.get());
                            PergaminhoItem.batizar(stack, dono.getUUID(), dono.getGameProfile().getName());
                            if (!alvo.getInventory().add(stack)) {
                                alvo.drop(stack, false);
                            }
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    "Pergaminho de " + dono.getGameProfile().getName() + " entregue a "
                                            + alvo.getGameProfile().getName() + "."), false);
                            return 1;
                        }))))
        .then(Commands.literal("liberar").requires(s -> s.hasPermission(2))
                .then(Commands.argument("jogador", EntityArgument.player()).executes(ctx -> {
                    ServerPlayer target = EntityArgument.getPlayer(ctx, "jogador");
                    RPWorldData data = RPWorldData.get(target.server);
                    data.setFicha(target.getUUID(), data.getFicha(target.getUUID()).liberarEdicao());
                    target.sendSystemMessage(Component.literal("Seu pergaminho foi liberado. Abra o pergaminho para editar.")
                            .withStyle(ChatFormatting.GREEN));
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            "Edição liberada para " + target.getGameProfile().getName() + "."), false);
                    send(target, target.getUUID(), target.getGameProfile().getName(), -1, false, false, "");
                    return 1;
                }))));
    }
}
