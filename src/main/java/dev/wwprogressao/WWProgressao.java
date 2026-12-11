package dev.wwprogressao;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.MapCodec;
import dev.wwprogressao.event.ServerEvents;
import dev.wwprogressao.loot.ScrollLootModifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.slf4j.Logger;

import java.util.function.Supplier;

@Mod(WWProgressao.MODID)
public class WWProgressao {
    public static final String MODID = "wwprogressao";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> LOOT_MODIFIERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, MODID);

    public static final Supplier<MapCodec<ScrollLootModifier>> PERGAMINHOS =
            LOOT_MODIFIERS.register("pergaminhos", () -> ScrollLootModifier.CODEC);

    public WWProgressao(IEventBus modBus, ModContainer container) {
        LOOT_MODIFIERS.register(modBus);
        NeoForge.EVENT_BUS.register(ServerEvents.class);
    }
}
