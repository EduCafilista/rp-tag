package dev.wwprogressao.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.*;

/** Registro individual de conhecimento magico de um jogador. */
public class PlayerMagic {

    public enum Status { APRENDENDO, APRENDIDO }

    public static class SpellEntry {
        public String id;
        public Status status = Status.APRENDENDO;
        /** 0 = desconhecido; 1..N = niveis da config. */
        public int nivel = 0;
        public double pontos = 0;
        public long aprendidoEm = 0;
        public String professor = "";
        public String professorId = "";
        public String metodo = "";
        /** Progresso de estudo em andamento (manuscrito/biblioteca/aula). */
        public int progresso = 0;
        public String metodoProgresso = "";
        public long diaPontos = 0;
        public double pontosHoje = 0;
        public long ultimoPontuado = 0;

        public boolean learned() { return status == Status.APRENDIDO; }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("id", id);
            t.putString("status", status.name());
            t.putInt("nivel", nivel);
            t.putDouble("pontos", pontos);
            t.putLong("aprendidoEm", aprendidoEm);
            t.putString("professor", professor);
            t.putString("professorId", professorId);
            t.putString("metodo", metodo);
            t.putInt("progresso", progresso);
            t.putString("metodoProgresso", metodoProgresso);
            t.putLong("diaPontos", diaPontos);
            t.putDouble("pontosHoje", pontosHoje);
            t.putLong("ultimoPontuado", ultimoPontuado);
            return t;
        }

        static SpellEntry load(CompoundTag t) {
            SpellEntry e = new SpellEntry();
            e.id = t.getString("id");
            try {
                e.status = Status.valueOf(t.getString("status"));
            } catch (Exception ex) {
                e.status = Status.APRENDENDO;
            }
            e.nivel = t.getInt("nivel");
            e.pontos = t.getDouble("pontos");
            e.aprendidoEm = t.getLong("aprendidoEm");
            e.professor = t.getString("professor");
            e.professorId = t.getString("professorId");
            e.metodo = t.getString("metodo");
            e.progresso = t.getInt("progresso");
            e.metodoProgresso = t.getString("metodoProgresso");
            e.diaPontos = t.getLong("diaPontos");
            e.pontosHoje = t.getDouble("pontosHoje");
            e.ultimoPontuado = t.getLong("ultimoPontuado");
            return e;
        }
    }

    public final UUID id;
    public String name;
    public int ano = 1;
    public boolean inicializado = false;
    public boolean tutorAutorizado = false;
    public final Map<String, SpellEntry> spells = new LinkedHashMap<>();
    /** Feiticos com aprovacao de professor. */
    public final Set<String> aprovacoes = new LinkedHashSet<>();
    /** Feiticos com autorizacao administrativa. */
    public final Set<String> autorizacoes = new LinkedHashSet<>();
    /** Feiticos cujas aulas o jogador assistiu. */
    public final Set<String> aulas = new LinkedHashSet<>();
    /** Eventos/marcos que o jogador participou. */
    public final Set<String> eventos = new LinkedHashSet<>();
    public long ultimaPesquisa = 0;
    public long ultimoManuscrito = 0;

    public PlayerMagic(UUID id, String name) {
        this.id = id;
        this.name = name == null ? "?" : name;
    }

    public SpellEntry entry(String spellId) { return spells.get(spellId); }

    public SpellEntry entryOrCreate(String spellId) {
        return spells.computeIfAbsent(spellId, k -> {
            SpellEntry e = new SpellEntry();
            e.id = k;
            return e;
        });
    }

    public boolean knows(String spellId) {
        SpellEntry e = spells.get(spellId);
        return e != null && e.learned();
    }

    public int level(String spellId) {
        SpellEntry e = spells.get(spellId);
        return e != null && e.learned() ? Math.max(1, e.nivel) : 0;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putUUID("uuid", id);
        t.putString("name", name);
        t.putInt("ano", ano);
        t.putBoolean("inicializado", inicializado);
        t.putBoolean("tutor", tutorAutorizado);
        ListTag list = new ListTag();
        for (SpellEntry e : spells.values()) list.add(e.save());
        t.put("feiticos", list);
        t.put("aprovacoes", strings(aprovacoes));
        t.put("autorizacoes", strings(autorizacoes));
        t.put("aulas", strings(aulas));
        t.put("eventos", strings(eventos));
        t.putLong("ultimaPesquisa", ultimaPesquisa);
        t.putLong("ultimoManuscrito", ultimoManuscrito);
        return t;
    }

    public static PlayerMagic load(CompoundTag t) {
        PlayerMagic p = new PlayerMagic(t.getUUID("uuid"), t.getString("name"));
        p.ano = t.getInt("ano");
        p.inicializado = t.getBoolean("inicializado");
        p.tutorAutorizado = t.getBoolean("tutor");
        ListTag list = t.getList("feiticos", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            SpellEntry e = SpellEntry.load(list.getCompound(i));
            if (e.id != null && !e.id.isEmpty()) p.spells.put(e.id, e);
        }
        readStrings(t, "aprovacoes", p.aprovacoes);
        readStrings(t, "autorizacoes", p.autorizacoes);
        readStrings(t, "aulas", p.aulas);
        readStrings(t, "eventos", p.eventos);
        p.ultimaPesquisa = t.getLong("ultimaPesquisa");
        p.ultimoManuscrito = t.getLong("ultimoManuscrito");
        return p;
    }

    static ListTag strings(Collection<String> values) {
        ListTag l = new ListTag();
        for (String s : values) l.add(StringTag.valueOf(s));
        return l;
    }

    static void readStrings(CompoundTag t, String key, Collection<String> out) {
        ListTag l = t.getList(key, Tag.TAG_STRING);
        for (int i = 0; i < l.size(); i++) out.add(l.getString(i));
    }
}
