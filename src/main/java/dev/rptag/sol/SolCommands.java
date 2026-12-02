package dev.rptag.sol;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Collection;
import java.util.List;

/**
 * /modo iluminacao|sculk|sculk2|off [jogadores]   (OP)
 * /avisar sol|sculk|libertacao <mensagem>         (OP) aviso em tela cheia para todos
 */
@EventBusSubscriber(modid = Sol.MODID)
public final class SolCommands {
    private static final List<String> MODES = List.of("iluminacao", "sculk", "sculk2", "off");
    private static final List<String> STYLES = List.of("sol", "sculk", "libertacao");

    @SubscribeEvent
    public static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("modo").requires(s -> s.hasPermission(2))
                .then(Commands.argument("modo", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(MODES, b))
                        .executes(c -> mode(c, List.of(c.getSource().getPlayerOrException())))
                        .then(Commands.argument("alvos", EntityArgument.players()).executes(c -> mode(c, EntityArgument.getPlayers(c, "alvos"))))));
        e.getDispatcher().register(Commands.literal("avisar").requires(s -> s.hasPermission(2))
                .then(Commands.argument("estilo", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(STYLES, b))
                        .then(Commands.argument("mensagem", StringArgumentType.greedyString()).executes(SolCommands::announce))));
    }

    private static int mode(CommandContext<CommandSourceStack> c, Collection<ServerPlayer> targets) {
        String m = StringArgumentType.getString(c, "modo").toLowerCase();
        int v = switch (m) {
            case "iluminacao", "iluminação" -> SolAttachments.ILUMINACAO;
            case "sculk" -> SolAttachments.SCULK;
            case "sculk2" -> SolAttachments.SCULK2;
            case "off" -> SolAttachments.NONE;
            default -> -1;
        };
        if (v < 0) { c.getSource().sendFailure(Component.literal("Modos: " + String.join(", ", MODES))); return 0; }
        for (ServerPlayer p : targets) SolLogic.setMode(p, v);
        c.getSource().sendSuccess(() -> Component.translatable("msg.sol.mode_set", m, targets.size()), true);
        return targets.size();
    }

    private static int announce(CommandContext<CommandSourceStack> c) {
        int style = switch (StringArgumentType.getString(c, "estilo").toLowerCase()) {
            case "sol" -> AnnouncePayload.SOL;
            case "sculk" -> AnnouncePayload.SCULK;
            case "libertacao", "libertação" -> AnnouncePayload.LIBERTACAO;
            default -> -1;
        };
        if (style < 0) { c.getSource().sendFailure(Component.literal("Estilos: " + String.join(", ", STYLES))); return 0; }
        PacketDistributor.sendToAllPlayers(new AnnouncePayload(style, StringArgumentType.getString(c, "mensagem"), style == AnnouncePayload.SCULK ? 200 : 220));
        return 1;
    }

    private SolCommands() {}
}
