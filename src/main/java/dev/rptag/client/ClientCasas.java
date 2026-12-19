package dev.rptag.client;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import dev.rptag.Casas;
import net.minecraft.network.chat.Component;

/** (5.78.37) Casa de cada jogador no cliente (vinda do servidor), para o nametag e o TAB. */
public final class ClientCasas {
    private static final Map<UUID, String> CASAS = new ConcurrentHashMap<>();

    private ClientCasas() {
    }

    public static void set(UUID id, String casa) {
        if (casa == null || casa.isEmpty()) {
            CASAS.remove(id);
        } else {
            CASAS.put(id, casa);
        }
    }

    public static String get(UUID id) {
        return CASAS.get(id);
    }

    public static Component pintar(UUID id, Component nome) {
        String c = CASAS.get(id);
        return c == null ? nome : Casas.pintar(nome, c);
    }

    public static void limpar() {
        CASAS.clear();
    }
}
