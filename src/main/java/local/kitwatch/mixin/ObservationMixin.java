package local.kitwatch.mixin;

import local.kitwatch.KitWatch;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EntityStatuses;
import net.minecraft.network.packet.s2c.play.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
abstract class ObservationMixin {
    @Shadow private ClientWorld world;

    @Inject(method = "onEntityEquipmentUpdate", at = @At("TAIL"))
    private void kitwatch$equipment(EntityEquipmentUpdateS2CPacket packet, CallbackInfo ci) {
        KitWatch.equipped(world,packet.getEntityId());
    }
    @Inject(method = "onEntitySpawn", at = @At("TAIL"))
    private void kitwatch$spawn(EntitySpawnS2CPacket packet, CallbackInfo ci) {
        KitWatch.spawn(world,packet.getEntityId());
    }
    @Inject(method = "onEntityTrackerUpdate", at = @At("TAIL"))
    private void kitwatch$metadata(EntityTrackerUpdateS2CPacket packet, CallbackInfo ci) {
        KitWatch.metadata(world,packet.id());
    }
    @Inject(method = "onEntityStatus", at = @At("TAIL"))
    private void kitwatch$status(EntityStatusS2CPacket packet, CallbackInfo ci) {
        if (!KitWatch.enabled()) return;
        byte status = packet.getStatus();
        if (world != null && (status == EntityStatuses.CONSUME_ITEM || status == EntityStatuses.SWAP_HANDS))
            KitWatch.status(world,packet.getEntity(world),status);
    }
}
