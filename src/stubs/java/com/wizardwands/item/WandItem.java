package com.wizardwands.item;
import com.wizardwands.spell.Spell;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
/** STUB so para compilar. */
public class WandItem extends Item {
    public WandItem(Item.Properties p) { super(p); }
    public static boolean canCast(Player p, Spell s) { throw new AssertionError(); }
}
