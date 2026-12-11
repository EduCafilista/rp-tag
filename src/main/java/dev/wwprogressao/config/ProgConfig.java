package dev.wwprogressao.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.wizardwands.spell.Spell;
import dev.wwprogressao.WWProgressao;
import net.neoforged.fml.loading.FMLPaths;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Arquivo config/wwprogressao/progressao.json.
 * Os nomes dos campos sao exatamente os nomes que aparecem no JSON.
 * Tudo aqui pode ser editado e recarregado com /magia recarregar, sem recompilar.
 */
public class ProgConfig {

    // ------------------------------------------------------------------ campos do JSON

    public String _leia_me = "Edite e use /magia recarregar. Metodos validos: professor, aula, livro, pergaminho, manuscrito, biblioteca, tutor, xp. "
            + "Requisitos: feiticos (com dominio minimo), aprovacao_professor, autorizacao_admin, aula_obrigatoria, eventos. "
            + "Categorias tambem podem ter requisitos e eles valem para todos os feiticos da categoria.";

    /** Nivel de permissao (op) que conta como administrador da magia. */
    public int nivel_permissao_admin = 2;
    /** Jogador no modo criativo ignora as restricoes. */
    public boolean criativo_ignora_restricoes = true;
    /** FakePlayers (Deployer do Create, etc.) podem conjurar? Falso impede contornar a progressao com automacao. */
    public boolean jogadores_falsos_podem_conjurar = false;
    /** Feitico do Wizarding Wands que nao estiver na lista abaixo fica bloqueado. (Novos feiticos sao adicionados sozinhos ao recarregar.) */
    public boolean bloquear_feiticos_nao_configurados = true;
    /** Na primeira entrada com o addon, aproveitar os feiticos que o jogador ja tinha comprado no Livro de Feiticos original. */
    public boolean importar_progresso_antigo = false;
    public String fuso_horario = "America/Sao_Paulo";
    /** Raio (blocos) em que os jogadores recebem o convite clicavel de uma aula. */
    public int raio_convite_aula = 32;
    /** Distancia maxima entre tutor e aluno. */
    public int raio_tutor = 16;
    /** Ano escolar com que um jogador novo comeca. */
    public int ano_inicial = 1;
    public int ano_maximo = 7;
    /** Professores (alem de admins) podem mudar o ano escolar dos alunos. */
    public boolean professores_definem_ano = true;

    public Dominio dominio = new Dominio();
    public Estudo estudo = new Estudo();
    public Mensagens mensagens = new Mensagens();
    public List<CategoryDef> categorias = Defaults.categorias();
    public List<SpellDef> feiticos = Defaults.feiticos();
    public List<LootDef> loot = Defaults.loot();

    // ------------------------------------------------------------------ sub-estruturas

    public static class Dominio {
        public String nome_desconhecido = "Desconhecido";
        /** Em ordem. O primeiro e o nivel recebido ao aprender. "pontos" = total acumulado para chegar no nivel. */
        public List<LevelDef> niveis = new ArrayList<>(List.of(
                new LevelDef("aprendido", "Aprendido", 0, "white"),
                new LevelDef("praticante", "Praticante", 40, "green"),
                new LevelDef("proficiente", "Proficiente", 150, "aqua"),
                new LevelDef("mestre", "Mestre", 400, "gold")));
        /** Se falso, o dominio so sobe pela avaliacao dos professores. */
        public boolean evolucao_por_uso = true;
        public double pontos_por_uso = 1.0;
        /** Pontos maximos por feitico por dia (dia real, no fuso configurado). Evita "farmar" spam. */
        public double limite_pontos_por_dia = 20.0;
        /** Usos mais proximos que isso nao rendem pontos. */
        public int intervalo_minimo_segundos = 4;
        /** Multiplicador dos pontos dentro de uma zona de treino (/magia zona). */
        public double multiplicador_zona_treino = 2.0;
        /** Nivel mais alto que se alcanca so usando. Acima disso, so com avaliacao de professor. */
        public String nivel_maximo_por_uso = "proficiente";
        /** Nivel mais alto que um professor (nao admin) pode conceder. */
        public String nivel_maximo_professor = "mestre";
    }

    public static class Estudo {
        public String item_livro = "minecraft:book";
        public String item_pergaminho = "minecraft:paper";
        public String item_manuscrito = "minecraft:paper";
        public String item_grimorio = "minecraft:enchanted_book";
        public boolean consumir_livro = false;
        public boolean consumir_pergaminho = true;
        public boolean consumir_manuscrito = true;
        /** Sessoes de estudo padrao para decifrar um manuscrito (cada feitico pode mudar). */
        public int estudos_manuscrito_padrao = 3;
        public int minutos_entre_estudos_manuscrito = 10;
        /** Pesquisas padrao na biblioteca para descobrir um feitico (cada feitico pode mudar). */
        public int pesquisas_biblioteca_padrao = 4;
        public int minutos_entre_pesquisas = 15;
        /** Dominio minimo padrao para um tutor ensinar um feitico. */
        public String dominio_minimo_tutor_padrao = "proficiente";
    }

    public static class Mensagens {
        public String nao_aprendido = "Você ainda não aprendeu este feitiço.";
        public String metodo_xp_bloqueado = "Este feitiço não pode ser comprado no Livro de Feitiços. Procure um professor, uma aula ou outros estudos.";
        public String aprendeu = "Você aprendeu %s!";
        public String esqueceu = "Você não conhece mais %s.";
        public String subiu_nivel = "Seu domínio de %s subiu para %s!";
    }

    public static class LevelDef {
        public String id;
        public String nome;
        public double pontos;
        public String cor;

        public LevelDef() {}

        public LevelDef(String id, String nome, double pontos, String cor) {
            this.id = id; this.nome = nome; this.pontos = pontos; this.cor = cor;
        }
    }

    public static class Requisitos {
        public List<PreReq> feiticos = new ArrayList<>();
        public boolean aprovacao_professor = false;
        public boolean autorizacao_admin = false;
        public boolean aula_obrigatoria = false;
        public List<String> eventos = new ArrayList<>();
    }

    public static class PreReq {
        public String id;
        public String dominio = "aprendido";

        public PreReq() {}

        public PreReq(String id, String dominio) { this.id = id; this.dominio = dominio; }
    }

    public static class CategoryDef {
        public String id;
        public String nome;
        public String cor = "white";
        public Requisitos requisitos = new Requisitos();

        public CategoryDef() {}

        public CategoryDef(String id, String nome, String cor) { this.id = id; this.nome = nome; this.cor = cor; }
    }

    public static class SpellDef {
        public String id;
        public String nome;
        public List<String> categorias = new ArrayList<>();
        /** Ano escolar minimo (0 = qualquer). */
        public int ano_minimo = 0;
        /** Se tiver algo, so alunos destes anos podem aprender (exclusivo de etapa). */
        public List<Integer> anos_exclusivos = new ArrayList<>();
        public List<String> metodos = new ArrayList<>();
        public Requisitos requisitos = new Requisitos();
        /** Todo jogador novo ja comeca sabendo. */
        public boolean inicial = false;
        /** Bloqueia o uso para todos, mesmo quem aprendeu (ex.: suspender um feitico em um evento). */
        public boolean desativado = false;
        /** Custo em niveis de XP se o metodo "xp" (Livro de Feiticos original) estiver liberado. */
        public int custo_xp = 5;
        /** 0 = usa o padrao de "estudo". */
        public int estudos_manuscrito = 0;
        public int pesquisas_biblioteca = 0;
        /** Vazio = usa o padrao de "estudo". */
        public String dominio_minimo_tutor = "";

        public SpellDef() {}
    }

    public static class LootDef {
        /** Tabela de loot, ex.: minecraft:chests/simple_dungeon */
        public String tabela;
        /** pergaminho, manuscrito ou livro */
        public String tipo = "pergaminho";
        /** Um destes feiticos e sorteado. */
        public List<String> feiticos = new ArrayList<>();
        public double chance = 0.1;

        public LootDef() {}

        public LootDef(String tabela, String tipo, double chance, String... feiticos) {
            this.tabela = tabela; this.tipo = tipo; this.chance = chance; this.feiticos = new ArrayList<>(List.of(feiticos));
        }
    }

    // ------------------------------------------------------------------ indices (nao vao para o JSON)

    private transient Map<String, SpellDef> spellIndex = new LinkedHashMap<>();
    private transient Map<String, CategoryDef> categoryIndex = new LinkedHashMap<>();

    public SpellDef spell(String id) {
        return id == null ? null : spellIndex.get(id.toLowerCase(Locale.ROOT));
    }

    public CategoryDef category(String id) {
        return id == null ? null : categoryIndex.get(id.toLowerCase(Locale.ROOT));
    }

    public Collection<SpellDef> spells() { return spellIndex.values(); }

    public Collection<CategoryDef> categories() { return categoryIndex.values(); }

    public List<String> spellIds() { return new ArrayList<>(spellIndex.keySet()); }

    public List<String> categoryIds() { return new ArrayList<>(categoryIndex.keySet()); }

    /** Nivel de dominio: 0 = desconhecido, 1..N = niveis da lista. */
    public int levelCount() { return dominio.niveis.size(); }

    public String levelName(int level) {
        if (level <= 0) return dominio.nome_desconhecido;
        int i = Math.min(level, levelCount()) - 1;
        return dominio.niveis.get(i).nome;
    }

    public String levelColor(int level) {
        if (level <= 0) return "gray";
        int i = Math.min(level, levelCount()) - 1;
        return dominio.niveis.get(i).cor == null ? "white" : dominio.niveis.get(i).cor;
    }

    /** Pontos totais para chegar ao nivel (1..N). */
    public double levelPoints(int level) {
        if (level <= 1) return 0;
        return dominio.niveis.get(Math.min(level, levelCount()) - 1).pontos;
    }

    /** Aceita o id ("praticante"), o nome ("Praticante") ou o numero (2). Retorna -1 se nao achar. */
    public int levelIndex(String text) {
        if (text == null || text.isBlank()) return -1;
        String t = text.trim().toLowerCase(Locale.ROOT);
        if (t.equals("desconhecido") || t.equals(dominio.nome_desconhecido.toLowerCase(Locale.ROOT))) return 0;
        try {
            int n = Integer.parseInt(t);
            return (n >= 0 && n <= levelCount()) ? n : -1;
        } catch (NumberFormatException ignored) {
        }
        for (int i = 0; i < dominio.niveis.size(); i++) {
            LevelDef l = dominio.niveis.get(i);
            if (t.equals(l.id.toLowerCase(Locale.ROOT)) || t.equals(l.nome.toLowerCase(Locale.ROOT))) return i + 1;
        }
        return -1;
    }

    public List<String> levelIds() {
        List<String> out = new ArrayList<>();
        for (LevelDef l : dominio.niveis) out.add(l.id);
        return out;
    }

    /** Requisitos do feitico + os das categorias dele, juntos. */
    public Requisitos mergedRequirements(SpellDef def) {
        Requisitos r = new Requisitos();
        List<Requisitos> all = new ArrayList<>();
        if (def.requisitos != null) all.add(def.requisitos);
        for (String c : def.categorias) {
            CategoryDef cd = category(c);
            if (cd != null && cd.requisitos != null) all.add(cd.requisitos);
        }
        for (Requisitos q : all) {
            if (q.feiticos != null) r.feiticos.addAll(q.feiticos);
            r.aprovacao_professor |= q.aprovacao_professor;
            r.autorizacao_admin |= q.autorizacao_admin;
            r.aula_obrigatoria |= q.aula_obrigatoria;
            if (q.eventos != null) for (String e : q.eventos) if (!r.eventos.contains(e)) r.eventos.add(e);
        }
        return r;
    }

    public int manuscriptStudies(SpellDef d) {
        return d.estudos_manuscrito > 0 ? d.estudos_manuscrito : Math.max(1, estudo.estudos_manuscrito_padrao);
    }

    public int libraryResearches(SpellDef d) {
        return d.pesquisas_biblioteca > 0 ? d.pesquisas_biblioteca : Math.max(1, estudo.pesquisas_biblioteca_padrao);
    }

    public int tutorMinLevel(SpellDef d) {
        int l = levelIndex(d.dominio_minimo_tutor);
        if (l < 1) l = levelIndex(estudo.dominio_minimo_tutor_padrao);
        return Math.max(1, l);
    }

    // ------------------------------------------------------------------ carregar / salvar

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static ProgConfig INSTANCE;

    public static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("wwprogressao").resolve("progressao.json");
    }

    public static ProgConfig get() {
        if (INSTANCE == null) reload();
        return INSTANCE;
    }

    /** Recarrega do disco. Retorna uma lista de avisos (vazia se estiver tudo certo). */
    public static synchronized List<String> reload() {
        List<String> warnings = new ArrayList<>();
        Path f = file();
        ProgConfig cfg = null;
        try {
            if (Files.exists(f)) {
                cfg = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), ProgConfig.class);
            }
        } catch (Exception e) {
            warnings.add("Erro lendo " + f.getFileName() + ": " + e.getMessage() + " (mantida a configuracao anterior)");
            WWProgressao.LOGGER.error("[wwprogressao] erro lendo a config", e);
            if (INSTANCE != null) return warnings;
        }
        boolean create = cfg == null;
        if (cfg == null) cfg = new ProgConfig();
        boolean changed = cfg.normalize(warnings);
        INSTANCE = cfg;
        if (create || changed) save();
        return warnings;
    }

    public static synchronized void save() {
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Files.writeString(f, GSON.toJson(INSTANCE), StandardCharsets.UTF_8);
        } catch (Exception e) {
            WWProgressao.LOGGER.error("[wwprogressao] erro salvando a config", e);
        }
    }

    /** Arruma nulos, monta os indices e acrescenta feiticos do mod que faltarem. Retorna true se mudou algo que vale salvar. */
    private boolean normalize(List<String> warnings) {
        boolean changed = false;
        if (dominio == null) { dominio = new Dominio(); changed = true; }
        if (dominio.niveis == null || dominio.niveis.isEmpty()) { dominio.niveis = new Dominio().niveis; changed = true; }
        if (estudo == null) { estudo = new Estudo(); changed = true; }
        if (mensagens == null) { mensagens = new Mensagens(); changed = true; }
        if (categorias == null) { categorias = new ArrayList<>(); changed = true; }
        if (feiticos == null) { feiticos = new ArrayList<>(); changed = true; }
        if (loot == null) { loot = new ArrayList<>(); changed = true; }

        categoryIndex = new LinkedHashMap<>();
        for (CategoryDef c : categorias) {
            if (c == null || c.id == null) continue;
            c.id = c.id.toLowerCase(Locale.ROOT);
            if (c.nome == null) c.nome = c.id;
            if (c.requisitos == null) c.requisitos = new Requisitos();
            fix(c.requisitos);
            categoryIndex.put(c.id, c);
        }

        spellIndex = new LinkedHashMap<>();
        for (SpellDef s : feiticos) {
            if (s == null || s.id == null) continue;
            s.id = s.id.toLowerCase(Locale.ROOT);
            if (s.nome == null) s.nome = pretty(s.id);
            if (s.categorias == null) s.categorias = new ArrayList<>();
            if (s.anos_exclusivos == null) s.anos_exclusivos = new ArrayList<>();
            if (s.metodos == null) s.metodos = new ArrayList<>();
            if (s.dominio_minimo_tutor == null) s.dominio_minimo_tutor = "";
            if (s.requisitos == null) s.requisitos = new Requisitos();
            fix(s.requisitos);
            for (String c : s.categorias) if (!categoryIndex.containsKey(c)) warnings.add("Feitico " + s.id + ": categoria desconhecida '" + c + "'");
            spellIndex.put(s.id, s);
        }

        // feiticos novos do Wizarding Wands que ainda nao estao na config
        try {
            for (Spell sp : Spell.values()) {
                if (!spellIndex.containsKey(sp.id)) {
                    SpellDef d = new SpellDef();
                    d.id = sp.id;
                    d.nome = pretty(sp.id);
                    d.categorias.add(categoryIndex.containsKey("especial") ? "especial" : "basico");
                    d.ano_minimo = 1;
                    d.metodos.addAll(List.of("professor", "aula"));
                    feiticos.add(d);
                    spellIndex.put(d.id, d);
                    warnings.add("Feitico novo do mod adicionado a config: " + d.id);
                    changed = true;
                }
            }
        } catch (Throwable t) {
            WWProgressao.LOGGER.warn("[wwprogressao] nao consegui ler a lista de feiticos do Wizarding Wands", t);
        }

        for (SpellDef s : spellIndex.values()) {
            for (PreReq p : s.requisitos.feiticos) {
                if (spell(p.id) == null) warnings.add("Feitico " + s.id + ": pre-requisito desconhecido '" + p.id + "'");
                if (levelIndex(p.dominio) < 1) warnings.add("Feitico " + s.id + ": dominio desconhecido '" + p.dominio + "'");
            }
        }
        for (LootDef l : loot) {
            if (l.feiticos == null) l.feiticos = new ArrayList<>();
            for (String id : l.feiticos) if (spell(id) == null) warnings.add("Loot " + l.tabela + ": feitico desconhecido '" + id + "'");
        }
        if (levelIndex(dominio.nivel_maximo_por_uso) < 1) warnings.add("dominio.nivel_maximo_por_uso invalido: " + dominio.nivel_maximo_por_uso);
        return changed;
    }

    private static void fix(Requisitos r) {
        if (r.feiticos == null) r.feiticos = new ArrayList<>();
        if (r.eventos == null) r.eventos = new ArrayList<>();
        for (PreReq p : r.feiticos) {
            if (p.id != null) p.id = p.id.toLowerCase(Locale.ROOT);
            if (p.dominio == null) p.dominio = "aprendido";
        }
    }

    public static String pretty(String id) {
        StringBuilder b = new StringBuilder();
        for (String part : id.split("_")) {
            if (part.isEmpty()) continue;
            if (b.length() > 0) b.append(' ');
            b.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return b.toString();
    }
}
