package dev.rptag;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * (5.78.37) CASAS DA ESCOLA: o nome do jogador sai com o degradê da casa dele no TAB, no chat
 * e no nametag.
 *
 * <p>Quem decide a casa é o NepMagic (Chapéu Seletor / {@code /casa}). O combinado entre os dois
 * mods é só uma tag de entidade: {@code casa_velmore}, {@code casa_phoenix}, {@code casa_drakoria}
 * ou {@code casa_draven}. Sem o NepMagic, dá para testar com {@code /tag <jogador> add casa_draven}.
 */
public final class Casas {
    public record Casa(String id, String nome, int[] cores) {
    }

    public static final String PREFIXO = "casa_";
    public static final Map<String, Casa> CASAS = new LinkedHashMap<>();

    static {
        add(new Casa("velmore", "Velmore", new int[]{0x8E44D6, 0xC9A2F2}));            // roxo
        add(new Casa("phoenix", "Auverion", new int[]{0xF0631C, 0xF6C744}));            // laranja e dourado
        add(new Casa("drakoria", "Drakoria", new int[]{0x3DBE5C, 0x3F86E0}));          // verde e azul
        add(new Casa("draven", "Draven", new int[]{0xF1E9D8, 0xE0393B, 0x9C1F22}));    // off-white, vermelho e escuro
    }

    private static void add(Casa c) {
        CASAS.put(c.id(), c);
    }

    private Casas() {
    }

    /** Casa da entidade (pela tag), ou null. */
    public static String casaDe(Entity e) {
        for (String t : e.getTags()) {
            if (t.startsWith(PREFIXO)) {
                String id = t.substring(PREFIXO.length());
                if (CASAS.containsKey(id)) {
                    return id;
                }
            }
        }
        return null;
    }

    /** Pinta o nome com o degradê da casa, mantendo o hover (persona) e o resto do estilo. */
    public static MutableComponent pintar(Component nome, String casaId) {
        Casa c = casaId == null ? null : CASAS.get(casaId);
        if (c == null) {
            return nome.copy();
        }
        String texto = nome.getString();
        MutableComponent out = Component.empty().withStyle(nome.getStyle().withColor((TextColor) null));
        int[] cps = texto.codePoints().toArray();
        for (int i = 0; i < cps.length; i++) {
            float t = cps.length <= 1 ? 0.0F : (float) i / (cps.length - 1);
            out.append(Component.literal(new String(Character.toChars(cps[i])))
                    .withStyle(Style.EMPTY.withColor(cor(c.cores(), t))));
        }
        return out;
    }

    static int cor(int[] stops, float t) {
        if (stops.length == 1) {
            return stops[0];
        }
        float f = t * (stops.length - 1);
        int i = Math.min(stops.length - 2, (int) f);
        float k = f - i;
        int a = stops[i];
        int b = stops[i + 1];
        int r = Math.round(((a >> 16) & 255) * (1 - k) + ((b >> 16) & 255) * k);
        int g = Math.round(((a >> 8) & 255) * (1 - k) + ((b >> 8) & 255) * k);
        int bl = Math.round((a & 255) * (1 - k) + (b & 255) * k);
        return (r << 16) | (g << 8) | bl;
    }

    // ---------------------------------------------------------------- servidor

    private static final Map<UUID, String> ULTIMA = new HashMap<>();

    /** 1x por segundo: se a casa de alguém mudou, redesenha o nome e avisa os clientes. */
    public static void tick(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            String casa = casaDe(p);
            UUID id = p.getUUID();
            StringBuilder extra = new StringBuilder();
            for (String t : p.getTags()) if (t.startsWith("nepmagic_")) extra.append(t).append(';');
            String ex = extra.toString();
            if (!Objects.equals(EXTRA.get(id), ex)) {
                EXTRA.put(id, ex);
                p.refreshDisplayName();
                p.refreshTabListName();
            }
            if (!ULTIMA.containsKey(id) || !Objects.equals(ULTIMA.get(id), casa)) {
                String antes = ULTIMA.get(id);
                boolean primeiraVez = !ULTIMA.containsKey(id);
                ULTIMA.put(id, casa);
                PergaminhoService.lembrarCasa(p);
                // (5.78.47) reserva: a casa mudou (de nenhuma ou de outra). O caminho principal é o
                // NepMagicChapeuMixin (na hora que o Chapéu grita); o CeuServer ignora repetição.
                if (!primeiraVez && casa != null) {
                    aoSerEscolhido(p, casa);
                }
                p.refreshDisplayName();
                p.refreshTabListName();
                PacketDistributor.sendToAllPlayers(new CasaSyncPayload(id, casa == null ? "" : casa));
            }
        }
    }

    /** gancho para o evento do céu quando alguém é escolhido (ver ceu.CeuServer). */
    static void aoSerEscolhido(ServerPlayer p, String casa) {
        try {
            dev.rptag.ceu.CeuServer.escolhido(p, casa);
        } catch (Throwable t) {
            dev.rptag.RPTagMod.LOGGER.warn("RP Tag: evento da casa falhou", t);
        }
    }

    /** Quem acabou de entrar recebe a casa de todo mundo que está online. */
    public static void aoEntrar(ServerPlayer joined) {
        for (ServerPlayer p : joined.server.getPlayerList().getPlayers()) {
            String casa = casaDe(p);
            if (casa != null) {
                PacketDistributor.sendToPlayer(joined, new CasaSyncPayload(p.getUUID(), casa));
            }
        }
        ULTIMA.remove(joined.getUUID()); // o próximo tick manda a casa dele para todos
    }

    /** (5.78.38) tags do NepMagic (disfarce da Polissuco, pet ativo). */
    private static final Map<UUID, String> EXTRA = new java.util.HashMap<>();

    public static void aoSair(ServerPlayer p) {
        ULTIMA.remove(p.getUUID());
        EXTRA.remove(p.getUUID());
    }
}
