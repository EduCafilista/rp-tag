package dev.rptag.relic;

import com.mojang.serialization.Codec;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.List;
import java.util.function.Supplier;

public final class RelicAttachments {
    public static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Relic.MODID);

    /** Bits das runas já pesquisadas (bit i = Rune i). Salvo, sincronizado, mantido na morte. */
    public static final Supplier<AttachmentType<Integer>> RESEARCH = TYPES.register("rune_research", () ->
            AttachmentType.builder(() -> 0)
                    .serialize(Codec.INT)
                    .sync(ByteBufCodecs.VAR_INT)
                    .copyOnDeath()
                    .build());

    /**
     * (5.78.19) Bits das runas equipadas no porta-runas interno do RP Tag (usado quando o mod
     * Curios não está instalado ou quando o jogador equipa clicando com o botão direito na runa!).
     */
    public static final Supplier<AttachmentType<Integer>> EQUIPPED = TYPES.register("rune_equipped", () ->
            AttachmentType.builder(() -> 0)
                    .serialize(Codec.INT)
                    .sync(ByteBufCodecs.VAR_INT)
                    .copyOnDeath()
                    .build());

    /** Fim da recarga de cada runa (game time), só para a roda mostrar. */
    public static final Supplier<AttachmentType<List<Integer>>> COOLDOWNS = TYPES.register("rune_cd", () ->
            AttachmentType.<List<Integer>>builder(() -> List.of(0, 0, 0, 0, 0, 0, 0))
                    .sync(ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()))
                    .build());

    private RelicAttachments() {}
}
