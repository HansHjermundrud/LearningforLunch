package es.vecino.mixin;

import es.vecino.TutorMusic;
import net.minecraft.client.sound.SoundSystem;
import net.minecraft.sound.SoundCategory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SoundSystem.class)
abstract class SoundVolumeMixin {
    @Inject(method = "getAdjustedVolume(FLnet/minecraft/sound/SoundCategory;)F",
            at = @At("RETURN"), cancellable = true)
    private void vecinoMix(float sourceVolume, SoundCategory category, CallbackInfoReturnable<Float> info) {
        float original = info.getReturnValueF();
        float adjusted = TutorMusic.adjust(category, original);
        if (adjusted != original) info.setReturnValue(adjusted);
    }
}
