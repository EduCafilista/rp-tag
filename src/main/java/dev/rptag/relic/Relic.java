package dev.rptag.relic;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

/**
 * (5.78.19) As Sete Runas do Sol — relíquias integradas ao RP Tag.
 *
 * <ul>
 *   <li>Com <b>Curios</b> instalado: funcionam nos slots {@code rune} (7 vagas) ou {@code charm}.</li>
 *   <li>Sem <b>Curios</b> (para testar direto em qualquer mapa!): funcionam com clique direito na
 *       runa (equipa/desequipa no porta-runas interno salvo no jogador, 7 vagas, ou abre a
 *       constelação se ainda não pesquisada).</li>
 *   <li>Tecla <b>N</b> (ou Shift+Clique Direito com a runa na mão): abre a constelação para pesquisar.</li>
 *   <li>Tecla <b>H</b> (ou {@code /runa roda}): abre a roda das 7 runas.</li>
 * </ul>
 */
public final class Relic {
    public static final String MODID = "rptag";
    private static final ResourceKey<CreativeModeTab> TAB_TOOLS =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, ResourceLocation.withDefaultNamespace("tools_and_utilities"));
    private static final ResourceKey<CreativeModeTab> TAB_COMBAT =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, ResourceLocation.withDefaultNamespace("combat"));

    public static ResourceLocation rl(String p) { return ResourceLocation.fromNamespaceAndPath(MODID, p); }

    public static void init(IEventBus modBus) {
        RelicItems.ITEMS.register(modBus);
        RelicAttachments.TYPES.register(modBus);
        modBus.addListener(Relic::tabs);
    }

    private static void tabs(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey().equals(TAB_TOOLS) || e.getTabKey().equals(TAB_COMBAT)) {
            for (Rune r : Rune.ALL) e.accept(r.item());
            e.accept(RelicItems.SEAL.get());
        }
    }

    private Relic() {}
}
