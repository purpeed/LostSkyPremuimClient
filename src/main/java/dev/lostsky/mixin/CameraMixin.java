package dev.lostsky.mixin;

import dev.lostsky.core.Freecam;
import net.minecraft.client.Camera;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public class CameraMixin {
    @Inject(method = "setup", at = @At("TAIL"))
    private void lostsky$freecam(BlockGetter area, Entity focused, boolean thirdPerson,
                                 boolean inverse, float tickDelta, CallbackInfo ci) {
        if (!Freecam.isActive()) return;
        Camera self = (Camera) (Object) this;
        self.setPosition(Freecam.x(tickDelta), Freecam.y(tickDelta), Freecam.z(tickDelta));
        self.setRotation(Freecam.yaw(tickDelta), Freecam.pitch(tickDelta));
    }
}