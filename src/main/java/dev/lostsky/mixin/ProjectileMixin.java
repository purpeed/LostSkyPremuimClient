package dev.lostsky.mixin;

import dev.lostsky.core.Core;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Pearls must not collide with the wind charge for the first few ticks.
// The wind charge is what catches the pearl; an early pearl-vs-projectile hit cancels the catch.
@Mixin(Projectile.class)
public abstract class ProjectileMixin {
    private static final int MIN_PEARL_VS_PROJECTILE_TICKS = 2; // only the spawn tick; a longer block lets a flat pearl fly through the charge

    @Inject(method = "canHitEntity(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), cancellable = true)
    private void onCanHit(Entity target, CallbackInfoReturnable<Boolean> cir) {
        if (!Core.pearlOn) return;
        Projectile self = (Projectile) (Object) this;
        if (!(self instanceof ThrowableProjectile throwable)) return;
        if (!(target instanceof Projectile)) return;
        if (throwable.tickCount < MIN_PEARL_VS_PROJECTILE_TICKS) {
            cir.setReturnValue(false);
        }
    }
}
