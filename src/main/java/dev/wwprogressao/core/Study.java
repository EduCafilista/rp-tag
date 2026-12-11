package dev.wwprogressao.core;

import dev.wwprogressao.config.ProgConfig;
import dev.wwprogressao.config.ProgConfig.CategoryDef;
import dev.wwprogressao.config.ProgConfig.SpellDef;
import dev.wwprogressao.core.Progression.Actor;
import dev.wwprogressao.core.Progression.TeachResult;
import dev.wwprogressao.data.MagicData.Zone;
import dev.wwprogressao.data.PlayerMagic;
import dev.wwprogressao.data.PlayerMagic.SpellEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.util.*;
import java.util.function.Consumer;

/** Estudo independente: livros, pergaminhos, manuscritos, grimorio e pesquisa em biblioteca. */
public final class Study {
    private Study() {}

    public static final String TAG = "wwprogressao";
    public static final List<String> ITEM_TYPES = List.of("livro", "pergaminho", "manuscrito", "grimorio");

    // ================================================================== itens

    public static ItemStack create(String tipo, SpellDef def) {
        ProgConfig c = Progression.cfg();
        String itemId = switch (tipo) {
            case "livro" -> c.estudo.item_livro;
            case "manuscrito" -> c.estudo.item_manuscrito;
            case "grimorio" -> c.estudo.item_grimorio;
            default -> c.estudo.item_pergaminho;
        };
        Item item = Items.PAPER;
        try {
            Item found = BuiltInRegistries.ITEM.get(ResourceLocation.parse(itemId));
            if (found != Items.AIR) item = found;
        } catch (Exception ignored) {
        }
        ItemStack st = new ItemStack(item);

        CompoundTag inner = new CompoundTag();
        inner.putString("tipo", tipo);
        if (def != null) inner.putString("feitico", def.id);
        CompoundTag root = new CompoundTag();
        root.put(TAG, inner);
        st.set(DataComponents.CUSTOM_DATA, CustomData.of(root));

        String title;
        ChatFormatting color;
        List<Component> lore = new ArrayList<>();
        switch (tipo) {
            case "livro" -> {
                title = "Livro de " + def.nome;
                color = ChatFormatting.AQUA;
                lore.add(line("Um tratado completo sobre o feitiço.", ChatFormatting.GRAY));
            }
            case "manuscrito" -> {
                title = "Manuscrito antigo: " + def.nome;
                color = ChatFormatting.GOLD;
                lore.add(line("Escrita apagada e cifrada. Precisa ser", ChatFormatting.GRAY));
                lore.add(line("decifrado em " + c.manuscriptStudies(def) + " sessões de estudo.", ChatFormatting.GRAY));
            }
            case "grimorio" -> {
                title = "Grimório Pessoal";
                color = ChatFormatting.LIGHT_PURPLE;
                lore.add(line("Registra tudo o que você já aprendeu.", ChatFormatting.GRAY));
            }
            default -> {
                title = "Pergaminho de " + def.nome;
                color = ChatFormatting.YELLOW;
                lore.add(line("Desfaz-se em pó depois de lido.", ChatFormatting.GRAY));
            }
        }
        if (def != null) {
            StringBuilder cats = new StringBuilder();
            for (String cat : def.categorias) {
                CategoryDef cd = c.category(cat);
                if (cats.length() > 0) cats.append(", ");
                cats.append(cd != null ? cd.nome : cat);
            }
            if (cats.length() > 0) lore.add(line(cats.toString(), ChatFormatting.DARK_PURPLE));
            if (def.ano_minimo > 0) lore.add(line("Nível escolar: " + def.ano_minimo + "º ano", ChatFormatting.DARK_GRAY));
        }
        lore.add(line("Clique com o botão direito para estudar.", ChatFormatting.DARK_GRAY));

        final ChatFormatting fc = color;
        st.set(DataComponents.CUSTOM_NAME, Component.literal(title).withStyle(s -> s.withItalic(false).withColor(fc)));
        st.set(DataComponents.LORE, new ItemLore(lore));
        st.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return st;
    }

    private static Component line(String s, ChatFormatting f) {
        return Component.literal(s).withStyle(st -> st.withItalic(false).withColor(f));
    }

    /** Retorna true se o item era nosso (e o clique foi tratado). */
    public static boolean use(ServerPlayer sp, ItemStack stack) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd == null) return false;
        CompoundTag root = cd.copyTag();
        if (!root.contains(TAG)) return false;
        CompoundTag t = root.getCompound(TAG);
        String tipo = t.getString("tipo");
        ProgConfig c = Progression.cfg();
        PlayerMagic pm = Progression.of(sp);
        sp.getCooldowns().addCooldown(stack.getItem(), 20);

        if (tipo.equals("grimorio")) {
            knowledge(pm, false, sp::sendSystemMessage);
            sp.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 1f);
            return true;
        }

        SpellDef def = c.spell(t.getString("feitico"));
        if (def == null) {
            sp.sendSystemMessage(Msg.err("As palavras deste texto não fazem sentido algum. (feitiço desconhecido)"));
            return true;
        }
        if (pm.knows(def.id)) {
            sp.sendSystemMessage(Msg.info("Você já conhece " + def.nome + "."));
            return true;
        }
        Actor self = new Actor(methodLabel(tipo), null, false, false);
        List<Component> miss = Progression.missing(pm, def, tipo, self);
        if (!miss.isEmpty()) {
            sp.sendSystemMessage(Msg.err("Você ainda não consegue compreender " + def.nome + ":").append(Progression.missingText(miss)));
            return true;
        }

        if (tipo.equals("manuscrito")) {
            long now = System.currentTimeMillis();
            long wait = c.estudo.minutos_entre_estudos_manuscrito * 60_000L;
            long left = pm.ultimoManuscrito + wait - now;
            if (left > 0) {
                sp.sendSystemMessage(Msg.warn("Sua mente precisa descansar antes de continuar. Volte em " + minutes(left) + "."));
                return true;
            }
            SpellEntry e = pm.entryOrCreate(def.id);
            if (!"manuscrito".equals(e.metodoProgresso)) {
                e.metodoProgresso = "manuscrito";
                e.progresso = 0;
            }
            e.progresso++;
            pm.ultimoManuscrito = now;
            Progression.dirty();
            int need = c.manuscriptStudies(def);
            if (e.progresso < need) {
                sp.sendSystemMessage(Msg.info("Você decifrou mais uma parte do manuscrito de " + def.nome + " (" + e.progresso + "/" + need + ")."));
                sp.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 0.8f);
                return true;
            }
        }

        TeachResult r = Progression.teach(pm, def, tipo, self, true, false);
        if (r.outcome() == Progression.Outcome.OK) {
            boolean consume = switch (tipo) {
                case "livro" -> c.estudo.consumir_livro;
                case "manuscrito" -> c.estudo.consumir_manuscrito;
                default -> c.estudo.consumir_pergaminho;
            };
            if (consume && !sp.isCreative()) stack.shrink(1);
        }
        return true;
    }

    private static String methodLabel(String tipo) {
        return switch (tipo) {
            case "livro" -> "Livro mágico";
            case "manuscrito" -> "Manuscrito antigo";
            default -> "Pergaminho";
        };
    }

    public static String minutes(long ms) {
        long m = (ms + 59_999) / 60_000;
        return m <= 1 ? "1 minuto" : m + " minutos";
    }

    // ================================================================== biblioteca

    public static void research(ServerPlayer sp, String wanted) {
        ProgConfig c = Progression.cfg();
        Zone z = Progression.zoneAt(sp, "biblioteca");
        if (z == null) {
            sp.sendSystemMessage(Msg.err("Você precisa estar em uma biblioteca para pesquisar."));
            return;
        }
        PlayerMagic pm = Progression.of(sp);
        long now = System.currentTimeMillis();
        long left = pm.ultimaPesquisa + c.estudo.minutos_entre_pesquisas * 60_000L - now;
        if (left > 0) {
            sp.sendSystemMessage(Msg.warn("Você já pesquisou há pouco. Volte às estantes em " + minutes(left) + "."));
            return;
        }
        Actor self = new Actor("Biblioteca: " + z.nome, null, false, false);
        SpellDef target = null;
        if (wanted != null) {
            target = c.spell(wanted);
            if (target == null) {
                sp.sendSystemMessage(Msg.err("Nenhum registro sobre '" + wanted + "' nesta biblioteca."));
                return;
            }
            if (pm.knows(target.id)) {
                sp.sendSystemMessage(Msg.info("Você já conhece " + target.nome + "."));
                return;
            }
            List<Component> miss = Progression.missing(pm, target, "biblioteca", self);
            if (!miss.isEmpty()) {
                sp.sendSystemMessage(Msg.err("Os livros sobre " + target.nome + " estão além do seu alcance:").append(Progression.missingText(miss)));
                return;
            }
        } else {
            for (SpellEntry e : pm.spells.values()) {
                SpellDef d = c.spell(e.id);
                if (!e.learned() && "biblioteca".equals(e.metodoProgresso) && d != null
                        && Progression.missing(pm, d, "biblioteca", self).isEmpty()) {
                    target = d;
                    break;
                }
            }
            if (target == null) {
                List<SpellDef> pool = new ArrayList<>();
                for (SpellDef d : c.spells()) {
                    if (!pm.knows(d.id) && Progression.missing(pm, d, "biblioteca", self).isEmpty()) pool.add(d);
                }
                if (!pool.isEmpty()) target = pool.get(sp.getRandom().nextInt(pool.size()));
            }
        }
        pm.ultimaPesquisa = now;
        Progression.dirty();
        if (target == null) {
            sp.sendSystemMessage(Msg.info("Você passou horas entre as estantes, mas nada do que encontrou está ao seu alcance ainda."));
            return;
        }
        SpellEntry e = pm.entryOrCreate(target.id);
        if (!"biblioteca".equals(e.metodoProgresso)) {
            e.metodoProgresso = "biblioteca";
            e.progresso = 0;
        }
        e.progresso++;
        int need = c.libraryResearches(target);
        sp.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 1f);
        if (e.progresso >= need) {
            Progression.teach(pm, target, "biblioteca", self, true, false);
        } else {
            sp.sendSystemMessage(Msg.info("Você encontrou anotações sobre " + target.nome + " (" + e.progresso + "/" + need + " pesquisas)."));
        }
    }

    // ================================================================== listagem de conhecimento

    /** Monta a ficha de conhecimentos do jogador. staffView mostra botoes de professor. */
    public static void knowledge(PlayerMagic pm, boolean staffView, Consumer<Component> out) {
        ProgConfig c = Progression.cfg();
        out.accept(Msg.title("Conhecimentos de " + pm.name + " · " + pm.ano + "º ano"));
        int learned = 0;
        for (SpellDef def : c.spells()) {
            SpellEntry e = pm.entry(def.id);
            if (e == null) continue;
            MutableComponent line = Component.literal(e.learned() ? " ● " : " ◌ ").withStyle(e.learned() ? ChatFormatting.GREEN : ChatFormatting.YELLOW);
            line.append(Component.literal(def.nome).withStyle(def.desativado ? ChatFormatting.DARK_GRAY : ChatFormatting.WHITE));
            if (e.learned()) {
                learned++;
                line.append(Msg.text(" — ", ChatFormatting.DARK_GRAY)).append(Progression.levelText(e.nivel));
                line.append(Msg.text(" (" + Progression.pointsText(e) + ")", ChatFormatting.DARK_GRAY));
                String who = e.professor.isEmpty() ? "" : " · " + e.professor;
                line.append(Msg.text("  " + Progression.date(e.aprendidoEm) + " · " + Progression.methodName(e.metodo) + who, ChatFormatting.DARK_GRAY));
                if (def.desativado) line.append(Msg.text(" [desativado]", ChatFormatting.RED));
            } else {
                String prog = e.metodoProgresso.isEmpty() ? "" : " (" + Progression.methodName(e.metodoProgresso)
                        + (e.progresso > 0 ? " " + e.progresso + "/" + needFor(def, e.metodoProgresso) : "") + ")";
                line.append(Msg.text(" — em aprendizado" + prog, ChatFormatting.YELLOW));
            }
            if (staffView) {
                line.append(" ");
                if (e.learned()) {
                    line.append(Msg.button("+", "/magia dominio " + pm.name + " " + def.id + " " + Math.min(c.levelCount(), e.nivel + 1), "Subir o domínio", ChatFormatting.AQUA));
                    line.append(Msg.button("-", "/magia dominio " + pm.name + " " + def.id + " " + Math.max(1, e.nivel - 1), "Baixar o domínio", ChatFormatting.GOLD));
                    line.append(Msg.suggest("x", "/magia esquecer " + pm.name + " " + def.id, "Remover este conhecimento", ChatFormatting.RED));
                } else {
                    line.append(Msg.button("Ensinar", "/magia ensinar " + pm.name + " " + def.id, "Ensinar agora", ChatFormatting.GREEN));
                }
            }
            out.accept(line);
        }
        out.accept(Msg.text(" " + learned + " de " + c.spells().size() + " feitiços conhecidos.", ChatFormatting.GRAY));
        if (!pm.aprovacoes.isEmpty()) out.accept(Msg.text(" Aprovações: " + names(pm.aprovacoes), ChatFormatting.DARK_AQUA));
        if (!pm.autorizacoes.isEmpty()) out.accept(Msg.text(" Autorizações: " + names(pm.autorizacoes), ChatFormatting.DARK_RED));
        if (!pm.aulas.isEmpty()) out.accept(Msg.text(" Aulas assistidas: " + names(pm.aulas), ChatFormatting.DARK_GREEN));
        if (!pm.eventos.isEmpty()) out.accept(Msg.text(" Eventos: " + String.join(", ", pm.eventos), ChatFormatting.DARK_PURPLE));
        if (pm.tutorAutorizado) out.accept(Msg.text(" Autorizado como tutor.", ChatFormatting.AQUA));
        if (staffView) {
            out.accept(Component.literal(" ")
                    .append(Msg.suggest("Ensinar outro", "/magia ensinar " + pm.name + " ", "Escolha o feitiço", ChatFormatting.GREEN))
                    .append(" ")
                    .append(Msg.suggest("Ano", "/magia ano " + pm.name + " ", "Definir o ano escolar", ChatFormatting.YELLOW))
                    .append(" ")
                    .append(Msg.suggest("Aprovar", "/magia aprovar " + pm.name + " ", "Aprovar um feitiço (requisito)", ChatFormatting.AQUA)));
        }
    }

    private static int needFor(SpellDef def, String metodo) {
        ProgConfig c = Progression.cfg();
        return switch (metodo) {
            case "manuscrito" -> c.manuscriptStudies(def);
            case "biblioteca" -> c.libraryResearches(def);
            default -> 1;
        };
    }

    private static String names(Collection<String> ids) {
        List<String> n = new ArrayList<>();
        for (String id : ids) n.add(Progression.spellName(id));
        return String.join(", ", n);
    }
}
