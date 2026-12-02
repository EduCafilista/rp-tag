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
 * (5.78.23) avisos sol/sculk/libertacao: /rp admin avisar <jogadores> sol|sculk|libertacao <texto>
 */
@EventBusSubscriber(modid = Sol.MODID)
public final class SolCommands {
    private static final List<String> MODES = List.of("iluminacao", "sculk", "sculk2", "off");

    @SubscribeEvent
    public static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("modo").requires(s -> s.hasPermission(2))
                .then(Commands.argument("modo", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(MODES, b))
                        .executes(c -> mode(c, List.of(c.getSource().getPlayerOrException())))
                        .then(Commands.argument("alvos", EntityArgument.players()).executes(c -> mode(c, EntityArgument.getPlayers(c, "alvos"))))));
        // (5.78.23) o /avisar saiu: os avisos sol/sculk/libertacao agora são /rp admin avisar <jogadores> sol|sculk|libertacao <texto>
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


    private SolCommands() {}
}
