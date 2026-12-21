package es.vecino.mixin;

import es.vecino.ClientNames;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
abstract class StackNameMixin {
    @Inject(method = "getName", at = @At("RETURN"), cancellable = true)
    private void vecinoName(CallbackInfoReturnable<Text> info) {
        Text original = info.getReturnValue();
        Text translated = ClientNames.display((ItemStack)(Object)this, original);
        if (translated != original) info.setReturnValue(translated);
    }
}
