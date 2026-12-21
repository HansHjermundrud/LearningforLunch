package es.vecino.mixin;

import es.vecino.LocalSkins;
import net.minecraft.client.render.entity.VillagerEntityRenderer;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Preserve biome, profession, badge and held-item feature renderers. */
@Mixin(VillagerEntityRenderer.class)
abstract class VillagerSkinMixin {
    @Inject(method = "getTexture(Lnet/minecraft/entity/passive/VillagerEntity;)Lnet/minecraft/util/Identifier;",
            at = @At("HEAD"), cancellable = true)
    private void vecinoSkin(VillagerEntity villager, CallbackInfoReturnable<Identifier> result) {
        var texture = LocalSkins.lookup(villager);
        if (texture != null) result.setReturnValue(texture);
    }
}
