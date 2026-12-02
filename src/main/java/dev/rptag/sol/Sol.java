package dev.rptag.sol;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;

/**
 * Modos e habilidades do Sol / Sculk / Macaco:
 * Chama Celestial (efeito), Destruição Celeste e Grito do Warden (tecla Z), Raio Solar do Macaco (tecla Z),
 * modos Iluminação, Sculk e Sculk 2, e os avisos em tela (/avisar sol|sculk|libertacao).
 */
public final class Sol {
    public static final String MODID = "rptag";
    public static ResourceLocation rl(String p) { return ResourceLocation.fromNamespaceAndPath(MODID, p); }

    public static void init(IEventBus modBus) {
        SolAttachments.TYPES.register(modBus);
        SolEffects.EFFECTS.register(modBus);
    }

    private Sol() {}
}
