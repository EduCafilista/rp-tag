package dev.rptag.relic;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;

public final class RelicItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Relic.MODID);
    /** Índice = Rune.ordinal(). */
    public static final List<DeferredItem<RuneItem>> RUNES = new ArrayList<>();

    static {
        for (Rune r : Rune.ALL)
            RUNES.add(ITEMS.register("rune_" + r.slug,
                    () -> new RuneItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant(), r)));
    }

    /** (5.78.21) Oitavo Selo: Plenitude Solar + Libertação Completa (evento). */
    public static final DeferredItem<SolarSealItem> SEAL = ITEMS.register("seal_eighth",
            () -> new SolarSealItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));

    private RelicItems() {}
}
