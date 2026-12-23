package dev.rptag.mixin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.multiplayer.ClientSuggestionProvider;

/** (5.78.49) o TAB-complete dos comandos sugere também os apelidos de hiddenname. */
@Mixin(ClientSuggestionProvider.class)
public abstract class ClientSuggestionsHiddenNameMixin {

    @Inject(method = "getOnlinePlayerNames", at = @At("RETURN"), cancellable = true)
    private void rptag$hiddennames(CallbackInfoReturnable<Collection<String>> cir) {
        try {
            Collection<String> extra = dev.rptag.client.ClientHiddenNames.apelidos();
            if (extra.isEmpty()) return;
            List<String> todos = new ArrayList<>(cir.getReturnValue());
            for (String a : extra) if (!todos.contains(a)) todos.add(a);
            cir.setReturnValue(todos);
        } catch (Throwable ignorado) {
        }
    }
}
