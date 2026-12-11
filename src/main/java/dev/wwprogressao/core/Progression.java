package dev.wwprogressao.core;

import com.wizardwands.registry.ModAttachments;
import com.wizardwands.spell.Spell;
import com.wizardwands.spell.SpellProgress;
import dev.wwprogressao.WWProgressao;
import dev.wwprogressao.config.ProgConfig;
import dev.wwprogressao.config.ProgConfig.PreReq;
import dev.wwprogressao.config.ProgConfig.Requisitos;
import dev.wwprogressao.config.ProgConfig.SpellDef;
import dev.wwprogressao.data.MagicData;
import dev.wwprogressao.data.MagicData.Teacher;
import dev.wwprogressao.data.MagicData.Zone;
import dev.wwprogressao.data.PlayerMagic;
import dev.wwprogressao.data.PlayerMagic.SpellEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Coracao do addon: quem sabe o que, quem pode conjurar, requisitos, ensino e dominio.
 * Tudo roda no servidor; o cliente so recebe o resultado pelo pacote de sincronizacao
 * do proprio Wizarding Wands (SpellProgress.sync), entao a roda de feiticos e o livro
 * mostram exatamente o que o servidor libera.
 */
public final class Progression {
    private Progression() {}

    private static MinecraftServer server;

    public static void start(MinecraftServer s) { server = s; }

    public static void stop() {
        server = null;
        Lessons.clear();
    }

    public static boolean ready() { return server != null; }

    public static MinecraftServer server() { return server; }

    public static ProgConfig cfg() { return ProgConfig.get(); }

    public static MagicData data() { return MagicData.get(server); }

    public static void dirty() { if (server != null) data().setDirty(); }

    public static PlayerMagic of(ServerPlayer sp) {
        return data().player(sp.getUUID(), sp.getGameProfile().getName());
    }

    /** Quem esta ensinando/agindo. */
    public record Actor(String name, UUID id, boolean admin, boolean teacher) {
        public static Actor system(String name) { return new Actor(name, null, true, false); }
    }

    // ================================================================== permissoes

    public static boolean isAdmin(CommandSourceStack src) {
        return src.hasPermission(cfg().nivel_permissao_admin);
    }

    public static Teacher teacher(UUID id) { return data().teachers.get(id); }

    public static boolean isTeacher(CommandSourceStack src) {
        ServerPlayer p = src.getPlayer();
        return p != null && ready() && teacher(p.getUUID()) != null;
    }

    public static boolean isStaff(CommandSourceStack src) { return isAdmin(src) || isTeacher(src); }

    public static boolean teacherAllows(Teacher t, SpellDef def) {
        if (t == null) return false;
        if (t.todos || t.feiticos.contains(def.id)) return true;
        for (String c : def.categorias) if (t.categorias.contains(c)) return true;
        return false;
    }

    public static boolean canTeach(CommandSourceStack src, SpellDef def) {
        if (isAdmin(src)) return true;
        ServerPlayer p = src.getPlayer();
        return p != null && teacherAllows(teacher(p.getUUID()), def);
    }

    public static Actor actor(CommandSourceStack src) {
        ServerPlayer p = src.getPlayer();
        boolean admin = isAdmin(src);
        if (p == null) return new Actor(src.getTextName(), null, admin, false);
        return new Actor(p.getGameProfile().getName(), p.getUUID(), admin, teacher(p.getUUID()) != null);
    }

    // ================================================================== uso de feiticos

    /** O conhecimento do jogador libera este feitico? (sem olhar criativo) */
    public static boolean usable(PlayerMagic pm, String spellId) {
        SpellDef def = cfg().spell(spellId);
        if (def == null) return !cfg().bloquear_feiticos_nao_configurados;
        if (def.desativado) return false;
        return pm != null && pm.knows(spellId);
    }

    /** Checagem oficial de servidor, usada por todos os caminhos de conjuracao. */
    public static boolean canUse(ServerPlayer sp, String spellId) {
        if (!ready()) return true;
        if (sp instanceof FakePlayer) return cfg().jogadores_falsos_podem_conjurar;
        if (sp.isCreative() && cfg().criativo_ignora_restricoes) return true;
        return usable(data().peek(sp.getUUID()), spellId);
    }

    public static boolean canUse(ServerPlayer sp, Spell spell) {
        return spell == null || canUse(sp, spell.id);
    }

    /** Bitmask no formato do Wizarding Wands (bit = ordinal do feitico). */
    public static int bitmask(ServerPlayer sp) {
        PlayerMagic pm = data().peek(sp.getUUID());
        int mask = 0;
        for (Spell s : Spell.values()) {
            if (s.ordinal() < 32 && usable(pm, s.id)) mask |= 1 << s.ordinal();
        }
        return mask;
    }

    public static void deny(ServerPlayer sp, Spell spell) {
        sp.displayClientMessage(Component.literal(cfg().mensagens.nao_aprendido).withStyle(ChatFormatting.RED), true);
    }

    /** Manda o estado atualizado para o cliente (roda de feiticos, livro, HUD do Wizarding Wands). */
    public static void sync(UUID id) {
        if (server == null) return;
        ServerPlayer sp = server.getPlayerList().getPlayer(id);
        if (sp != null) {
            try {
                SpellProgress.sync(sp);
            } catch (Throwable t) {
                WWProgressao.LOGGER.warn("[wwprogressao] falha ao sincronizar {}", sp.getGameProfile().getName(), t);
            }
        }
    }

    public static ServerPlayer online(UUID id) {
        return server == null ? null : server.getPlayerList().getPlayer(id);
    }

    // ================================================================== requisitos

    public static String methodName(String m) {
        return switch (m) {
            case "professor" -> "ensino de professor";
            case "aula" -> "aula";
            case "livro" -> "livro mágico";
            case "pergaminho" -> "pergaminho";
            case "manuscrito" -> "manuscrito";
            case "biblioteca" -> "pesquisa na biblioteca";
            case "tutor" -> "tutoria";
            case "xp" -> "Livro de Feitiços (XP)";
            case "admin" -> "administração";
            case "inicial" -> "conhecimento inicial";
            case "importado" -> "progresso antigo";
            default -> m;
        };
    }

    public static String spellName(String id) {
        SpellDef d = cfg().spell(id);
        return d != null ? d.nome : ProgConfig.pretty(id);
    }

    /** Lista o que falta para aprender. Vazio = pode aprender. */
    public static List<Component> missing(PlayerMagic pm, SpellDef def, String method, Actor actor) {
        ProgConfig c = cfg();
        List<Component> out = new ArrayList<>();
        boolean admin = actor != null && actor.admin();
        boolean teacher = actor != null && actor.teacher();
        if (!admin && !def.metodos.contains(method)) {
            out.add(Component.literal("não pode ser aprendido por " + methodName(method)));
        }
        if (def.ano_minimo > 0 && pm.ano < def.ano_minimo) {
            out.add(Component.literal("requer " + def.ano_minimo + "º ano (está no " + pm.ano + "º)"));
        }
        if (!def.anos_exclusivos.isEmpty() && !def.anos_exclusivos.contains(pm.ano)) {
            out.add(Component.literal("exclusivo do(s) ano(s) " + def.anos_exclusivos));
        }
        Requisitos r = c.mergedRequirements(def);
        for (PreReq p : r.feiticos) {
            int need = Math.max(1, c.levelIndex(p.dominio));
            if (pm.level(p.id) < need) {
                out.add(Component.literal("requer " + spellName(p.id) + " no nível " + c.levelName(need)
                        + " (tem: " + c.levelName(pm.level(p.id)) + ")"));
            }
        }
        if (r.aprovacao_professor && !admin && !teacher && !"aula".equals(method) && !pm.aprovacoes.contains(def.id)) {
            out.add(Component.literal("requer aprovação de um professor"));
        }
        if (r.autorizacao_admin && !admin && !pm.autorizacoes.contains(def.id)) {
            out.add(Component.literal("requer autorização administrativa"));
        }
        if (r.aula_obrigatoria && !"aula".equals(method) && !pm.aulas.contains(def.id)) {
            out.add(Component.literal("requer ter participado de uma aula de " + def.nome));
        }
        for (String ev : r.eventos) {
            if (!pm.eventos.contains(ev)) out.add(Component.literal("requer participação no evento '" + ev + "'"));
        }
        return out;
    }

    public static MutableComponent missingText(List<Component> missing) {
        MutableComponent m = Component.empty();
        for (int i = 0; i < missing.size(); i++) {
            m.append(Component.literal("\n   • ").withStyle(ChatFormatting.DARK_GRAY));
            m.append(missing.get(i).copy().withStyle(ChatFormatting.GRAY));
        }
        return m;
    }

    // ================================================================== ensinar / esquecer / dominio

    public enum Outcome { OK, ALREADY, MISSING }

    public record TeachResult(Outcome outcome, List<Component> missing) {}

    public static TeachResult teach(PlayerMagic pm, SpellDef def, String method, Actor actor, boolean force, boolean silent) {
        if (pm.knows(def.id)) return new TeachResult(Outcome.ALREADY, List.of());
        if (!force) {
            List<Component> miss = missing(pm, def, method, actor);
            if (!miss.isEmpty()) return new TeachResult(Outcome.MISSING, miss);
        }
        SpellEntry e = pm.entryOrCreate(def.id);
        e.status = PlayerMagic.Status.APRENDIDO;
        if (e.nivel < 1) e.nivel = 1;
        e.aprendidoEm = System.currentTimeMillis();
        e.professor = actor == null ? "" : actor.name();
        e.professorId = actor == null || actor.id() == null ? "" : actor.id().toString();
        e.metodo = method;
        e.progresso = 0;
        e.metodoProgresso = "";
        if ("aula".equals(method)) pm.aulas.add(def.id);
        dirty();
        ServerPlayer sp = online(pm.id);
        if (sp != null && !silent) {
            sp.sendSystemMessage(Msg.ok(String.format(cfg().mensagens.aprendeu, def.nome))
                    .append(Msg.text(" (" + methodName(method) + (e.professor.isEmpty() ? "" : " · " + e.professor) + ")", ChatFormatting.DARK_GRAY)));
            sp.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7f, 1.3f);
        }
        sync(pm.id);
        return new TeachResult(Outcome.OK, List.of());
    }

    public static boolean forget(PlayerMagic pm, String spellId, boolean silent) {
        SpellEntry e = pm.spells.remove(spellId);
        if (e == null) return false;
        dirty();
        ServerPlayer sp = online(pm.id);
        if (sp != null && !silent && e.learned()) {
            sp.sendSystemMessage(Msg.warn(String.format(cfg().mensagens.esqueceu, spellName(spellId))));
        }
        sync(pm.id);
        return true;
    }

    /** Define o nivel de dominio (1..N). Nivel 0 = esquecer. */
    public static void setLevel(PlayerMagic pm, SpellDef def, int level, Actor actor) {
        ProgConfig c = cfg();
        if (level <= 0) {
            forget(pm, def.id, false);
            return;
        }
        level = Math.min(level, c.levelCount());
        if (!pm.knows(def.id)) teach(pm, def, "professor", actor, true, false);
        SpellEntry e = pm.entry(def.id);
        int old = e.nivel;
        e.nivel = level;
        double need = c.levelPoints(level);
        if (level > old) e.pontos = Math.max(e.pontos, need);
        else e.pontos = Math.min(e.pontos, need);
        dirty();
        ServerPlayer sp = online(pm.id);
        if (sp != null && level != old) {
            if (level > old) {
                sp.sendSystemMessage(Msg.ok(String.format(c.mensagens.subiu_nivel, def.nome, c.levelName(level)))
                        .append(Msg.text(actor == null ? "" : " (avaliado por " + actor.name() + ")", ChatFormatting.DARK_GRAY)));
                sp.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 1.0f);
            } else {
                sp.sendSystemMessage(Msg.warn("Seu domínio de " + def.nome + " agora é " + c.levelName(level) + "."));
            }
        }
    }

    // ================================================================== dominio por uso

    public static long today() {
        try {
            return LocalDate.now(ZoneId.of(cfg().fuso_horario)).toEpochDay();
        } catch (Exception e) {
            return LocalDate.now().toEpochDay();
        }
    }

    public static Zone zoneAt(ServerPlayer sp, String tipo) {
        String dim = sp.level().dimension().location().toString();
        for (Zone z : data().zones.values()) {
            if (!z.tipo.equals(tipo) || !z.dim.equals(dim)) continue;
            double dx = sp.getX() - (z.x + 0.5), dy = sp.getY() - (z.y + 0.5), dz = sp.getZ() - (z.z + 0.5);
            if (dx * dx + dy * dy + dz * dz <= (double) z.raio * z.raio) return z;
        }
        return null;
    }

    /** Chamado a cada conjuracao aceita. */
    public static void onCast(ServerPlayer sp, Spell spell) {
        if (!ready() || spell == null || sp instanceof FakePlayer) return;
        ProgConfig c = cfg();
        if (!c.dominio.evolucao_por_uso) return;
        PlayerMagic pm = data().peek(sp.getUUID());
        if (pm == null) return;
        SpellEntry e = pm.entry(spell.id);
        if (e == null || !e.learned()) return;
        int maxUse = Math.min(c.levelCount(), Math.max(1, c.levelIndex(c.dominio.nivel_maximo_por_uso)));
        if (e.nivel >= maxUse) return;
        long now = System.currentTimeMillis();
        if (now - e.ultimoPontuado < c.dominio.intervalo_minimo_segundos * 1000L) return;
        long day = today();
        if (e.diaPontos != day) {
            e.diaPontos = day;
            e.pontosHoje = 0;
        }
        double room = c.dominio.limite_pontos_por_dia - e.pontosHoje;
        if (room <= 0) return;
        double gain = c.dominio.pontos_por_uso;
        if (zoneAt(sp, "treino") != null) gain *= c.dominio.multiplicador_zona_treino;
        gain = Math.min(gain, room);
        if (gain <= 0) return;
        e.pontos += gain;
        e.pontosHoje += gain;
        e.ultimoPontuado = now;
        while (e.nivel < maxUse && e.pontos >= c.levelPoints(e.nivel + 1)) {
            e.nivel++;
            sp.sendSystemMessage(Msg.ok(String.format(c.mensagens.subiu_nivel, spellName(spell.id), c.levelName(e.nivel))));
            sp.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 1.0f);
        }
        dirty();
    }

    // ================================================================== Livro de Feiticos original (XP)

    public static SpellProgress.Result learnByXp(ServerPlayer sp, Spell spell) {
        PlayerMagic pm = of(sp);
        if (pm.knows(spell.id)) return SpellProgress.Result.ALREADY;
        SpellDef def = cfg().spell(spell.id);
        if (def == null || !def.metodos.contains("xp")) {
            sp.sendSystemMessage(Msg.err(cfg().mensagens.metodo_xp_bloqueado));
            return SpellProgress.Result.LOCKED;
        }
        List<Component> miss = missing(pm, def, "xp", new Actor(sp.getGameProfile().getName(), sp.getUUID(), false, false));
        if (!miss.isEmpty()) {
            sp.sendSystemMessage(Msg.err("Você ainda não pode aprender " + def.nome + ":").append(missingText(miss)));
            return SpellProgress.Result.LOCKED;
        }
        int cost = Math.max(0, def.custo_xp);
        if (!sp.isCreative()) {
            if (sp.experienceLevel < cost) return SpellProgress.Result.TOO_POOR;
            sp.giveExperienceLevels(-cost);
        }
        teach(pm, def, "xp", Actor.system("Livro de Feitiços"), true, false);
        return SpellProgress.Result.OK;
    }

    /** Os comandos /wand do Wizarding Wands mexem no bitmask direto; traduzimos para o nosso registro. */
    public static void applyLegacyMask(ServerPlayer sp, int mask) {
        PlayerMagic pm = of(sp);
        int current = bitmask(sp);
        Actor a = Actor.system("Comando /wand");
        for (Spell s : Spell.values()) {
            if (s.ordinal() >= 32) continue;
            int bit = 1 << s.ordinal();
            SpellDef def = cfg().spell(s.id);
            if ((mask & bit) != 0 && (current & bit) == 0 && def != null) teach(pm, def, "admin", a, true, true);
            if ((mask & bit) == 0 && (current & bit) != 0) forget(pm, s.id, true);
        }
        sync(sp.getUUID());
    }

    // ================================================================== login

    public static void onLogin(ServerPlayer sp) {
        if (!ready() || sp instanceof FakePlayer) return;
        ProgConfig c = cfg();
        PlayerMagic pm = of(sp);
        if (!pm.inicializado) {
            pm.inicializado = true;
            if (pm.ano <= 0) pm.ano = c.ano_inicial;
            if (c.importar_progresso_antigo) {
                try {
                    CompoundTag old = sp.getData(ModAttachments.PROGRESS);
                    int bits = old.getInt("Learned");
                    for (Spell s : Spell.values()) {
                        SpellDef def = c.spell(s.id);
                        if (def != null && s.ordinal() < 32 && (bits & (1 << s.ordinal())) != 0) {
                            teach(pm, def, "importado", Actor.system("Progresso antigo"), true, true);
                        }
                    }
                } catch (Throwable t) {
                    WWProgressao.LOGGER.warn("[wwprogressao] nao consegui importar o progresso antigo de {}", pm.name, t);
                }
            }
            for (SpellDef def : c.spells()) {
                if (def.inicial) teach(pm, def, "inicial", Actor.system("Conhecimento inicial"), true, true);
            }
            dirty();
        }
        sync(sp.getUUID());
    }

    // ================================================================== texto

    public static String date(long ms) {
        if (ms <= 0) return "?";
        ZoneId zone;
        try {
            zone = ZoneId.of(cfg().fuso_horario);
        } catch (Exception e) {
            zone = ZoneId.systemDefault();
        }
        return DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(zone).format(Instant.ofEpochMilli(ms));
    }

    public static MutableComponent levelText(int level) {
        ProgConfig c = cfg();
        return Component.literal(c.levelName(level)).withStyle(Msg.color(c.levelColor(level), ChatFormatting.WHITE));
    }

    /** "82/150" rumo ao proximo nivel, ou "máximo". */
    public static String pointsText(SpellEntry e) {
        ProgConfig c = cfg();
        if (e.nivel >= c.levelCount()) return "máximo";
        return (int) Math.floor(e.pontos) + "/" + (int) c.levelPoints(e.nivel + 1);
    }
}
