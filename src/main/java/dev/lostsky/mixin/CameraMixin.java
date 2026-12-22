package dev.lostsky.mixin;

import dev.lostsky.core.Core;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// setPosition is protected and shadowed here; setRotation is reached once by reflection and cached,
// with a field fallback for builds that rename or inline it.
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow protected abstract void setPosition(double x, double y, double z);

    private static Method setRotation;
    private static Field fYaw, fPitch;
    private static boolean resolved;

    @Inject(method = "setup", at = @At("TAIL"))
    private void lostsky$freecam(BlockGetter area, Entity focused, boolean thirdPerson,
                                 boolean inverse, float tickDelta, CallbackInfo ci) {
        if (!Core.freecamOn) return;
        Camera self = (Camera) (Object) this;
        setPosition(Core.freecamRX(tickDelta), Core.freecamRY(tickDelta), Core.freecamRZ(tickDelta));
        float yaw = Core.freecamRYaw(tickDelta);
        float pitch = Core.freecamRPitch(tickDelta);
        if (!resolved) {
            resolved = true;
            try {
                setRotation = Camera.class.getDeclaredMethod("setRotation", float.class, float.class);
                setRotation.setAccessible(true);
            } catch (Throwable ignored) {
                setRotation = null;
            }
            if (setRotation == null) {
                try {
                    fYaw = Camera.class.getDeclaredField("yaw");
                    fYaw.setAccessible(true);
                } catch (Throwable ignored) {}
                try {
                    fPitch = Camera.class.getDeclaredField("pitch");
                    fPitch.setAccessible(true);
                } catch (Throwable ignored) {}
            }
        }
        if (setRotation != null) {
            try {
                setRotation.invoke(self, yaw, pitch);
                return;
            } catch (Throwable ignored) {
                setRotation = null;
            }
        }
        try { if (fYaw != null) fYaw.setFloat(self, yaw); } catch (Throwable ignored) {}
        try { if (fPitch != null) fPitch.setFloat(self, pitch); } catch (Throwable ignored) {}
    }
}