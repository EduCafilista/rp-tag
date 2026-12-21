package dev.rptag;

import net.minecraft.server.level.ServerPlayer;

/** (5.78.41) o céu quando alguém é escolhido pelo Chapéu Seletor (o evento entra na 5.78.42). */
public final class CeuDasCasas {
    private CeuDasCasas() {}

    public static void escolhido(ServerPlayer p, String casa) {
        RPTagMod.LOGGER.info("RP Tag: {} foi escolhido para {}", p.getGameProfile().getName(), casa);
    }
}
