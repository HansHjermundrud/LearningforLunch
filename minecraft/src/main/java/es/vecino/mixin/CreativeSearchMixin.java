package es.vecino.mixin;

import es.vecino.ClientNames;
import java.util.Locale;
import java.util.HashSet;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CreativeInventoryScreen.class)
abstract class CreativeSearchMixin {
    @Shadow private TextFieldWidget searchBox;
    @Shadow private static ItemGroup selectedTab;

    @Inject(method = "search", at = @At("TAIL"))
    private void vecinoSearch(CallbackInfo info) {
        if (!ClientNames.active()) return;
        String query = searchBox.getText().strip().toLowerCase(Locale.ROOT);
        if (query.isEmpty() || query.startsWith("#")) return;
        var handler = ((CreativeInventoryScreen)(Object)this).getScreenHandler();
        var seen = new HashSet<Item>();
        for (var stack : handler.itemList) seen.add(stack.getItem());
        // Only expose stacks already offered by the current creative tab.
        for (var stack : selectedTab.getDisplayStacks()) {
            if (!seen.contains(stack.getItem()) && ClientNames.matches(stack, query)) {
                handler.itemList.add(stack);
                seen.add(stack.getItem());
            }
        }
        handler.scrollItems(0);
    }
}
