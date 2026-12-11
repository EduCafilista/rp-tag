package dev.wwprogressao.core;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

/** Atalhos para montar mensagens de chat (com botoes clicaveis). */
public final class Msg {
    private Msg() {}

    public static MutableComponent prefix() {
        return Component.literal("✦ ").withStyle(ChatFormatting.LIGHT_PURPLE);
    }

    public static MutableComponent text(String s, ChatFormatting... f) {
        return Component.literal(s).withStyle(f);
    }

    public static MutableComponent ok(String s) {
        return prefix().append(text(s, ChatFormatting.GREEN));
    }

    public static MutableComponent info(String s) {
        return prefix().append(text(s, ChatFormatting.GRAY));
    }

    public static MutableComponent warn(String s) {
        return prefix().append(text(s, ChatFormatting.GOLD));
    }

    public static MutableComponent err(String s) {
        return prefix().append(text(s, ChatFormatting.RED));
    }

    public static MutableComponent title(String s) {
        return Component.literal("━━ " + s + " ━━").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD);
    }

    public static ChatFormatting color(String name, ChatFormatting fallback) {
        if (name == null) return fallback;
        ChatFormatting f = ChatFormatting.getByName(name);
        return f == null || !f.isColor() ? fallback : f;
    }

    /** Botao [texto] que executa o comando ao clicar. */
    public static MutableComponent button(String label, String command, String hover, ChatFormatting color) {
        return Component.literal("[" + label + "]").withStyle(s -> s
                .withColor(color)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(hover))));
    }

    /** Botao que so preenche o comando no chat (para o professor completar). */
    public static MutableComponent suggest(String label, String command, String hover, ChatFormatting color) {
        return Component.literal("[" + label + "]").withStyle(s -> s
                .withColor(color)
                .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(hover))));
    }
}
