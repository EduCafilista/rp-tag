package dev.rptag.relic;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

/**
 * (5.78.19) Comandos das Sete Runas do Sol (`/runa ...`):
 * - `/runa kit [alvo]` -> pesquisa todas as 7, equipa no Porta-Runas Solar e zera recargas (pronto pra testar em 1 segundo!)
 * - `/runa altar` -> constrói o Santuário circular das 7 Runas do Sol no mapa para testar o minigame das constelações e o RP!
 * - `/runa dar [alvo] [runa|todas]`
 * - `/runa pesquisar [alvo] [runa|todas]`
 * - `/runa esquecer [alvo] [runa|todas]`
 * - `/runa equipar [alvo] [runa|todas]`
 * - `/runa desequipar [alvo] [runa|todas]`
 * - `/runa recarga [alvo]`
 * - `/runa status [alvo]`
 */
@EventBusSubscriber(modid = Relic.MODID)
public final class RuneCommand {
    private static final SuggestionProvider<CommandSourceStack> SUGGEST = (c, b) -> SharedSuggestionProvider.suggest(
            Stream.concat(Stream.of("todas"), Arrays.stream(Rune.ALL).map(r -> r.slug)), b);

    private static List<Rune> parse(String s) {
        if ("todas".equalsIgnoreCase(s) || "all".equalsIgnoreCase(s)) return List.of(Rune.ALL);
        for (Rune r : Rune.ALL) if (r.slug.equalsIgnoreCase(s) || r.name().equalsIgnoreCase(s)) return List.of(r);
        return List.of();
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent ev) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("runa").requires(s -> s.hasPermission(2))
                .then(Commands.literal("kit")
                        .executes(c -> kit(c.getSource(), c.getSource().getPlayerOrException()))
                        .then(Commands.argument("alvo", EntityArgument.player())
                                .executes(c -> kit(c.getSource(), EntityArgument.getPlayer(c, "alvo")))))
                .then(Commands.literal("altar")
                        .executes(c -> altar(c.getSource(), c.getSource().getPlayerOrException())))
                .then(Commands.literal("dar")
                        .executes(c -> give(c.getSource(), c.getSource().getPlayerOrException(), List.of(Rune.ALL)))
                        .then(Commands.argument("alvo", EntityArgument.player())
                                .executes(c -> give(c.getSource(), EntityArgument.getPlayer(c, "alvo"), List.of(Rune.ALL)))
                                .then(Commands.argument("runa", StringArgumentType.word()).suggests(SUGGEST)
                                        .executes(c -> give(c.getSource(), EntityArgument.getPlayer(c, "alvo"),
                                                parse(StringArgumentType.getString(c, "runa")))))))
                .then(Commands.literal("pesquisar")
                        .executes(c -> set(c.getSource(), c.getSource().getPlayerOrException(), List.of(Rune.ALL), true))
                        .then(Commands.argument("alvo", EntityArgument.player())
                                .executes(c -> set(c.getSource(), EntityArgument.getPlayer(c, "alvo"), List.of(Rune.ALL), true))
                                .then(Commands.argument("runa", StringArgumentType.word()).suggests(SUGGEST)
                                        .executes(c -> set(c.getSource(), EntityArgument.getPlayer(c, "alvo"),
                                                parse(StringArgumentType.getString(c, "runa")), true)))))
                .then(Commands.literal("esquecer")
                        .executes(c -> set(c.getSource(), c.getSource().getPlayerOrException(), List.of(Rune.ALL), false))
                        .then(Commands.argument("alvo", EntityArgument.player())
                                .executes(c -> set(c.getSource(), EntityArgument.getPlayer(c, "alvo"), List.of(Rune.ALL), false))
                                .then(Commands.argument("runa", StringArgumentType.word()).suggests(SUGGEST)
                                        .executes(c -> set(c.getSource(), EntityArgument.getPlayer(c, "alvo"),
                                                parse(StringArgumentType.getString(c, "runa")), false)))))
                .then(Commands.literal("equipar")
                        .executes(c -> equip(c.getSource(), c.getSource().getPlayerOrException(), List.of(Rune.ALL), true))
                        .then(Commands.argument("alvo", EntityArgument.player())
                                .executes(c -> equip(c.getSource(), EntityArgument.getPlayer(c, "alvo"), List.of(Rune.ALL), true))
                                .then(Commands.argument("runa", StringArgumentType.word()).suggests(SUGGEST)
                                        .executes(c -> equip(c.getSource(), EntityArgument.getPlayer(c, "alvo"),
                                                parse(StringArgumentType.getString(c, "runa")), true)))))
                .then(Commands.literal("desequipar")
                        .executes(c -> equip(c.getSource(), c.getSource().getPlayerOrException(), List.of(Rune.ALL), false))
                        .then(Commands.argument("alvo", EntityArgument.player())
                                .executes(c -> equip(c.getSource(), EntityArgument.getPlayer(c, "alvo"), List.of(Rune.ALL), false))
                                .then(Commands.argument("runa", StringArgumentType.word()).suggests(SUGGEST)
                                        .executes(c -> equip(c.getSource(), EntityArgument.getPlayer(c, "alvo"),
                                                parse(StringArgumentType.getString(c, "runa")), false)))))
                .then(Commands.literal("recarga")
                        .executes(c -> cd(c.getSource(), c.getSource().getPlayerOrException()))
                        .then(Commands.argument("alvo", EntityArgument.player())
                                .executes(c -> cd(c.getSource(), EntityArgument.getPlayer(c, "alvo")))))
                .then(Commands.literal("status")
                        .executes(c -> status(c.getSource(), c.getSource().getPlayerOrException()))
                        .then(Commands.argument("alvo", EntityArgument.player())
                                .executes(c -> status(c.getSource(), EntityArgument.getPlayer(c, "alvo")))));
        ev.getDispatcher().register(root);
    }

    private static int kit(CommandSourceStack src, ServerPlayer sp) {
        sp.setData(RelicAttachments.RESEARCH.get(), 0x7F);
        if (RelicSlots.hasCurios()) {
            // (5.78.34) com Curios: entrega os itens para o jogador por no slot de Runas
            for (Rune r : Rune.ALL) if (!RelicSlots.isEquipped(sp, r)) {
                ItemStack st = new ItemStack(r.item());
                if (!sp.getInventory().add(st)) sp.drop(st, false);
            }
        } else sp.setData(RelicAttachments.EQUIPPED.get(), 0x7F);
        RuneLogic.clearCooldowns(sp);
        src.sendSuccess(() -> Component.translatable("msg.rune.cmd_kit", sp.getDisplayName()).withStyle(ChatFormatting.GOLD), true);
        return 7;
    }

    private static int altar(CommandSourceStack src, ServerPlayer sp) {
        RuneLogic.buildAltar(sp);
        src.sendSuccess(() -> Component.translatable("msg.rune.cmd_altar").withStyle(ChatFormatting.GOLD), true);
        return 1;
    }

    private static int give(CommandSourceStack src, ServerPlayer sp, List<Rune> rs) {
        for (Rune r : rs) {
            ItemStack st = new ItemStack(r.item());
            if (!sp.getInventory().add(st)) sp.drop(st, false);
        }
        if (rs.size() == Rune.ALL.length) { // (5.78.21) "todas" entrega também o Oitavo Selo
            ItemStack seal = new ItemStack(RelicItems.SEAL.get());
            if (!sp.getInventory().add(seal)) sp.drop(seal, false);
        }
        src.sendSuccess(() -> Component.translatable("msg.rune.cmd_give", sp.getDisplayName()), true);
        return rs.size();
    }

    private static int set(CommandSourceStack src, ServerPlayer sp, List<Rune> rs, boolean on) {
        int b = sp.getData(RelicAttachments.RESEARCH.get());
        for (Rune r : rs) b = on ? (b | r.bit()) : (b & ~r.bit());
        sp.setData(RelicAttachments.RESEARCH.get(), b);
        src.sendSuccess(() -> Component.translatable(on ? "msg.rune.cmd_on" : "msg.rune.cmd_off", sp.getDisplayName()), true);
        return rs.size();
    }

    private static int equip(CommandSourceStack src, ServerPlayer sp, List<Rune> rs, boolean on) {
        if (RelicSlots.hasCurios() && on) {
            src.sendFailure(Component.literal("Com o Curios instalado as runas são relíquias: use /runa dar e o jogador põe no slot de Runas."));
            return 0;
        }
        for (Rune r : rs) RelicSlots.setNativeEquipped(sp, r, on);
        src.sendSuccess(() -> Component.translatable(on ? "msg.rune.cmd_equip_on" : "msg.rune.cmd_equip_off", sp.getDisplayName()), true);
        return rs.size();
    }

    private static int cd(CommandSourceStack src, ServerPlayer sp) {
        RuneLogic.clearCooldowns(sp);
        src.sendSuccess(() -> Component.translatable("msg.rune.cmd_cd", sp.getDisplayName()), true);
        return 1;
    }

    private static int status(CommandSourceStack src, ServerPlayer sp) {
        StringBuilder sb = new StringBuilder("§6☀ Runas de ").append(sp.getScoreboardName()).append("§7 (Curios: ")
                .append(RelicSlots.hasCurios() ? "§aativo" : "§eporta-runas interno").append("§7):");
        for (Rune r : Rune.ALL) {
            boolean res = RuneLogic.researched(sp, r);
            boolean eq = RelicSlots.isEquipped(sp, r);
            sb.append("\n §e").append(r.roman).append(". ").append(r.slug)
                    .append(" §7— ").append(res ? "§aPesquisada" : "§cPendente")
                    .append(" §7| ").append(eq ? "§6Equipada" : "§8Guardada");
        }
        if (RelicSlots.hasSolarCrown(sp)) {
            sb.append("\n §6§l✦ COROA SOLAR ATIVA (7/7): §e+2 corações, Resistência ao Fogo e -15% de recarga!");
        }
        String msg = sb.toString();
        src.sendSuccess(() -> Component.literal(msg), false);
        return 1;
    }

    private RuneCommand() {}
}
