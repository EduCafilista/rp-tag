package com.wizardwands.spell;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
/** STUB so para compilar. */
public final class SpellCasting {
    public static void cast(ServerPlayer p, ItemStack s, InteractionHand h, Spell spell) { throw new AssertionError(); }
    public static void startChannel(ServerPlayer p, ItemStack s, Spell spell) { throw new AssertionError(); }
    public static void stopChannel(ServerPlayer p) { throw new AssertionError(); }
    public static void tickChannel(ServerPlayer p, ItemStack s, Spell spell, int t) { throw new AssertionError(); }
}
