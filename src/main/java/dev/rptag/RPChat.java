package dev.rptag;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Formatador do chat por canal: monta os componentes, colore a mensagem com a
 * cor pessoal do jogador e dispara os baloes de fala sobre a cabeca.
 */
public final class RPChat {

    private RPChat() {
    }

    /**
     * @return o nome "exibivel" do jogador no CHAT: título (etiqueta + título
     *         pessoal), o nome do personagem (se houver persona) ou o nick, e a
     *         tag (ʀᴘ)/(ᴏꜰꜰ ʀᴘ).
     *
     * <p>(5.11.2) O TÍTULO ENTRA NO CHAT. Antes ele só aparecia no TAB e em cima
     * da cabeça: o {@code PlayerEvent.NameFormat} montava o nome com o título,
     * mas o chat por proximidade (o padrão do servidor) é montado AQUI, na mão,
     * e usava só {@code persona + tag}. Resultado: o mesmo jogador aparecia com
     * {@code [Sagrado] Seraphiel [O Ferreiro]} no TAB e só {@code Seraphiel} no
     * chat. Agora os três lugares usam a MESMA montagem ({@link Titulos#aplicar}),
     * então nunca mais divergem.
     */
    public static MutableComponent displayName(ServerPlayer player) {
        RPWorldData data = RPWorldData.get(player.server);
        Persona persona = NomesOcultos.visivel(player.getUUID(), data.getPersona(player.getUUID()));   // (5.78.49)
        boolean inRp = data.isInRp(player.getUUID());

        if (persona.isEmpty()) {
            // (5.78.9) se o jogador teve o nome setado pelo Hidden Names (/hiddennames setName),
            // usa esse nome (com a cor dele!) e envolve com o nosso título + tag RP
            Component hn = HiddenNamesCompat.nomeCustomizado(
                    player.getUUID(), player.getName().getString());
            if (hn != null) {
                MutableComponent comTitulo = Titulos.aplicar(player.server, player.getUUID(), hn).copy();
                return comTitulo.append(RPTags.tag(inRp));
            }
        }
        String nomeBruto = persona.isEmpty() ? player.getName().getString() : persona.name();
        return montarNome(player.server, player.getUUID(), nomeBruto, inRp);
    }

    /**
     * (5.11.2) Monta a linha do nome como ela sai NO CHAT:
     * {@code [Etiqueta] Nome [Título pessoal] (ʀᴘ)}.
     *
     * <p>É a MESMA ordem do TAB e do nametag (os três passam por
     * {@link Titulos#aplicar}); separado do {@code ServerPlayer} pra poder ser
     * testado (e usado) sem um jogador online.
     */
    public static MutableComponent montarNome(MinecraftServer server, java.util.UUID id,
            String nomeBruto, boolean inRp) {
        MutableComponent base = Component.literal(nomeBruto);
        // título na frente do nome, e o título pessoal depois dele
        MutableComponent comTitulo = Titulos.aplicar(server, id, base).copy();
        return comTitulo.append(RPTags.tag(inRp));
    }

    /** @return o estilo da mensagem com a cor pessoal do jogador (se definida). */
    public static Style messageStyle(ServerPlayer player) {
        RPWorldData data = RPWorldData.get(player.server);
        if (data.hasCustomColor(player.getUUID())) {
            return Style.EMPTY.withColor(TextColor.fromRgb(data.getColor(player.getUUID())));
        }
        return Style.EMPTY;
    }

    /** (3.39.0) Anti-flood: ultimo balao de cada jogador (minimo 250ms entre eles). */
    private static final java.util.Map<java.util.UUID, Long> LAST_BUBBLE =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** Mostra o balao de fala sobre a cabeca (tom normal). */
    public static void spawnBubble(ServerPlayer from, String rawText, boolean italic) {
        spawnBubble(from, rawText, italic, 0);
    }

    /**
     * Mostra o balao de fala sobre a cabeca (se o recurso estiver ligado).
     *
     * @param tone  (3.57.0) 0 = fala normal, 1 = pensamento/sussurro (italico),
     *              2 = grito (negrito) — os tons foram inspirados nos baloes de
     *              roleplay classicos (fala/pensamento/enfase)
     */
    public static void spawnBubble(ServerPlayer from, String rawText, boolean italic, int tone) {
        RPWorldData data = RPWorldData.get(from.server);
        if (!data.isBubblesOn() || data.isBubbleOptOut(from.getUUID())
                || !data.isBubbleAllowed(from.getUUID()) || !data.isBubbleMode(from.getUUID())) {
            return; // global off, opt-out, sem liberacao do admin OU modo balao off
        }
        // (3.39.0) FLOOD-GATE: baloes sao pacotes pra TODO mundo perto; um
        // jogador nao pode despejar dezenas por segundo. 4/s e mais que
        // suficiente pra conversa RP (silencioso, sem mensagem de erro).
        long nowMs = System.currentTimeMillis();
        Long last = LAST_BUBBLE.get(from.getUUID());
        if (last != null && nowMs - last < 250) {
            return;
        }
        LAST_BUBBLE.put(from.getUUID(), nowMs);
        if (LAST_BUBBLE.size() > 256) {
            LAST_BUBBLE.values().removeIf(t -> nowMs - t > 10000);
        }
        String text = rawText.length() > 96 ? rawText.substring(0, 93) + "..." : rawText;
        BubbleStyle style = data.getStyle(from.getUUID());
        // (3.1.0) os slots Antes/Meio/Depois viraram o adesivo LIVRE unico;
        // o texto do balao e a fala pura, e o adesivo fica onde o jogador colou.
        ChatBubblePayload payload = new ChatBubblePayload(from.getUUID(), text, style.colorRGB(),
                style.borderRGB(), style.borderStyle(), style.textColorRGB(), italic, style.corner(),
                style.extras(), style.stickerX(), style.stickerY(), 0, style.durationSec() * 1000,
                tone);
        for (ServerPlayer p : from.server.getPlayerList().getPlayers()) {
            if (p.level() == from.level()
                    && p.position().distanceToSqr(from.position()) <= 64.0 * 64.0) {
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, payload);
            }
        }
    }

    /** Chat comum (canal local): <Nome (ʀᴘ)> mensagem + balao */
    public static void broadcastLocalChat(ServerPlayer from, String message, int range, boolean shout) {
        MutableComponent msg = Component.empty()
                .append(Component.literal("<"))
                .append(displayName(from))
                .append(Component.literal("> "))
                .append(Component.literal(shout ? message.toUpperCase() : message)
                        .withStyle(messageStyle(from))
                        .withStyle(shout ? ChatFormatting.BOLD : ChatFormatting.WHITE));
        sendLocal(from, range, msg);
        spawnBubble(from, message, false);
    }

    /**
     * (3.34.0) CANAL DE AÇAO RP (/me, /do): vai SO no chat — NUNCA vira
     * balao — e so para jogadores EM RP dentro do alcance local (a regiao
     * RP). Quem esta OFF RP nao ve as acoes de RP (diferenca clara entre
     * balao = fala, chat RP = acoes, chat normal = OFF RP).
     */
    public static void sendRpAction(ServerPlayer from, Component message) {
        RPWorldData data = RPWorldData.get(from.server);
        double r2 = (double) RPWorldData.LOCAL_RANGE * RPWorldData.LOCAL_RANGE;
        boolean echoedToSender = false;
        for (ServerPlayer p : from.server.getPlayerList().getPlayers()) {
            if (p.level() != from.level()) {
                continue;
            }
            if (p.position().distanceToSqr(from.position()) > r2) {
                continue;
            }
            if (!data.isInRp(p.getUUID())) {
                continue; // OFF RP nao ve acao de RP
            }
            p.sendSystemMessage(message);
            if (p.getUUID().equals(from.getUUID())) {
                echoedToSender = true;
            }
        }
        // (correcao) quem manda a acao (ex.: admin no /do) precisa ver que o
        // comando funcionou mesmo se estiver OFF RP — sem isso o comando
        // parecia nao fazer nada pra quem digitou.
        if (!echoedToSender) {
            from.sendSystemMessage(message);
        }
    }

    /** Envia a mensagem a todos os jogadores dentro do raio (mesmo mundo). */
    public static void sendLocal(ServerPlayer from, double range, Component message) {
        for (ServerPlayer p : from.server.getPlayerList().getPlayers()) {
            if (p.level() != from.level()) {
                continue;
            }
            if (p.position().distanceToSqr(from.position()) <= range * range) {
                p.sendSystemMessage(message);
            }
        }
    }

    /** Envia a mensagem a TODOS os jogadores do servidor. */
    public static void sendGlobal(MinecraftServer server, Component message) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.sendSystemMessage(message);
        }
    }
}
