package es.vecino.mixin;

import es.vecino.ClientNames;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameMenuScreen.class)
abstract class PauseMenuMixin extends Screen {
    protected PauseMenuMixin(Text title) { super(title); }

    @Inject(method = "initWidgets", at = @At("TAIL"))
    private void vecinoSettings(CallbackInfo info) {
        if (ClientNames.active()) {
            addDrawableChild(ButtonWidget.builder(Text.translatable("key.vecino.settings"),
                    button -> ClientNames.settings(this)).dimensions(5, 5, 108, 20).build());
        }
    }
}
