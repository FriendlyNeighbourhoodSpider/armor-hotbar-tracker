package local.kitwatch.mixin;

import java.util.Arrays;
import local.kitwatch.KitWatch;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameOptions.class)
public abstract class ControlsMixin {
    @Shadow @Final @Mutable public KeyBinding[] allKeys;

    @Inject(method = "load", at = @At("HEAD"), require = 1)
    private void kitwatch$registerControls(CallbackInfo ci) {
        KeyBinding binding = KitWatch.openScreenKey();
        for (KeyBinding existing : allKeys) if (existing == binding) return;
        // load() is called by the constructor after allKeys has been initialized.
        // Register first so vanilla loads/saves the binding and lists it in Controls.
        allKeys = Arrays.copyOf(allKeys, allKeys.length + 1);
        allKeys[allKeys.length - 1] = binding;
    }
}
