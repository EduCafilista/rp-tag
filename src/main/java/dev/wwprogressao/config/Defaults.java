package dev.wwprogressao.config;

import dev.wwprogressao.config.ProgConfig.CategoryDef;
import dev.wwprogressao.config.ProgConfig.LootDef;
import dev.wwprogressao.config.ProgConfig.PreReq;
import dev.wwprogressao.config.ProgConfig.SpellDef;

import java.util.ArrayList;
import java.util.List;

/** Valores iniciais da config. Depois de gerado, vale o que estiver no JSON. */
final class Defaults {
    private Defaults() {}

    private static final List<String> BASICOS = List.of("professor", "aula", "livro", "pergaminho", "biblioteca", "tutor");
    private static final List<String> INTERMEDIARIOS = List.of("professor", "aula", "livro", "pergaminho", "manuscrito", "biblioteca", "tutor");
    private static final List<String> AVANCADOS = List.of("professor", "aula", "manuscrito");
    private static final List<String> PROIBIDOS = List.of("professor", "manuscrito");

    static List<CategoryDef> categorias() {
        List<CategoryDef> l = new ArrayList<>();
        l.add(new CategoryDef("basico", "Feitiços básicos", "white"));
        l.add(new CategoryDef("intermediario", "Feitiços intermediários", "yellow"));
        l.add(new CategoryDef("avancado", "Feitiços avançados", "gold"));
        l.add(new CategoryDef("defensivo", "Feitiços defensivos", "aqua"));
        l.add(new CategoryDef("ofensivo", "Feitiços ofensivos", "red"));
        l.add(new CategoryDef("utilidade", "Feitiços de utilidade", "green"));
        CategoryDef proibido = new CategoryDef("proibido", "Feitiços proibidos", "dark_red");
        proibido.requisitos.autorizacao_admin = true;
        l.add(proibido);
        l.add(new CategoryDef("especial", "Magias especiais e raras", "light_purple"));
        return l;
    }

    static List<SpellDef> feiticos() {
        List<SpellDef> l = new ArrayList<>();
        SpellDef lumos = s(l, "lumos", "Lumos", 1, 0, BASICOS, "basico", "utilidade");
        lumos.inicial = true;
        s(l, "wingardium_leviosa", "Wingardium Leviosa", 1, 1, BASICOS, "basico", "utilidade").requisitos.feiticos.add(req("lumos"));
        s(l, "alohomora", "Alohomora", 1, 1, BASICOS, "basico", "utilidade").requisitos.feiticos.add(req("lumos"));
        SpellDef expelliarmus = s(l, "expelliarmus", "Expelliarmus", 1, 2, BASICOS, "basico", "defensivo");
        expelliarmus.requisitos.aula_obrigatoria = true;
        s(l, "episkey", "Episkey", 2, 2, BASICOS, "basico", "utilidade", "defensivo").requisitos.feiticos.add(req("lumos"));

        s(l, "accio", "Accio", 2, 2, INTERMEDIARIOS, "intermediario", "utilidade").requisitos.feiticos.add(req("wingardium_leviosa", "praticante"));
        s(l, "aguamenti", "Aguamenti", 2, 3, INTERMEDIARIOS, "intermediario", "utilidade").requisitos.feiticos.add(req("alohomora"));
        s(l, "incendio", "Incendio", 2, 3, INTERMEDIARIOS, "intermediario", "ofensivo").requisitos.feiticos.add(req("aguamenti"));
        s(l, "depulso", "Depulso", 3, 4, INTERMEDIARIOS, "intermediario", "ofensivo").requisitos.feiticos.add(req("accio"));
        s(l, "glacius", "Glacius", 3, 5, INTERMEDIARIOS, "intermediario", "ofensivo").requisitos.feiticos.add(req("aguamenti", "praticante"));
        s(l, "stupefy", "Stupefy", 3, 5, INTERMEDIARIOS, "intermediario", "ofensivo", "defensivo").requisitos.feiticos.add(req("expelliarmus", "praticante"));

        s(l, "confringo", "Confringo", 4, 6, AVANCADOS, "avancado", "ofensivo").requisitos.feiticos.add(req("incendio", "praticante"));
        s(l, "petrificus_totalus", "Petrificus Totalus", 4, 8, AVANCADOS, "avancado", "ofensivo").requisitos.feiticos.add(req("stupefy", "praticante"));
        SpellDef protego = s(l, "protego", "Protego", 4, 5, AVANCADOS, "avancado", "defensivo");
        protego.requisitos.feiticos.add(req("expelliarmus", "proficiente"));
        protego.requisitos.feiticos.add(req("episkey"));
        SpellDef bombarda = s(l, "bombarda", "Bombarda", 5, 10, AVANCADOS, "avancado", "ofensivo");
        bombarda.requisitos.feiticos.add(req("confringo", "praticante"));
        bombarda.requisitos.feiticos.add(req("depulso"));
        bombarda.requisitos.aprovacao_professor = true;

        SpellDef patrono = s(l, "expecto_patronum", "Expecto Patronum", 6, 12, List.of("professor", "aula"), "especial", "avancado", "defensivo");
        patrono.requisitos.feiticos.add(req("protego", "praticante"));
        patrono.requisitos.aula_obrigatoria = true;
        patrono.requisitos.aprovacao_professor = true;

        s(l, "sectumsempra", "Sectumsempra", 6, 14, PROIBIDOS, "proibido", "ofensivo").requisitos.feiticos.add(req("petrificus_totalus", "proficiente"));
        s(l, "crucio", "Crucio", 7, 20, PROIBIDOS, "proibido", "ofensivo").requisitos.feiticos.add(req("sectumsempra", "praticante"));
        s(l, "avada_kedavra", "Avada Kedavra", 7, 30, PROIBIDOS, "proibido", "ofensivo").requisitos.feiticos.add(req("crucio", "proficiente"));
        return l;
    }

    static List<LootDef> loot() {
        List<LootDef> l = new ArrayList<>();
        l.add(new LootDef("minecraft:chests/simple_dungeon", "pergaminho", 0.15, "wingardium_leviosa", "alohomora", "episkey", "aguamenti"));
        l.add(new LootDef("minecraft:chests/abandoned_mineshaft", "pergaminho", 0.08, "accio", "incendio", "aguamenti"));
        l.add(new LootDef("minecraft:chests/stronghold_library", "manuscrito", 0.35, "glacius", "depulso", "confringo", "petrificus_totalus"));
        l.add(new LootDef("minecraft:chests/woodland_mansion", "manuscrito", 0.20, "stupefy", "protego"));
        l.add(new LootDef("minecraft:chests/ancient_city", "manuscrito", 0.10, "sectumsempra"));
        return l;
    }

    private static SpellDef s(List<SpellDef> l, String id, String nome, int ano, int xp, List<String> metodos, String... cats) {
        SpellDef d = new SpellDef();
        d.id = id;
        d.nome = nome;
        d.ano_minimo = ano;
        d.custo_xp = xp;
        d.metodos = new ArrayList<>(metodos);
        d.categorias = new ArrayList<>(List.of(cats));
        l.add(d);
        return d;
    }

    private static PreReq req(String id) { return new PreReq(id, "aprendido"); }

    private static PreReq req(String id, String dominio) { return new PreReq(id, dominio); }
}
