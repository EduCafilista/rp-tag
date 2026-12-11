package com.wizardwands.spell;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
/** STUB so para compilar. */
public final class SpellProgress {
    public enum Result { OK, ALREADY, LOCKED, TOO_POOR }
    public static int learned(Player p) { throw new AssertionError(); }
    public static boolean knows(Player p, Spell s) { throw new AssertionError(); }
    public static boolean canCast(Player p, Spell s) { throw new AssertionError(); }
    public static void setLearned(ServerPlayer p, int m) { throw new AssertionError(); }
    public static Result learn(ServerPlayer p, Spell s) { throw new AssertionError(); }
    public static void sync(ServerPlayer p) { throw new AssertionError(); }
}
