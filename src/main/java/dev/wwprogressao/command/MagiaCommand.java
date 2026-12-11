package dev.wwprogressao.command;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.wizardwands.school.PlayerSchool;
import dev.wwprogressao.config.ProgConfig;
import dev.wwprogressao.config.ProgConfig.CategoryDef;
import dev.wwprogressao.config.ProgConfig.PreReq;
import dev.wwprogressao.config.ProgConfig.Requisitos;
import dev.wwprogressao.config.ProgConfig.SpellDef;
import dev.wwprogressao.core.Lessons;
import dev.wwprogressao.core.Lessons.Lesson;
import dev.wwprogressao.core.Msg;
import dev.wwprogressao.core.Progression;
import dev.wwprogressao.core.Progression.Actor;
import dev.wwprogressao.core.Progression.TeachResult;
import dev.wwprogressao.core.Study;
import dev.wwprogressao.data.MagicData;
import dev.wwprogressao.data.MagicData.Teacher;
import dev.wwprogressao.data.MagicData.Turma;
import dev.wwprogressao.data.MagicData.Zone;
import dev.wwprogressao.data.PlayerMagic;
import dev.wwprogressao.data.PlayerMagic.SpellEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * /magia (atalho: /magic). Todas as subcomandos rodam no servidor.
 * Professores sao cadastrados com /magia professor adicionar; admins = permissao "nivel_permissao_admin" da config.
 */
public final class MagiaCommand {
    private MagiaCommand() {}

    // ================================================================== sugestoes

    private static final SuggestionProvider<CommandSourceStack> SPELLS =
            (ctx, b) -> SharedSuggestionProvider.suggest(ProgConfig.get().spellIds(), b);
    private static final SuggestionProvider<CommandSourceStack> CATEGORIES =
            (ctx, b) -> SharedSuggestionProvider.suggest(ProgConfig.get().categoryIds(), b);
    private static final SuggestionProvider<CommandSourceStack> LEVELS =
            (ctx, b) -> SharedSuggestionProvider.suggest(ProgConfig.get().levelIds(), b);
    private static final SuggestionProvider<CommandSourceStack> TURMAS =
            (ctx, b) -> SharedSuggestionProvider.suggest(Progression.ready() ? turmaNames() : List.of(), b);
    private static final SuggestionProvider<CommandSourceStack> ZONES =
            (ctx, b) -> SharedSuggestionProvider.suggest(Progression.ready() ? zoneNames() : List.of(), b);
    private static final SuggestionProvider<CommandSourceStack> ZONE_TYPES =
            (ctx, b) -> SharedSuggestionProvider.suggest(List.of("treino", "biblioteca"), b);
    private static final SuggestionProvider<CommandSourceStack> ITEM_TYPES =
            (ctx, b) -> SharedSuggestionProvider.suggest(List.of("livro", "pergaminho", "manuscrito"), b);

    private static List<String> turmaNames() {
        List<String> l = new ArrayList<>();
        for (Turma t : Progression.data().turmas.values()) l.add(t.nome);
        return l;
    }

    private static List<String> zoneNames() {
        List<String> l = new ArrayList<>();
        for (Zone z : Progression.data().zones.values()) l.add(z.nome);
        return l;
    }

    // ================================================================== utilitarios

    private static CommandSyntaxException fail(String s) {
        return new SimpleCommandExceptionType(Component.literal(s)).create();
    }

    private static LiteralArgumentBuilder<CommandSourceStack> lit(String s) { return Commands.literal(s); }

    private static RequiredArgumentBuilder<CommandSourceStack, String> spellArg() {
        return Commands.argument("feitico", StringArgumentType.word()).suggests(SPELLS);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, GameProfileArgument.Result> profiles(String name) {
        return Commands.argument(name, GameProfileArgument.gameProfile());
    }

    private static SpellDef spell(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String id = StringArgumentType.getString(ctx, "feitico");
        SpellDef d = ProgConfig.get().spell(id);
        if (d == null) throw fail("Feitiço desconhecido: " + id + ". Use /magia feiticos para ver a lista.");
        return d;
    }

    private static Collection<GameProfile> targets(CommandContext<CommandSourceStack> ctx, String name) throws CommandSyntaxException {
        return GameProfileArgument.getGameProfiles(ctx, name);
    }

    private static PlayerMagic pm(GameProfile gp) {
        return Progression.data().player(gp.getId(), gp.getName());
    }

    private static void say(CommandSourceStack src, Component c) { src.sendSystemMessage(c); }

    private static boolean staff(CommandSourceStack src) { return Progression.ready() && Progression.isStaff(src); }

    private static boolean admin(CommandSourceStack src) { return Progression.isAdmin(src); }

    private static void requireTeach(CommandSourceStack src, SpellDef def) throws CommandSyntaxException {
        if (!Progression.canTeach(src, def)) throw fail("Você não tem permissão para ensinar " + def.nome + ".");
    }

    private static void resendCommands(UUID id) {
        ServerPlayer p = Progression.online(id);
        if (p != null && p.getServer() != null) p.getServer().getCommands().sendCommands(p);
    }

    private static void reportTeach(CommandSourceStack src, String who, SpellDef def, TeachResult r) {
        switch (r.outcome()) {
            case OK -> say(src, Msg.ok(who + " aprendeu " + def.nome + "."));
            case ALREADY -> say(src, Msg.info(who + " já conhece " + def.nome + "."));
            case MISSING -> say(src, Msg.err(who + " não pode aprender " + def.nome + ":").append(Progression.missingText(r.missing())));
        }
    }

    // ================================================================== registro

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        LiteralArgumentBuilder<CommandSourceStack> root = lit("magia");

        root.executes(ctx -> help(ctx.getSource()));
        root.then(lit("ajuda").executes(ctx -> help(ctx.getSource())));

        // ---------------- para todos
        root.then(lit("meus").executes(ctx -> {
            ServerPlayer p = ctx.getSource().getPlayerOrException();
            Study.knowledge(Progression.of(p), false, c -> say(ctx.getSource(), c));
            return 1;
        }));
        root.then(lit("info").then(spellArg().executes(ctx -> info(ctx.getSource(), spell(ctx)))));
        root.then(lit("feiticos")
                .executes(ctx -> listSpells(ctx.getSource(), null))
                .then(Commands.argument("categoria", StringArgumentType.word()).suggests(CATEGORIES)
                        .executes(ctx -> listSpells(ctx.getSource(), StringArgumentType.getString(ctx, "categoria")))));
        root.then(lit("pesquisar")
                .executes(ctx -> {
                    Study.research(ctx.getSource().getPlayerOrException(), null);
                    return 1;
                })
                .then(spellArg().executes(ctx -> {
                    Study.research(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "feitico"));
                    return 1;
                })));

        // ---------------- consulta (professores e admins)
        root.then(lit("lista").requires(MagiaCommand::staff)
                .then(profiles("jogadores").executes(ctx -> {
                    for (GameProfile gp : targets(ctx, "jogadores")) Study.knowledge(pm(gp), false, c -> say(ctx.getSource(), c));
                    return 1;
                })));
        root.then(lit("painel").requires(MagiaCommand::staff)
                .then(profiles("jogador").executes(ctx -> {
                    for (GameProfile gp : targets(ctx, "jogador")) Study.knowledge(pm(gp), true, c -> say(ctx.getSource(), c));
                    return 1;
                })));
        root.then(lit("quem").requires(MagiaCommand::staff)
                .then(spellArg().executes(ctx -> who(ctx.getSource(), spell(ctx)))));
        root.then(lit("avaliar").requires(MagiaCommand::staff)
                .then(profiles("jogador").then(spellArg().executes(ctx -> evaluate(ctx)))));

        // ---------------- ensino direto
        root.then(lit("ensinar").requires(MagiaCommand::staff)
                .then(profiles("jogadores").then(spellArg()
                        .executes(ctx -> teach(ctx, false))
                        .then(lit("forcar").requires(MagiaCommand::admin).executes(ctx -> teach(ctx, true))))));
        root.then(lit("esquecer").requires(MagiaCommand::staff)
                .then(profiles("jogadores").then(spellArg().executes(ctx -> {
                    SpellDef def = spell(ctx);
                    requireTeach(ctx.getSource(), def);
                    for (GameProfile gp : targets(ctx, "jogadores")) {
                        boolean had = Progression.forget(pm(gp), def.id, false);
                        say(ctx.getSource(), had ? Msg.ok(gp.getName() + " não conhece mais " + def.nome + ".")
                                : Msg.info(gp.getName() + " não tinha " + def.nome + "."));
                    }
                    return 1;
                }))));
        root.then(lit("categoria").requires(MagiaCommand::admin)
                .then(profiles("jogadores").then(Commands.argument("categoria", StringArgumentType.word()).suggests(CATEGORIES)
                        .executes(ctx -> grantCategory(ctx)))));
        root.then(lit("dominio").requires(MagiaCommand::staff)
                .then(profiles("jogadores").then(spellArg().then(Commands.argument("nivel", StringArgumentType.word()).suggests(LEVELS)
                        .executes(ctx -> setLevel(ctx))))));

        // ---------------- requisitos
        root.then(lit("aprovar").requires(MagiaCommand::staff)
                .then(profiles("jogadores").then(spellArg().executes(ctx -> flag(ctx, "aprovacao", true)))));
        root.then(lit("desaprovar").requires(MagiaCommand::staff)
                .then(profiles("jogadores").then(spellArg().executes(ctx -> flag(ctx, "aprovacao", false)))));
        root.then(lit("autorizar").requires(MagiaCommand::admin)
                .then(profiles("jogadores").then(spellArg().executes(ctx -> flag(ctx, "autorizacao", true)))));
        root.then(lit("revogar").requires(MagiaCommand::admin)
                .then(profiles("jogadores").then(spellArg().executes(ctx -> flag(ctx, "autorizacao", false)))));
        root.then(lit("evento").requires(MagiaCommand::staff)
                .then(lit("adicionar").then(profiles("jogadores").then(Commands.argument("evento", StringArgumentType.word())
                        .executes(ctx -> event(ctx, true)))))
                .then(lit("remover").then(profiles("jogadores").then(Commands.argument("evento", StringArgumentType.word())
                        .executes(ctx -> event(ctx, false))))));
        root.then(lit("ano").requires(MagiaCommand::staff)
                .then(profiles("jogadores").then(Commands.argument("ano", IntegerArgumentType.integer(0, 99))
                        .executes(ctx -> setYear(ctx)))));
        root.then(lit("resetar").requires(MagiaCommand::admin)
                .then(profiles("jogadores").executes(ctx -> reset(ctx))));

        // ---------------- itens de estudo
        root.then(lit("item").requires(MagiaCommand::staff)
                .then(lit("grimorio")
                        .executes(ctx -> giveItem(ctx, "grimorio", null, List.of(ctx.getSource().getPlayerOrException())))
                        .then(Commands.argument("alvos", EntityArgument.players())
                                .executes(ctx -> giveItem(ctx, "grimorio", null, EntityArgument.getPlayers(ctx, "alvos")))))
                .then(Commands.argument("tipo", StringArgumentType.word()).suggests(ITEM_TYPES)
                        .then(spellArg()
                                .executes(ctx -> giveItem(ctx, StringArgumentType.getString(ctx, "tipo"), spell(ctx),
                                        List.of(ctx.getSource().getPlayerOrException())))
                                .then(Commands.argument("alvos", EntityArgument.players())
                                        .executes(ctx -> giveItem(ctx, StringArgumentType.getString(ctx, "tipo"), spell(ctx),
                                                EntityArgument.getPlayers(ctx, "alvos")))))));

        // ---------------- professores
        root.then(lit("professor").requires(MagiaCommand::admin)
                .then(lit("adicionar").then(profiles("jogador").executes(ctx -> teacherAdd(ctx, true))))
                .then(lit("remover").then(profiles("jogador").executes(ctx -> teacherAdd(ctx, false))))
                .then(lit("permitir").then(profiles("jogador")
                        .then(lit("todos").executes(ctx -> teacherPerm(ctx, "todos", null, true)))
                        .then(lit("feitico").then(spellArg().executes(ctx -> teacherPerm(ctx, "feitico", StringArgumentType.getString(ctx, "feitico"), true))))
                        .then(lit("categoria").then(Commands.argument("categoria", StringArgumentType.word()).suggests(CATEGORIES)
                                .executes(ctx -> teacherPerm(ctx, "categoria", StringArgumentType.getString(ctx, "categoria"), true))))))
                .then(lit("proibir").then(profiles("jogador")
                        .then(lit("todos").executes(ctx -> teacherPerm(ctx, "todos", null, false)))
                        .then(lit("feitico").then(spellArg().executes(ctx -> teacherPerm(ctx, "feitico", StringArgumentType.getString(ctx, "feitico"), false))))
                        .then(lit("categoria").then(Commands.argument("categoria", StringArgumentType.word()).suggests(CATEGORIES)
                                .executes(ctx -> teacherPerm(ctx, "categoria", StringArgumentType.getString(ctx, "categoria"), false))))))
                .then(lit("lista").executes(ctx -> teacherList(ctx.getSource()))));

        // ---------------- turmas
        root.then(lit("turma").requires(MagiaCommand::staff)
                .then(lit("criar").then(Commands.argument("nome", StringArgumentType.word())
                        .executes(ctx -> turmaCreate(ctx, 0))
                        .then(Commands.argument("ano", IntegerArgumentType.integer(0, 99))
                                .executes(ctx -> turmaCreate(ctx, IntegerArgumentType.getInteger(ctx, "ano"))))))
                .then(lit("apagar").then(Commands.argument("nome", StringArgumentType.word()).suggests(TURMAS).executes(ctx -> {
                    Turma t = Progression.data().turmas.remove(StringArgumentType.getString(ctx, "nome").toLowerCase(Locale.ROOT));
                    if (t == null) throw fail("Turma não encontrada.");
                    Progression.dirty();
                    say(ctx.getSource(), Msg.ok("Turma " + t.nome + " apagada."));
                    return 1;
                })))
                .then(lit("adicionar").then(Commands.argument("nome", StringArgumentType.word()).suggests(TURMAS)
                        .then(profiles("jogadores").executes(ctx -> turmaMembers(ctx, true)))))
                .then(lit("remover").then(Commands.argument("nome", StringArgumentType.word()).suggests(TURMAS)
                        .then(profiles("jogadores").executes(ctx -> turmaMembers(ctx, false)))))
                .then(lit("listar")
                        .executes(ctx -> turmaList(ctx.getSource(), null))
                        .then(Commands.argument("nome", StringArgumentType.word()).suggests(TURMAS)
                                .executes(ctx -> turmaList(ctx.getSource(), StringArgumentType.getString(ctx, "nome")))))
                .then(lit("ensinar").then(Commands.argument("nome", StringArgumentType.word()).suggests(TURMAS)
                        .then(spellArg().executes(ctx -> turmaTeach(ctx)))))
                .then(lit("ano").then(Commands.argument("nome", StringArgumentType.word()).suggests(TURMAS)
                        .then(Commands.argument("ano", IntegerArgumentType.integer(0, 99)).executes(ctx -> turmaYear(ctx))))));

        // ---------------- aulas
        root.then(lit("aula")
                .then(lit("iniciar").requires(MagiaCommand::staff).then(spellArg()
                        .executes(ctx -> lessonStart(ctx, null))
                        .then(lit("turma").then(Commands.argument("nome", StringArgumentType.word()).suggests(TURMAS)
                                .executes(ctx -> lessonStart(ctx, StringArgumentType.getString(ctx, "nome")))))))
                .then(lit("entrar").then(Commands.argument("professor", EntityArgument.player()).executes(ctx -> lessonJoin(ctx))))
                .then(lit("sair").executes(ctx -> lessonLeave(ctx)))
                .then(lit("adicionar").requires(MagiaCommand::staff).then(Commands.argument("alunos", EntityArgument.players())
                        .executes(ctx -> lessonAdd(ctx, true))))
                .then(lit("remover").requires(MagiaCommand::staff).then(Commands.argument("alunos", EntityArgument.players())
                        .executes(ctx -> lessonAdd(ctx, false))))
                .then(lit("alunos").requires(MagiaCommand::staff).executes(ctx -> lessonStudents(ctx.getSource())))
                .then(lit("aprovar").requires(MagiaCommand::staff)
                        .then(lit("todos").executes(ctx -> lessonApprove(ctx, null)))
                        .then(Commands.argument("alunos", EntityArgument.players())
                                .executes(ctx -> lessonApprove(ctx, EntityArgument.getPlayers(ctx, "alunos")))))
                .then(lit("encerrar").requires(MagiaCommand::staff).executes(ctx -> lessonEnd(ctx.getSource())))
                .then(lit("status").executes(ctx -> lessonStatus(ctx.getSource()))));

        // ---------------- tutoria
        root.then(lit("tutor")
                .then(lit("autorizar").requires(MagiaCommand::staff).then(profiles("jogadores").executes(ctx -> tutorFlag(ctx, true))))
                .then(lit("desautorizar").requires(MagiaCommand::staff).then(profiles("jogadores").executes(ctx -> tutorFlag(ctx, false))))
                .then(lit("ensinar").then(Commands.argument("aluno", EntityArgument.player()).then(spellArg()
                        .executes(ctx -> tutorTeach(ctx))))));

        // ---------------- zonas de treino / bibliotecas
        root.then(lit("zona").requires(MagiaCommand::admin)
                .then(lit("criar").then(Commands.argument("nome", StringArgumentType.word())
                        .then(Commands.argument("tipo", StringArgumentType.word()).suggests(ZONE_TYPES)
                                .then(Commands.argument("raio", IntegerArgumentType.integer(1, 512)).executes(ctx -> zoneCreate(ctx))))))
                .then(lit("remover").then(Commands.argument("nome", StringArgumentType.word()).suggests(ZONES).executes(ctx -> {
                    Zone z = Progression.data().zones.remove(StringArgumentType.getString(ctx, "nome").toLowerCase(Locale.ROOT));
                    if (z == null) throw fail("Zona não encontrada.");
                    Progression.dirty();
                    say(ctx.getSource(), Msg.ok("Zona " + z.nome + " removida."));
                    return 1;
                })))
                .then(lit("lista").executes(ctx -> zoneList(ctx.getSource()))));

        // ---------------- etapas escolares (edita a config)
        root.then(lit("etapa").requires(MagiaCommand::admin)
                .then(lit("listar").executes(ctx -> stageList(ctx.getSource())))
                .then(lit("definir").then(spellArg().then(Commands.argument("ano", IntegerArgumentType.integer(0, 99)).executes(ctx -> {
                    SpellDef def = spell(ctx);
                    def.ano_minimo = IntegerArgumentType.getInteger(ctx, "ano");
                    ProgConfig.save();
                    say(ctx.getSource(), Msg.ok(def.nome + " agora é do " + def.ano_minimo + "º ano em diante. (salvo na config)"));
                    return 1;
                })))));

        root.then(lit("recarregar").requires(MagiaCommand::admin).executes(ctx -> {
            List<String> warnings = ProgConfig.reload();
            say(ctx.getSource(), Msg.ok("Configuração recarregada: " + ProgConfig.get().spells().size() + " feitiços, "
                    + ProgConfig.get().categories().size() + " categorias."));
            for (String w : warnings) say(ctx.getSource(), Msg.warn(w));
            for (ServerPlayer p : ctx.getSource().getServer().getPlayerList().getPlayers()) Progression.sync(p.getUUID());
            return 1;
        }));

        LiteralCommandNode<CommandSourceStack> node = d.register(root);
        d.register(lit("magic").executes(ctx -> help(ctx.getSource())).redirect(node));
    }

    // ================================================================== implementacoes

    private static int help(CommandSourceStack src) {
        say(src, Msg.title("Progressão Mágica"));
        say(src, Msg.text("/magia meus · info <feitiço> · feiticos [categoria] · pesquisar [feitiço]", ChatFormatting.GRAY));
        say(src, Msg.text("/magia aula entrar <professor> · aula sair · aula status · tutor ensinar <aluno> <feitiço>", ChatFormatting.GRAY));
        if (staff(src)) {
            say(src, Msg.text("Professor: ensinar · esquecer · dominio · avaliar · painel · lista · quem · aprovar · ano · evento · item", ChatFormatting.AQUA));
            say(src, Msg.text("Aulas: aula iniciar <feitiço> [turma <nome>] · adicionar · alunos · aprovar <alunos|todos> · encerrar", ChatFormatting.AQUA));
            say(src, Msg.text("Turmas: turma criar · adicionar · remover · listar · ensinar · ano · tutor autorizar", ChatFormatting.AQUA));
            say(src, Msg.text("Dica: agache e clique num aluno com a varinha para abrir o painel dele.", ChatFormatting.DARK_AQUA));
        }
        if (admin(src)) {
            say(src, Msg.text("Admin: professor adicionar/permitir/proibir/lista · autorizar · revogar · categoria · resetar · zona · etapa · recarregar · ensinar ... forcar", ChatFormatting.GOLD));
        }
        return 1;
    }

    private static int info(CommandSourceStack src, SpellDef def) {
        ProgConfig c = ProgConfig.get();
        say(src, Msg.title(def.nome));
        List<String> cats = new ArrayList<>();
        for (String id : def.categorias) {
            CategoryDef cd = c.category(id);
            cats.add(cd != null ? cd.nome : id);
        }
        say(src, Msg.text(" Categorias: " + String.join(", ", cats), ChatFormatting.GRAY));
        say(src, Msg.text(" Etapa: " + (def.ano_minimo > 0 ? def.ano_minimo + "º ano em diante" : "qualquer")
                + (def.anos_exclusivos.isEmpty() ? "" : " · exclusivo de " + def.anos_exclusivos), ChatFormatting.GRAY));
        List<String> ms = new ArrayList<>();
        for (String m : def.metodos) ms.add(Progression.methodName(m));
        say(src, Msg.text(" Como aprender: " + (ms.isEmpty() ? "somente por administradores" : String.join(", ", ms)), ChatFormatting.GRAY));
        if (def.desativado) say(src, Msg.text(" Este feitiço está desativado no momento.", ChatFormatting.RED));

        ServerPlayer p = src.getPlayer();
        PlayerMagic pm = p != null && Progression.ready() ? Progression.of(p) : null;
        Requisitos r = c.mergedRequirements(def);
        say(src, Msg.text(" Requisitos:", ChatFormatting.WHITE));
        boolean any = false;
        if (def.ano_minimo > 0) {
            any = true;
            say(src, req(pm == null ? null : pm.ano >= def.ano_minimo, def.ano_minimo + "º ano"));
        }
        for (PreReq q : r.feiticos) {
            any = true;
            int need = Math.max(1, c.levelIndex(q.dominio));
            say(src, req(pm == null ? null : pm.level(q.id) >= need, Progression.spellName(q.id) + " (" + c.levelName(need) + ")"));
        }
        if (r.aprovacao_professor) {
            any = true;
            say(src, req(pm == null ? null : pm.aprovacoes.contains(def.id), "aprovação de um professor (ou ensino direto/aula)"));
        }
        if (r.autorizacao_admin) {
            any = true;
            say(src, req(pm == null ? null : pm.autorizacoes.contains(def.id), "autorização administrativa"));
        }
        if (r.aula_obrigatoria) {
            any = true;
            say(src, req(pm == null ? null : pm.aulas.contains(def.id), "participar de uma aula deste feitiço"));
        }
        for (String ev : r.eventos) {
            any = true;
            say(src, req(pm == null ? null : pm.eventos.contains(ev), "evento '" + ev + "'"));
        }
        if (!any) say(src, Msg.text("   nenhum", ChatFormatting.DARK_GRAY));
        if (pm != null) {
            SpellEntry e = pm.entry(def.id);
            if (e != null && e.learned()) {
                say(src, Component.literal(" Seu domínio: ").withStyle(ChatFormatting.GRAY)
                        .append(Progression.levelText(e.nivel)).append(Msg.text(" (" + Progression.pointsText(e) + ")", ChatFormatting.DARK_GRAY)));
            } else if (e != null) {
                say(src, Msg.text(" Você está aprendendo este feitiço.", ChatFormatting.YELLOW));
            }
        }
        return 1;
    }

    private static Component req(Boolean ok, String text) {
        if (ok == null) return Msg.text("   • " + text, ChatFormatting.GRAY);
        return Component.literal(ok ? "   ✔ " : "   ✘ ").withStyle(ok ? ChatFormatting.GREEN : ChatFormatting.RED)
                .append(Msg.text(text, ChatFormatting.GRAY));
    }

    private static int listSpells(CommandSourceStack src, String category) throws CommandSyntaxException {
        ProgConfig c = ProgConfig.get();
        if (category != null && c.category(category) == null) throw fail("Categoria desconhecida: " + category);
        ServerPlayer p = src.getPlayer();
        PlayerMagic pm = p != null && Progression.ready() ? Progression.of(p) : null;
        for (CategoryDef cd : c.categories()) {
            if (category != null && !cd.id.equals(category.toLowerCase(Locale.ROOT))) continue;
            MutableComponent header = Component.literal("■ " + cd.nome).withStyle(Msg.color(cd.cor, ChatFormatting.WHITE), ChatFormatting.BOLD);
            say(src, header);
            for (SpellDef def : c.spells()) {
                if (!def.categorias.contains(cd.id)) continue;
                boolean known = pm != null && pm.knows(def.id);
                MutableComponent line = Component.literal(known ? "  ● " : "  ○ ").withStyle(known ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY);
                line.append(Msg.text(def.nome, ChatFormatting.WHITE));
                line.append(Msg.text(" (" + def.id + ")" + (def.ano_minimo > 0 ? " · " + def.ano_minimo + "º ano" : ""), ChatFormatting.DARK_GRAY));
                line.append(" ").append(Msg.button("info", "/magia info " + def.id, "Ver requisitos", ChatFormatting.AQUA));
                say(src, line);
            }
        }
        return 1;
    }

    private static int who(CommandSourceStack src, SpellDef def) {
        say(src, Msg.title("Quem conhece " + def.nome));
        int n = 0;
        List<String> learning = new ArrayList<>();
        for (PlayerMagic pm : Progression.data().players.values()) {
            SpellEntry e = pm.entry(def.id);
            if (e == null) continue;
            if (!e.learned()) {
                learning.add(pm.name);
                continue;
            }
            n++;
            say(src, Component.literal(" • " + pm.name + " — ").withStyle(ChatFormatting.WHITE)
                    .append(Progression.levelText(e.nivel))
                    .append(Msg.text("  " + Progression.date(e.aprendidoEm) + (e.professor.isEmpty() ? "" : " · " + e.professor), ChatFormatting.DARK_GRAY)));
        }
        if (n == 0) say(src, Msg.text(" ninguém ainda", ChatFormatting.DARK_GRAY));
        if (!learning.isEmpty()) say(src, Msg.text(" Aprendendo: " + String.join(", ", learning), ChatFormatting.YELLOW));
        return n;
    }

    private static int evaluate(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        SpellDef def = spell(ctx);
        requireTeach(src, def);
        ProgConfig c = ProgConfig.get();
        for (GameProfile gp : targets(ctx, "jogador")) {
            PlayerMagic pm = pm(gp);
            SpellEntry e = pm.entry(def.id);
            say(src, Msg.title("Avaliação: " + pm.name + " · " + def.nome));
            if (e == null || !e.learned()) {
                say(src, Msg.text(" Ainda não aprendeu.", ChatFormatting.GRAY).append(" ")
                        .append(Msg.button("Ensinar", "/magia ensinar " + pm.name + " " + def.id, "Ensinar agora", ChatFormatting.GREEN)));
                List<Component> miss = Progression.missing(pm, def, "professor", Progression.actor(src));
                if (!miss.isEmpty()) say(src, Msg.text(" Pendências:", ChatFormatting.RED).append(Progression.missingText(miss)));
                continue;
            }
            say(src, Component.literal(" Domínio atual: ").withStyle(ChatFormatting.GRAY).append(Progression.levelText(e.nivel))
                    .append(Msg.text(" · pontos " + Progression.pointsText(e) + " · hoje " + (int) e.pontosHoje, ChatFormatting.DARK_GRAY)));
            MutableComponent row = Msg.text(" Conceder: ", ChatFormatting.GRAY);
            for (int lv = 1; lv <= c.levelCount(); lv++) {
                row.append(Msg.button(c.levelName(lv), "/magia dominio " + pm.name + " " + def.id + " " + c.dominio.niveis.get(lv - 1).id,
                        "Definir domínio " + c.levelName(lv), Msg.color(c.levelColor(lv), ChatFormatting.WHITE))).append(" ");
            }
            say(src, row);
        }
        return 1;
    }

    private static int teach(CommandContext<CommandSourceStack> ctx, boolean force) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        SpellDef def = spell(ctx);
        requireTeach(src, def);
        Actor a = Progression.actor(src);
        String method = a.teacher() || !a.admin() ? "professor" : "admin";
        int ok = 0;
        for (GameProfile gp : targets(ctx, "jogadores")) {
            TeachResult r = Progression.teach(pm(gp), def, method, a, force, false);
            reportTeach(src, gp.getName(), def, r);
            if (r.outcome() == Progression.Outcome.OK) ok++;
        }
        return ok;
    }

    private static int grantCategory(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        String cat = StringArgumentType.getString(ctx, "categoria").toLowerCase(Locale.ROOT);
        CategoryDef cd = ProgConfig.get().category(cat);
        if (cd == null) throw fail("Categoria desconhecida: " + cat);
        Actor a = Progression.actor(src);
        for (GameProfile gp : targets(ctx, "jogadores")) {
            PlayerMagic pm = pm(gp);
            int n = 0;
            for (SpellDef def : ProgConfig.get().spells()) {
                if (!def.categorias.contains(cat)) continue;
                if (Progression.teach(pm, def, "admin", a, true, true).outcome() == Progression.Outcome.OK) n++;
            }
            ServerPlayer p = Progression.online(gp.getId());
            if (p != null && n > 0) p.sendSystemMessage(Msg.ok("Você recebeu o conhecimento de " + n + " feitiço(s) de " + cd.nome + "."));
            say(src, Msg.ok(gp.getName() + ": " + n + " feitiço(s) de " + cd.nome + " concedidos."));
        }
        return 1;
    }

    private static int setLevel(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        SpellDef def = spell(ctx);
        requireTeach(src, def);
        ProgConfig c = ProgConfig.get();
        String raw = StringArgumentType.getString(ctx, "nivel");
        int level = c.levelIndex(raw);
        if (level < 0) throw fail("Nível desconhecido: " + raw + ". Use: " + String.join(", ", c.levelIds()));
        if (!admin(src)) {
            int max = Math.max(1, c.levelIndex(c.dominio.nivel_maximo_professor));
            if (level > max) throw fail("Professores podem conceder até " + c.levelName(max) + ".");
        }
        Actor a = Progression.actor(src);
        for (GameProfile gp : targets(ctx, "jogadores")) {
            Progression.setLevel(pm(gp), def, level, a);
            say(src, Msg.ok(gp.getName() + ": " + def.nome + " → " + c.levelName(level) + "."));
        }
        return 1;
    }

    private static int flag(CommandContext<CommandSourceStack> ctx, String kind, boolean add) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        SpellDef def = spell(ctx);
        if (kind.equals("aprovacao")) requireTeach(src, def);
        String label = kind.equals("aprovacao") ? "aprovação" : "autorização";
        for (GameProfile gp : targets(ctx, "jogadores")) {
            PlayerMagic pm = pm(gp);
            Set<String> set = kind.equals("aprovacao") ? pm.aprovacoes : pm.autorizacoes;
            if (add) set.add(def.id);
            else set.remove(def.id);
            Progression.dirty();
            say(src, Msg.ok(gp.getName() + ": " + label + " para " + def.nome + (add ? " concedida." : " removida.")));
            ServerPlayer p = Progression.online(gp.getId());
            if (p != null && add) p.sendSystemMessage(Msg.ok("Você recebeu " + label + " para estudar " + def.nome + "."));
        }
        return 1;
    }

    private static int event(CommandContext<CommandSourceStack> ctx, boolean add) throws CommandSyntaxException {
        String ev = StringArgumentType.getString(ctx, "evento").toLowerCase(Locale.ROOT);
        for (GameProfile gp : targets(ctx, "jogadores")) {
            PlayerMagic pm = pm(gp);
            if (add) pm.eventos.add(ev);
            else pm.eventos.remove(ev);
            say(ctx.getSource(), Msg.ok(gp.getName() + (add ? " participou do evento " : " não tem mais o evento ") + ev + "."));
        }
        Progression.dirty();
        return 1;
    }

    private static int setYear(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        if (!admin(src) && !ProgConfig.get().professores_definem_ano) throw fail("Só administradores podem mudar o ano escolar.");
        int ano = IntegerArgumentType.getInteger(ctx, "ano");
        for (GameProfile gp : targets(ctx, "jogadores")) {
            pm(gp).ano = ano;
            say(src, Msg.ok(gp.getName() + " agora está no " + ano + "º ano."));
            ServerPlayer p = Progression.online(gp.getId());
            if (p != null) p.sendSystemMessage(Msg.ok("Você agora está no " + ano + "º ano!"));
        }
        Progression.dirty();
        return 1;
    }

    private static int reset(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        for (GameProfile gp : targets(ctx, "jogadores")) {
            PlayerMagic pm = pm(gp);
            pm.spells.clear();
            pm.aprovacoes.clear();
            pm.autorizacoes.clear();
            pm.aulas.clear();
            pm.eventos.clear();
            pm.tutorAutorizado = false;
            pm.ano = ProgConfig.get().ano_inicial;
            pm.inicializado = false;
            Progression.dirty();
            ServerPlayer p = Progression.online(gp.getId());
            if (p != null) Progression.onLogin(p);
            say(ctx.getSource(), Msg.ok("Progressão de " + gp.getName() + " zerada."));
        }
        return 1;
    }

    private static int giveItem(CommandContext<CommandSourceStack> ctx, String tipo, SpellDef def, Collection<ServerPlayer> to) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        if (!Study.ITEM_TYPES.contains(tipo)) throw fail("Tipo inválido. Use livro, pergaminho, manuscrito ou grimorio.");
        if (def != null) requireTeach(src, def);
        for (ServerPlayer p : to) {
            ItemStack st = Study.create(tipo, def);
            if (!p.getInventory().add(st)) p.drop(st, false);
            say(src, Msg.ok("Entregue para " + p.getGameProfile().getName() + ": " + st.getHoverName().getString()));
        }
        return to.size();
    }

    // ---------------- professores

    private static int teacherAdd(CommandContext<CommandSourceStack> ctx, boolean add) throws CommandSyntaxException {
        MagicData data = Progression.data();
        for (GameProfile gp : targets(ctx, "jogador")) {
            if (add) {
                data.teachers.putIfAbsent(gp.getId(), new Teacher(gp.getId(), gp.getName()));
                say(ctx.getSource(), Msg.ok(gp.getName() + " agora é professor(a). Use /magia professor permitir para definir o que pode ensinar."));
            } else {
                data.teachers.remove(gp.getId());
                Lessons.end(gp.getId());
                say(ctx.getSource(), Msg.ok(gp.getName() + " não é mais professor(a)."));
            }
            data.setDirty();
            resendCommands(gp.getId());
        }
        return 1;
    }

    private static int teacherPerm(CommandContext<CommandSourceStack> ctx, String kind, String value, boolean allow) throws CommandSyntaxException {
        MagicData data = Progression.data();
        ProgConfig c = ProgConfig.get();
        if (kind.equals("feitico") && c.spell(value) == null) throw fail("Feitiço desconhecido: " + value);
        if (kind.equals("categoria") && c.category(value) == null) throw fail("Categoria desconhecida: " + value);
        for (GameProfile gp : targets(ctx, "jogador")) {
            Teacher t = data.teachers.get(gp.getId());
            if (t == null) {
                say(ctx.getSource(), Msg.err(gp.getName() + " não é professor(a). Use /magia professor adicionar primeiro."));
                continue;
            }
            switch (kind) {
                case "todos" -> t.todos = allow;
                case "feitico" -> { if (allow) t.feiticos.add(value.toLowerCase(Locale.ROOT)); else t.feiticos.remove(value.toLowerCase(Locale.ROOT)); }
                default -> { if (allow) t.categorias.add(value.toLowerCase(Locale.ROOT)); else t.categorias.remove(value.toLowerCase(Locale.ROOT)); }
            }
            data.setDirty();
            say(ctx.getSource(), Msg.ok(gp.getName() + ": " + (allow ? "pode" : "não pode mais") + " ensinar "
                    + (kind.equals("todos") ? "todos os feitiços" : kind.equals("feitico") ? Progression.spellName(value) : "a categoria " + value) + "."));
        }
        return 1;
    }

    private static int teacherList(CommandSourceStack src) {
        say(src, Msg.title("Professores"));
        if (Progression.data().teachers.isEmpty()) say(src, Msg.text(" nenhum cadastrado", ChatFormatting.DARK_GRAY));
        for (Teacher t : Progression.data().teachers.values()) {
            String what = t.todos ? "todos os feitiços" : ("feitiços: " + (t.feiticos.isEmpty() ? "-" : String.join(", ", t.feiticos))
                    + " · categorias: " + (t.categorias.isEmpty() ? "-" : String.join(", ", t.categorias)));
            say(src, Msg.text(" • " + t.name + " — " + what, ChatFormatting.GRAY));
        }
        return 1;
    }

    // ---------------- turmas

    private static Turma turma(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String nome = StringArgumentType.getString(ctx, "nome");
        Turma t = Progression.data().turmas.get(nome.toLowerCase(Locale.ROOT));
        if (t == null) throw fail("Turma não encontrada: " + nome);
        return t;
    }

    private static int turmaCreate(CommandContext<CommandSourceStack> ctx, int ano) throws CommandSyntaxException {
        String nome = StringArgumentType.getString(ctx, "nome");
        Map<String, Turma> map = Progression.data().turmas;
        if (map.containsKey(nome.toLowerCase(Locale.ROOT))) throw fail("Já existe a turma " + nome + ".");
        Turma t = new Turma(nome);
        t.ano = ano;
        map.put(nome.toLowerCase(Locale.ROOT), t);
        Progression.dirty();
        say(ctx.getSource(), Msg.ok("Turma " + nome + " criada" + (ano > 0 ? " (" + ano + "º ano)" : "") + ". Adicione alunos com /magia turma adicionar " + nome + " <jogadores>."));
        return 1;
    }

    private static int turmaMembers(CommandContext<CommandSourceStack> ctx, boolean add) throws CommandSyntaxException {
        Turma t = turma(ctx);
        for (GameProfile gp : targets(ctx, "jogadores")) {
            PlayerMagic pm = pm(gp);
            if (add) {
                t.membros.add(gp.getId());
                if (t.ano > 0) pm.ano = t.ano;
            } else {
                t.membros.remove(gp.getId());
            }
            say(ctx.getSource(), Msg.ok(gp.getName() + (add ? " entrou na turma " : " saiu da turma ") + t.nome + "."));
        }
        Progression.dirty();
        return 1;
    }

    private static int turmaList(CommandSourceStack src, String nome) throws CommandSyntaxException {
        MagicData data = Progression.data();
        if (nome == null) {
            say(src, Msg.title("Turmas"));
            if (data.turmas.isEmpty()) say(src, Msg.text(" nenhuma", ChatFormatting.DARK_GRAY));
            for (Turma t : data.turmas.values()) {
                say(src, Component.literal(" • " + t.nome + (t.ano > 0 ? " (" + t.ano + "º ano)" : "") + " — " + t.membros.size() + " aluno(s) ")
                        .withStyle(ChatFormatting.GRAY)
                        .append(Msg.button("ver", "/magia turma listar " + t.nome, "Ver alunos", ChatFormatting.AQUA)));
            }
            return 1;
        }
        Turma t = data.turmas.get(nome.toLowerCase(Locale.ROOT));
        if (t == null) throw fail("Turma não encontrada: " + nome);
        say(src, Msg.title("Turma " + t.nome + (t.ano > 0 ? " · " + t.ano + "º ano" : "")));
        for (UUID id : t.membros) {
            String n = data.nameOf(id);
            PlayerMagic pm = data.peek(id);
            int known = 0;
            if (pm != null) for (SpellEntry e : pm.spells.values()) if (e.learned()) known++;
            say(src, Component.literal(" • " + n + " · " + known + " feitiço(s) ").withStyle(Progression.online(id) != null ? ChatFormatting.WHITE : ChatFormatting.GRAY)
                    .append(Msg.button("painel", "/magia painel " + n, "Abrir ficha", ChatFormatting.AQUA)));
        }
        return 1;
    }

    private static int turmaTeach(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        Turma t = turma(ctx);
        SpellDef def = spell(ctx);
        requireTeach(src, def);
        Actor a = Progression.actor(src);
        String method = a.teacher() || !a.admin() ? "professor" : "admin";
        MagicData data = Progression.data();
        for (UUID id : t.membros) {
            PlayerMagic pm = data.player(id, data.nameOf(id));
            reportTeach(src, pm.name, def, Progression.teach(pm, def, method, a, false, false));
        }
        return 1;
    }

    private static int turmaYear(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        if (!admin(src) && !ProgConfig.get().professores_definem_ano) throw fail("Só administradores podem mudar o ano escolar.");
        Turma t = turma(ctx);
        int ano = IntegerArgumentType.getInteger(ctx, "ano");
        t.ano = ano;
        MagicData data = Progression.data();
        for (UUID id : t.membros) {
            data.player(id, data.nameOf(id)).ano = ano;
            ServerPlayer p = Progression.online(id);
            if (p != null) p.sendSystemMessage(Msg.ok("Sua turma avançou: você agora está no " + ano + "º ano!"));
        }
        Progression.dirty();
        say(src, Msg.ok("Turma " + t.nome + " agora é do " + ano + "º ano (" + t.membros.size() + " aluno(s))."));
        return 1;
    }

    // ---------------- aulas

    private static Lesson myLesson(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        Lesson l = Lessons.of(p.getUUID());
        if (l == null) throw fail("Você não está dando nenhuma aula. Use /magia aula iniciar <feitiço>.");
        return l;
    }

    private static void enroll(Lesson l, ServerPlayer student) {
        l.students.add(student.getUUID());
        PlayerMagic pm = Progression.of(student);
        if (!pm.knows(l.spellId)) {
            SpellEntry e = pm.entryOrCreate(l.spellId);
            if (e.metodoProgresso.isEmpty()) e.metodoProgresso = "aula";
            Progression.dirty();
        }
    }

    private static int lessonStart(CommandContext<CommandSourceStack> ctx, String turmaName) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        ServerPlayer teacher = src.getPlayerOrException();
        SpellDef def = spell(ctx);
        requireTeach(src, def);
        if (!def.metodos.contains("aula") && !admin(src)) throw fail(def.nome + " não pode ser ensinado em aula (veja os métodos na config).");
        if (Lessons.of(teacher.getUUID()) != null) throw fail("Você já tem uma aula em andamento. Encerre com /magia aula encerrar.");
        Lesson l = Lessons.start(teacher.getUUID(), teacher.getGameProfile().getName(), def.id);
        if (turmaName != null) {
            Turma t = Progression.data().turmas.get(turmaName.toLowerCase(Locale.ROOT));
            if (t == null) {
                Lessons.end(teacher.getUUID());
                throw fail("Turma não encontrada: " + turmaName);
            }
            l.turma = t.nome;
            for (UUID id : t.membros) {
                ServerPlayer s = Progression.online(id);
                if (s != null && s != teacher) {
                    enroll(l, s);
                    s.sendSystemMessage(Msg.ok("Você foi chamado(a) para a aula de " + def.nome + " com " + l.teacherName + "."));
                }
            }
        }
        int r = Math.max(1, ProgConfig.get().raio_convite_aula);
        for (ServerPlayer p : teacher.serverLevel().players()) {
            if (p == teacher || l.students.contains(p.getUUID()) || p.distanceToSqr(teacher) > (double) r * r) continue;
            p.sendSystemMessage(Msg.info(l.teacherName + " está começando uma aula de " + def.nome + ". ")
                    .append(Msg.button("Participar", "/magia aula entrar " + l.teacherName, "Entrar na aula", ChatFormatting.GREEN)));
        }
        say(src, Msg.ok("Aula de " + def.nome + " iniciada" + (l.turma.isEmpty() ? "" : " com a turma " + l.turma) + ". ")
                .append(Msg.button("alunos", "/magia aula alunos", "Ver alunos", ChatFormatting.AQUA)).append(" ")
                .append(Msg.button("encerrar", "/magia aula encerrar", "Encerrar a aula", ChatFormatting.RED)));
        return 1;
    }

    private static int lessonJoin(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer student = ctx.getSource().getPlayerOrException();
        ServerPlayer teacher = EntityArgument.getPlayer(ctx, "professor");
        Lesson l = Lessons.of(teacher.getUUID());
        if (l == null) throw fail(teacher.getGameProfile().getName() + " não está dando aula agora.");
        if (student == teacher) throw fail("Você é o professor desta aula.");
        if (l.students.contains(student.getUUID())) throw fail("Você já está nesta aula.");
        enroll(l, student);
        say(ctx.getSource(), Msg.ok("Você entrou na aula de " + Progression.spellName(l.spellId) + " com " + l.teacherName + "."));
        teacher.sendSystemMessage(Msg.info(student.getGameProfile().getName() + " entrou na aula. ")
                .append(Msg.button("Aprovar", "/magia aula aprovar " + student.getGameProfile().getName(), "Conceder o feitiço", ChatFormatting.GREEN)));
        return 1;
    }

    private static int lessonLeave(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer student = ctx.getSource().getPlayerOrException();
        for (Lesson l : Lessons.all()) {
            if (l.students.remove(student.getUUID())) {
                say(ctx.getSource(), Msg.ok("Você saiu da aula de " + Progression.spellName(l.spellId) + "."));
                ServerPlayer t = Progression.online(l.teacher);
                if (t != null) t.sendSystemMessage(Msg.info(student.getGameProfile().getName() + " saiu da aula."));
                return 1;
            }
        }
        throw fail("Você não está em nenhuma aula.");
    }

    private static int lessonAdd(CommandContext<CommandSourceStack> ctx, boolean add) throws CommandSyntaxException {
        Lesson l = myLesson(ctx.getSource());
        for (ServerPlayer s : EntityArgument.getPlayers(ctx, "alunos")) {
            if (s.getUUID().equals(l.teacher)) continue;
            if (add) {
                enroll(l, s);
                s.sendSystemMessage(Msg.ok(l.teacherName + " adicionou você à aula de " + Progression.spellName(l.spellId) + "."));
            } else {
                l.students.remove(s.getUUID());
            }
            say(ctx.getSource(), Msg.ok(s.getGameProfile().getName() + (add ? " adicionado(a) à aula." : " removido(a) da aula.")));
        }
        return 1;
    }

    private static int lessonStudents(CommandSourceStack src) throws CommandSyntaxException {
        Lesson l = myLesson(src);
        SpellDef def = ProgConfig.get().spell(l.spellId);
        MagicData data = Progression.data();
        say(src, Msg.title("Aula de " + Progression.spellName(l.spellId) + " · " + l.students.size() + " aluno(s)"));
        for (UUID id : l.students) {
            PlayerMagic pm = data.player(id, data.nameOf(id));
            MutableComponent line = Component.literal(" • " + pm.name + " ").withStyle(ChatFormatting.WHITE);
            if (pm.knows(l.spellId)) {
                line.append(Msg.text("✔ aprendeu", ChatFormatting.GREEN));
            } else {
                List<Component> miss = def == null ? List.of() : Progression.missing(pm, def, "aula", Progression.actor(src));
                if (miss.isEmpty()) line.append(Msg.button("Aprovar", "/magia aula aprovar " + pm.name, "Conceder o feitiço", ChatFormatting.GREEN));
                else line.append(Msg.text("pendências:", ChatFormatting.RED)).append(Progression.missingText(miss));
            }
            say(src, line);
        }
        say(src, Component.literal(" ").append(Msg.button("Aprovar todos", "/magia aula aprovar todos", "Conceder a todos que cumprem os requisitos", ChatFormatting.GREEN))
                .append(" ").append(Msg.button("Encerrar", "/magia aula encerrar", "Encerrar a aula", ChatFormatting.RED)));
        return 1;
    }

    private static int lessonApprove(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> who) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        Lesson l = myLesson(src);
        SpellDef def = ProgConfig.get().spell(l.spellId);
        if (def == null) throw fail("O feitiço desta aula não existe mais na config.");
        Actor a = Progression.actor(src);
        MagicData data = Progression.data();
        List<UUID> ids = new ArrayList<>();
        if (who == null) ids.addAll(l.students);
        else for (ServerPlayer p : who) {
            if (!l.students.contains(p.getUUID())) {
                say(src, Msg.err(p.getGameProfile().getName() + " não está na aula. Use /magia aula adicionar."));
                continue;
            }
            ids.add(p.getUUID());
        }
        for (UUID id : ids) {
            PlayerMagic pm = data.player(id, data.nameOf(id));
            TeachResult r = Progression.teach(pm, def, "aula", a, false, false);
            if (r.outcome() == Progression.Outcome.OK) l.approved.add(id);
            reportTeach(src, pm.name, def, r);
        }
        return 1;
    }

    private static int lessonEnd(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer teacher = src.getPlayerOrException();
        Lesson l = Lessons.end(teacher.getUUID());
        if (l == null) throw fail("Você não está dando nenhuma aula.");
        MagicData data = Progression.data();
        for (UUID id : l.students) {
            PlayerMagic pm = data.player(id, data.nameOf(id));
            pm.aulas.add(l.spellId);
            ServerPlayer s = Progression.online(id);
            if (s != null) {
                try {
                    PlayerSchool.addLesson(s);
                } catch (Throwable ignored) {
                }
                s.sendSystemMessage(Msg.info("A aula de " + Progression.spellName(l.spellId) + " terminou."
                        + (l.approved.contains(id) ? "" : " Sua presença foi registrada.")));
            }
        }
        Progression.dirty();
        long min = (System.currentTimeMillis() - l.start) / 60_000;
        say(src, Msg.ok("Aula encerrada: " + l.students.size() + " presente(s), " + l.approved.size() + " aprovado(s), " + min + " min."));
        return 1;
    }

    private static int lessonStatus(CommandSourceStack src) {
        if (Lessons.all().isEmpty()) {
            say(src, Msg.info("Nenhuma aula acontecendo agora."));
            return 0;
        }
        say(src, Msg.title("Aulas em andamento"));
        for (Lesson l : Lessons.all()) {
            MutableComponent line = Msg.text(" • " + Progression.spellName(l.spellId) + " com " + l.teacherName
                    + " · " + l.students.size() + " aluno(s)" + (l.turma.isEmpty() ? "" : " · turma " + l.turma) + " ", ChatFormatting.GRAY);
            line.append(Msg.button("Participar", "/magia aula entrar " + l.teacherName, "Entrar na aula", ChatFormatting.GREEN));
            say(src, line);
        }
        return 1;
    }

    // ---------------- tutoria

    private static int tutorFlag(CommandContext<CommandSourceStack> ctx, boolean on) throws CommandSyntaxException {
        for (GameProfile gp : targets(ctx, "jogadores")) {
            pm(gp).tutorAutorizado = on;
            say(ctx.getSource(), Msg.ok(gp.getName() + (on ? " agora pode atuar como tutor(a)." : " não é mais tutor(a).")));
            ServerPlayer p = Progression.online(gp.getId());
            if (p != null && on) p.sendSystemMessage(Msg.ok("Você foi autorizado(a) a ensinar como tutor(a): /magia tutor ensinar <aluno> <feitiço>"));
        }
        Progression.dirty();
        return 1;
    }

    private static int tutorTeach(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer tutor = ctx.getSource().getPlayerOrException();
        ServerPlayer student = EntityArgument.getPlayer(ctx, "aluno");
        SpellDef def = spell(ctx);
        ProgConfig c = ProgConfig.get();
        PlayerMagic pt = Progression.of(tutor);
        if (!pt.tutorAutorizado) throw fail("Você não está autorizado(a) a ser tutor(a). Peça a um professor.");
        if (student == tutor) throw fail("Você não pode ser seu próprio aluno.");
        int need = c.tutorMinLevel(def);
        if (pt.level(def.id) < need) throw fail("Para ensinar " + def.nome + " você precisa de domínio " + c.levelName(need) + ".");
        int r = Math.max(1, c.raio_tutor);
        if (student.level() != tutor.level() || student.distanceToSqr(tutor) > (double) r * r) throw fail("O aluno precisa estar perto de você.");
        Actor a = new Actor(tutor.getGameProfile().getName() + " (tutor)", tutor.getUUID(), false, false);
        TeachResult res = Progression.teach(Progression.of(student), def, "tutor", a, false, false);
        reportTeach(ctx.getSource(), student.getGameProfile().getName(), def, res);
        return res.outcome() == Progression.Outcome.OK ? 1 : 0;
    }

    // ---------------- zonas

    private static int zoneCreate(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack src = ctx.getSource();
        String tipo = StringArgumentType.getString(ctx, "tipo").toLowerCase(Locale.ROOT);
        if (!tipo.equals("treino") && !tipo.equals("biblioteca")) throw fail("Tipo deve ser treino ou biblioteca.");
        String nome = StringArgumentType.getString(ctx, "nome");
        Vec3 pos = src.getPosition();
        Zone z = new Zone();
        z.nome = nome;
        z.tipo = tipo;
        z.dim = src.getLevel().dimension().location().toString();
        z.x = (int) Math.floor(pos.x);
        z.y = (int) Math.floor(pos.y);
        z.z = (int) Math.floor(pos.z);
        z.raio = IntegerArgumentType.getInteger(ctx, "raio");
        Progression.data().zones.put(nome.toLowerCase(Locale.ROOT), z);
        Progression.dirty();
        say(src, Msg.ok("Zona de " + tipo + " '" + nome + "' criada aqui com raio " + z.raio + "."));
        return 1;
    }

    private static int zoneList(CommandSourceStack src) {
        say(src, Msg.title("Zonas"));
        if (Progression.data().zones.isEmpty()) say(src, Msg.text(" nenhuma", ChatFormatting.DARK_GRAY));
        for (Zone z : Progression.data().zones.values()) {
            say(src, Msg.text(" • " + z.nome + " (" + z.tipo + ") " + z.dim + " " + z.x + " " + z.y + " " + z.z + " raio " + z.raio, ChatFormatting.GRAY));
        }
        return 1;
    }

    // ---------------- etapas

    private static int stageList(CommandSourceStack src) {
        ProgConfig c = ProgConfig.get();
        Map<Integer, List<String>> byYear = new TreeMap<>();
        for (SpellDef d : c.spells()) byYear.computeIfAbsent(d.ano_minimo, k -> new ArrayList<>()).add(d.nome
                + (d.anos_exclusivos.isEmpty() ? "" : " (só " + d.anos_exclusivos + ")"));
        say(src, Msg.title("Feitiços por etapa"));
        for (Map.Entry<Integer, List<String>> e : byYear.entrySet()) {
            say(src, Msg.text(" " + (e.getKey() <= 0 ? "Qualquer ano" : e.getKey() + "º ano") + ": ", ChatFormatting.YELLOW)
                    .append(Msg.text(String.join(", ", e.getValue()), ChatFormatting.GRAY)));
        }
        return 1;
    }
}
