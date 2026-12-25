package dev.rptag;

import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * (5.78.54) O FRAGMENTO DE FLUXO voltou: a "ametista vermelha" como item
 * (receita: fragmento de ametista + corante vermelho). Só o fragmento; o bloco continua fora.
 */
public final class FluxoAmetista {

    private FluxoAmetista() {
    }

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(RPTagMod.MODID);

    public static final DeferredItem<?> SHARD =
            ITEMS.registerSimpleItem("fluxo_shard", new net.minecraft.world.item.Item.Properties());
}
