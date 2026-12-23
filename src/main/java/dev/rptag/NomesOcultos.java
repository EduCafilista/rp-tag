package dev.rptag;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.mojang.brigadier.arguments.StringArgumentType;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * (5.78.49) <b>HIDDENNAME</b> — o admin define o nome que aparece no lugar do nick do jogador.
 *
 * <p>Pedido do dono: <i>"um hiddenname no mod, para o adm setar o nome do player, e assim, caso
 * eu queira dar tell ou tp, colocar o nick do hiddenname e não o nick original"</i>.
 *
 * <ul>
 *   <li>{@code /hiddenname set <jogador> <nome>} · {@code /hiddenname limpar <jogador>} ·
 *       {@code /hiddenname lista} (permissão de admin);</li>
 *   <li>o nome aparece na cabeça, no TAB e no chat (ganha da /persona);</li>
 *   <li>nos comandos ({@code /tell}, {@code /tp}, {@code /msg}, {@code /give}... qualquer um que
 *       peça jogador) dá para usar o hiddenname: o Minecraft só aceita até 16 letras sem espaço,
 *       então vale o "apelido de comando" — o nome sem espaços, sem acentos e sem símbolos
 *       (ex.: "Lyra Vance" vira {@code LyraVance}). Isso é feito no
 *       {@code PlayerListNomeOcultoMixin}; o nick original continua funcionando também;</li>
 *   <li>o apelido aparece no TAB-complete dos comandos (lado do cliente).</li>
 * </ul>
 */
@EventBusSubscriber(modid = RPTagMod.MODID)
public final class NomesOcultos extends SavedData {

    public static final String DATA_NAME = "rptag_hiddennames";
    public static final int MAX = 32;

    /** cópia em memória para quem não tem o servidor à mão (pacote de persona, mixin). */
    private static volatile NomesOcultos atual;

    private final Map<UUID, String> nomes = new HashMap<>();

    public static NomesOcultos get(MinecraftServer server) {
        NomesOcultos d = server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(NomesOcultos::new, NomesOcultos::load, null), DATA_NAME);
        atual = d;
        return d;
    }

    private static NomesOcultos load(CompoundTag tag, HolderLookup.Provider p) {
        NomesOcultos d = new NomesOcultos();
        CompoundTag m = tag.getCompound("Nomes");
        for (String k : m.getAllKeys()) {
            try {
                String v = m.getString(k);
                if (!v.isBlank()) d.nomes.put(UUID.fromString(k), v);
            } catch (IllegalArgumentException ignorado) {
            }
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider p) {
        CompoundTag m = new CompoundTag();
        nomes.forEach((id, n) -> m.putString(id.toString(), n));
        tag.put("Nomes", m);
        return tag;
    }

    // ------------------------------------------------------------------ consulta

    /** o hiddenname do jogador, ou null. */
    public static String de(UUID id) {
        NomesOcultos d = atual;
        return d == null || id == null ? null : d.nomes.get(id);
    }

    /** a persona que os outros VEEM: se há hiddenname, ele entra no lugar do nome. */
    public static Persona visivel(UUID id, Persona persona) {
        String n = de(id);
        if (n == null) return persona;
        return persona == null ? new Persona(n, 0, "") : new Persona(n, persona.age(), persona.desc());
    }

    /** "Lyra Vance" -> "LyraVance" (sem acento/espaço/símbolo, até 16 letras: o que o Minecraft aceita). */
    public static String apelido(String nome) {
        if (nome == null) return "";
        String s = Normalizer.normalize(nome, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        s = s.replaceAll("[^A-Za-z0-9_]", "");
        return s.length() > 16 ? s.substring(0, 16) : s;
    }

    /** o jogador ONLINE cujo apelido de hiddenname é {@code digitado} (sem diferenciar maiúsculas). */
    public static ServerPlayer porApelido(MinecraftServer server, String digitado) {
        NomesOcultos d = atual;
        if (d == null || server == null || digitado == null || d.nomes.isEmpty()) return null;
        String alvo = apelido(digitado).toLowerCase(Locale.ROOT);
        if (alvo.isEmpty()) return null;
        for (Map.Entry<UUID, String> e : d.nomes.entrySet()) {
            if (apelido(e.getValue()).toLowerCase(Locale.ROOT).equals(alvo)) {
                return server.getPlayerList().getPlayer(e.getKey());
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ mudar

    private static String validar(MinecraftServer server, UUID dono, String nome) {
        if (nome.isBlank()) return "Escreva um nome.";
        if (nome.length() > MAX) return "O nome pode ter até " + MAX + " letras.";
        if (nome.codePoints().anyMatch(c -> c == '§' || Character.isISOControl(c))) return "O nome tem caracteres não permitidos.";
        String ap = apelido(nome);
        if (ap.length() < 3) return "O nome precisa de pelo menos 3 letras ou números (para dar para usar em comandos).";
        String apl = ap.toLowerCase(Locale.ROOT);
        NomesOcultos d = get(server);
        for (Map.Entry<UUID, String> e : d.nomes.entrySet()) {
            if (!e.getKey().equals(dono) && apelido(e.getValue()).toLowerCase(Locale.ROOT).equals(apl)) {
                return "Outro jogador já tem um hiddenname igual (" + e.getValue() + ").";
            }
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!p.getUUID().equals(dono) && p.getGameProfile().getName().equalsIgnoreCase(ap)) {
                return "Esse nome é o nick de outro jogador online (" + p.getGameProfile().getName() + ").";
            }
        }
        return "";
    }

    private static void aplicar(ServerPlayer alvo) {
        alvo.refreshDisplayName();
        alvo.refreshTabListName();
        RPWorldData data = RPWorldData.get(alvo.server);
        PacketDistributor.sendToAllPlayers(PersonaSyncPayload.of(alvo.getUUID(), data.getPersona(alvo.getUUID())));
        PacketDistributor.sendToAllPlayers(new HiddenNameSyncPayload(alvo.getUUID(), apelido(de(alvo.getUUID()))));
        alvo.server.getPlayerList().broadcastAll(new ClientboundPlayerInfoUpdatePacket(
                java.util.EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME), java.util.List.of(alvo)));
    }

    // ------------------------------------------------------------------ eventos

    @SubscribeEvent
    public static void iniciou(ServerStartedEvent e) {
        get(e.getServer());
    }

    @SubscribeEvent
    public static void parou(ServerStoppedEvent e) {
        atual = null;
    }

    /** quem entra recebe os apelidos de todo mundo online (para o TAB-complete) e avisa o dele. */
    @SubscribeEvent
    public static void entrou(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        get(p.server);
        for (ServerPlayer o : p.server.getPlayerList().getPlayers()) {
            String n = de(o.getUUID());
            if (n != null) PacketDistributor.sendToPlayer(p, new HiddenNameSyncPayload(o.getUUID(), apelido(n)));
        }
        String meu = de(p.getUUID());
        if (meu != null) PacketDistributor.sendToAllPlayers(new HiddenNameSyncPayload(p.getUUID(), apelido(meu)));
    }

    // ------------------------------------------------------------------ comandos

    @SubscribeEvent
    public static void comandos(RegisterCommandsEvent ev) {
        ev.getDispatcher().register(Commands.literal("hiddenname").requires(s -> s.hasPermission(2))
                .then(Commands.literal("set")
                        .then(Commands.argument("jogador", EntityArgument.player())
                                .then(Commands.argument("nome", StringArgumentType.greedyString())
                                        .executes(c -> {
                                            ServerPlayer alvo = EntityArgument.getPlayer(c, "jogador");
                                            String nome = StringArgumentType.getString(c, "nome").strip();
                                            String erro = validar(c.getSource().getServer(), alvo.getUUID(), nome);
                                            if (!erro.isEmpty()) {
                                                c.getSource().sendFailure(Component.literal(erro));
                                                return 0;
                                            }
                                            NomesOcultos d = get(c.getSource().getServer());
                                            d.nomes.put(alvo.getUUID(), nome);
                                            d.setDirty();
                                            aplicar(alvo);
                                            String real = alvo.getGameProfile().getName();
                                            c.getSource().sendSuccess(() -> Component.literal("✦ " + real + " agora aparece como ")
                                                    .withStyle(ChatFormatting.GRAY)
                                                    .append(Component.literal(nome).withStyle(ChatFormatting.GOLD))
                                                    .append(Component.literal(". Nos comandos use ").withStyle(ChatFormatting.GRAY))
                                                    .append(Component.literal(apelido(nome)).withStyle(ChatFormatting.AQUA))
                                                    .append(Component.literal(" (ex.: /tp " + apelido(nome) + ").").withStyle(ChatFormatting.GRAY)), true);
                                            return 1;
                                        }))))
                .then(Commands.literal("limpar")
                        .then(Commands.argument("jogador", EntityArgument.player()).executes(c -> {
                            ServerPlayer alvo = EntityArgument.getPlayer(c, "jogador");
                            NomesOcultos d = get(c.getSource().getServer());
                            String antes = d.nomes.remove(alvo.getUUID());
                            d.setDirty();
                            aplicar(alvo);
                            c.getSource().sendSuccess(() -> Component.literal(antes == null
                                    ? alvo.getGameProfile().getName() + " não tinha hiddenname."
                                    : "Hiddenname de " + alvo.getGameProfile().getName() + " removido (era " + antes + ")."), true);
                            return 1;
                        })))
                .then(Commands.literal("lista").executes(c -> {
                    MinecraftServer srv = c.getSource().getServer();
                    NomesOcultos d = get(srv);
                    if (d.nomes.isEmpty()) {
                        c.getSource().sendSuccess(() -> Component.literal("Ninguém tem hiddenname.").withStyle(ChatFormatting.GRAY), false);
                        return 1;
                    }
                    c.getSource().sendSuccess(() -> Component.literal("Hiddennames:").withStyle(ChatFormatting.GOLD), false);
                    d.nomes.forEach((id, n) -> {
                        ServerPlayer p = srv.getPlayerList().getPlayer(id);
                        String real = p != null ? p.getGameProfile().getName()
                                : srv.getProfileCache() == null ? id.toString()
                                : srv.getProfileCache().get(id).map(com.mojang.authlib.GameProfile::getName).orElse(id.toString());
                        c.getSource().sendSuccess(() -> Component.literal(" • " + n).withStyle(ChatFormatting.WHITE)
                                .append(Component.literal("  (" + real + ", comando: " + apelido(n) + ")")
                                        .withStyle(ChatFormatting.GRAY)), false);
                    });
                    return 1;
                })));
    }
}
