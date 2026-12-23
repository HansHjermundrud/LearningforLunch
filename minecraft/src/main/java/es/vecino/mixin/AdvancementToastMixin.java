package es.vecino.mixin;

import es.vecino.Advancements;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.client.toast.AdvancementToast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla creates this toast only for a new completion, never the initial sync. */
@Mixin(AdvancementToast.class)
abstract class AdvancementToastMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void vecinoEarned(AdvancementEntry entry, CallbackInfo ci) {
        Advancements.earned(entry);
    }
}
