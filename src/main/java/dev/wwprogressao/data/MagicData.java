package dev.wwprogressao.data;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.*;

/**
 * Tudo que precisa sobreviver a reinicios fica aqui, salvo junto com o mundo
 * (world/data/wwprogressao.dat): jogadores, professores, turmas e zonas.
 * Fica no servidor e nao depende do jogador estar online, entao da para ensinar,
 * consultar e remover conhecimento de quem esta offline.
 */
public class MagicData extends SavedData {

    public static final String FILE = "wwprogressao";

    public static class Teacher {
        public final UUID id;
        public String name;
        public boolean todos = false;
        public final Set<String> feiticos = new LinkedHashSet<>();
        public final Set<String> categorias = new LinkedHashSet<>();

        public Teacher(UUID id, String name) { this.id = id; this.name = name; }
    }

    public static class Turma {
        public final String nome;
        public int ano = 0;
        public final Set<UUID> membros = new LinkedHashSet<>();

        public Turma(String nome) { this.nome = nome; }
    }

    public static class Zone {
        public String nome;
        /** "treino" ou "biblioteca" */
        public String tipo;
        public String dim;
        public int x, y, z, raio;
    }

    public final Map<UUID, PlayerMagic> players = new LinkedHashMap<>();
    public final Map<UUID, Teacher> teachers = new LinkedHashMap<>();
    public final Map<String, Turma> turmas = new LinkedHashMap<>();
    public final Map<String, Zone> zones = new LinkedHashMap<>();

    public static MagicData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(MagicData::new, MagicData::load, null), FILE);
    }

    public PlayerMagic peek(UUID id) { return players.get(id); }

    public PlayerMagic player(UUID id, String name) {
        PlayerMagic p = players.get(id);
        if (p == null) {
            p = new PlayerMagic(id, name);
            p.ano = dev.wwprogressao.config.ProgConfig.get().ano_inicial;
            players.put(id, p);
            setDirty();
        } else if (name != null && !name.isEmpty() && !name.equals(p.name)) {
            p.name = name;
            setDirty();
        }
        return p;
    }

    public String nameOf(UUID id) {
        PlayerMagic p = players.get(id);
        if (p != null) return p.name;
        Teacher t = teachers.get(id);
        return t != null ? t.name : id.toString().substring(0, 8);
    }

    // ------------------------------------------------------------------ NBT

    public static MagicData load(CompoundTag tag, HolderLookup.Provider registries) {
        MagicData d = new MagicData();
        ListTag ps = tag.getList("jogadores", Tag.TAG_COMPOUND);
        for (int i = 0; i < ps.size(); i++) {
            PlayerMagic p = PlayerMagic.load(ps.getCompound(i));
            d.players.put(p.id, p);
        }
        ListTag ts = tag.getList("professores", Tag.TAG_COMPOUND);
        for (int i = 0; i < ts.size(); i++) {
            CompoundTag c = ts.getCompound(i);
            Teacher t = new Teacher(c.getUUID("uuid"), c.getString("name"));
            t.todos = c.getBoolean("todos");
            PlayerMagic.readStrings(c, "feiticos", t.feiticos);
            PlayerMagic.readStrings(c, "categorias", t.categorias);
            d.teachers.put(t.id, t);
        }
        ListTag tu = tag.getList("turmas", Tag.TAG_COMPOUND);
        for (int i = 0; i < tu.size(); i++) {
            CompoundTag c = tu.getCompound(i);
            Turma t = new Turma(c.getString("nome"));
            t.ano = c.getInt("ano");
            ListTag m = c.getList("membros", Tag.TAG_STRING);
            for (int j = 0; j < m.size(); j++) {
                try {
                    t.membros.add(UUID.fromString(m.getString(j)));
                } catch (IllegalArgumentException ignored) {
                }
            }
            d.turmas.put(t.nome.toLowerCase(Locale.ROOT), t);
        }
        ListTag zs = tag.getList("zonas", Tag.TAG_COMPOUND);
        for (int i = 0; i < zs.size(); i++) {
            CompoundTag c = zs.getCompound(i);
            Zone z = new Zone();
            z.nome = c.getString("nome");
            z.tipo = c.getString("tipo");
            z.dim = c.getString("dim");
            z.x = c.getInt("x");
            z.y = c.getInt("y");
            z.z = c.getInt("z");
            z.raio = c.getInt("raio");
            d.zones.put(z.nome.toLowerCase(Locale.ROOT), z);
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag ps = new ListTag();
        for (PlayerMagic p : players.values()) ps.add(p.save());
        tag.put("jogadores", ps);

        ListTag ts = new ListTag();
        for (Teacher t : teachers.values()) {
            CompoundTag c = new CompoundTag();
            c.putUUID("uuid", t.id);
            c.putString("name", t.name);
            c.putBoolean("todos", t.todos);
            c.put("feiticos", PlayerMagic.strings(t.feiticos));
            c.put("categorias", PlayerMagic.strings(t.categorias));
            ts.add(c);
        }
        tag.put("professores", ts);

        ListTag tu = new ListTag();
        for (Turma t : turmas.values()) {
            CompoundTag c = new CompoundTag();
            c.putString("nome", t.nome);
            c.putInt("ano", t.ano);
            List<String> ids = new ArrayList<>();
            for (UUID u : t.membros) ids.add(u.toString());
            c.put("membros", PlayerMagic.strings(ids));
            tu.add(c);
        }
        tag.put("turmas", tu);

        ListTag zs = new ListTag();
        for (Zone z : zones.values()) {
            CompoundTag c = new CompoundTag();
            c.putString("nome", z.nome);
            c.putString("tipo", z.tipo);
            c.putString("dim", z.dim);
            c.putInt("x", z.x);
            c.putInt("y", z.y);
            c.putInt("z", z.z);
            c.putInt("raio", z.raio);
            zs.add(c);
        }
        tag.put("zonas", zs);
        return tag;
    }
}
