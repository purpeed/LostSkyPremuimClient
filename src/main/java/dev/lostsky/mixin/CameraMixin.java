package dev.lostsky.mixin;

import dev.lostsky.core.Core;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {

    @Inject(method = "setup", at = @At("TAIL"), require = 0)
    private void lostsky$freecam(BlockGetter level, Entity entity, boolean detached, boolean thirdPersonReverse, float partialTick, CallbackInfo ci) {
        if (!Core.freecamOn) return;
        Camera self = (Camera) (Object) this;
        try {
            java.lang.reflect.Method m = Camera.class.getDeclaredMethod("setPosition", double.class, double.class, double.class);
            m.setAccessible(true);
            m.invoke(self, Core.freecamX, Core.freecamY, Core.freecamZ);
        } catch (Throwable ignored) {
            try {
                java.lang.reflect.Method m = Camera.class.getDeclaredMethod("setPos", double.class, double.class, double.class);
                m.setAccessible(true);
                m.invoke(self, Core.freecamX, Core.freecamY, Core.freecamZ);
            } catch (Throwable ignored2) {}
        }
        try {
            java.lang.reflect.Method m = Camera.class.getDeclaredMethod("setRotation", float.class, float.class);
            m.setAccessible(true);
            m.invoke(self, Core.freecamYaw, Core.freecamPitch);
        } catch (Throwable ignored) {}
    }
}
