package dev.rptag.relic;

import net.minecraft.world.item.Item;

import java.util.List;

/** As sete Runas do Sol. A ordem é a numeração romana (I..VII) e também o índice nas listas/bits. */
public enum Rune {
    ORIGEM("origin", "I", true, 90, 1.00f, 0.78f, 0.25f),
    SANGUE("blood", "II", false, 0, 0.92f, 0.10f, 0.15f),
    ORGULHO("pride", "III", true, 60, 0.95f, 0.68f, 0.15f),
    MEMORIA("memory", "IV", true, 45, 0.40f, 0.72f, 1.00f),
    CONFLITO("conflict", "V", true, 30, 1.00f, 0.45f, 0.10f),
    SACRIFICIO("sacrifice", "VI", true, 75, 1.00f, 0.94f, 0.78f),
    ETERNIDADE("eternity", "VII", true, 180, 1.00f, 0.60f, 0.10f);

    public static final Rune[] ALL = values();

    public final String slug, roman;
    public final boolean active;
    public final int cooldownTicks;
    public final float[] col;

    Rune(String slug, String roman, boolean active, int cooldownSeconds, float r, float g, float b) {
        this.slug = slug; this.roman = roman; this.active = active;
        this.cooldownTicks = cooldownSeconds * 20;
        this.col = new float[]{r, g, b, 1f};
    }

    public int bit() { return 1 << ordinal(); }
    public Item item() { return RelicItems.RUNES.get(ordinal()).get(); }
    public String key() { return "rune." + slug; }

    public static Rune of(int i) { return i >= 0 && i < ALL.length ? ALL[i] : null; }
    public static Rune of(net.minecraft.world.item.ItemStack s) {
        return s.getItem() instanceof RuneItem ri ? ri.rune : null;
    }

    /** Sequência de cliques que resolve a constelação (fechadas terminam voltando à primeira estrela). */
    public List<Integer> expectedSequence() {
        int n = Constellations.POINTS[ordinal()].length;
        java.util.ArrayList<Integer> l = new java.util.ArrayList<>();
        for (int i = 0; i < n; i++) l.add(i);
        if (Constellations.CLOSED[ordinal()]) l.add(0);
        return l;
    }
}
