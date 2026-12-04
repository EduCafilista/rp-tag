package dev.rptag.escudo;

import dev.rptag.RPTagMod;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * (5.78.25) ESCUDO CARMESIM — escudo de lore.
 * <ul>
 *   <li>Botão direito (segurar): defende como escudo normal E protege os jogadores numa área 5x5 em volta.
 *       Aguenta {@link EscudoLogic#GOLPES_MAX} golpes; no último "quebra" (abaixa) e fica 35 s em recarga.</li>
 *   <li>Agachar + botão direito: Cúpula vermelha 7x7 — quem estava dentro fica protegido e ninguém mais entra.
 *       Aguenta 200 de dano; depois de quebrada, 3 min de recarga. Quem tem o escudo vê a vida dela na tela.</li>
 * </ul>
 * Visual do item: o modelo de escudo vanilla com textura própria ({@code textures/entity/escudo_carmesim.png}),
 * fácil de trocar por CEM/resource pack.
 */
public final class Escudo {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(RPTagMod.MODID);
    public static final DeferredItem<EscudoItem> ITEM = ITEMS.register("escudo_carmesim",
            () -> new EscudoItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()
                    .component(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY)));

    public static void init(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener(Escudo::tabs);
    }

    private static void tabs(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == CreativeModeTabs.COMBAT) e.accept(ITEM.get());
    }

    public static ResourceLocation rl(String p) { return ResourceLocation.fromNamespaceAndPath(RPTagMod.MODID, p); }

    private Escudo() {}
}
