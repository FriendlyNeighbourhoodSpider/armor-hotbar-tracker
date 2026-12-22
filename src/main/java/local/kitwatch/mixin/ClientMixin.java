package local.kitwatch.mixin;

import local.kitwatch.KitWatch;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
abstract class ClientMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void kitwatch$tick(CallbackInfo ci) {
        KitWatch.tick((MinecraftClient)(Object)this);
    }
    @Inject(method = "onDisconnected", at = @At("HEAD"))
    private void kitwatch$clear(CallbackInfo ci) { KitWatch.clear(); }
}
