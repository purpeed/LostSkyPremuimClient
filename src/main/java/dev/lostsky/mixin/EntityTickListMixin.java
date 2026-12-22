package dev.lostsky.mixin;

import dev.lostsky.core.Core;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.entity.EntityTickList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// Same ordering InstantPearlCatch uses: pearls (any throwable) tick before wind charges,
// so a same-tick pearl + wind-charge throw catches instead of depending on map order.
@Mixin(EntityTickList.class)
public abstract class EntityTickListMixin {

    @Redirect(
        method = "forEach",
        at = @At(
            value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/ints/Int2ObjectMap;values()Lit/unimi/dsi/fastutil/objects/ObjectCollection;"
        )
    )
    private ObjectCollection<Entity> lostsky$sortedValues(Int2ObjectMap<Entity> active) {
        ObjectCollection<Entity> values = active.values();
        if (!Core.pearlOn) return values;
        ObjectArrayList<Entity> sorted = new ObjectArrayList<>(values);
        sorted.unstableSort((a, b) -> {
            int pa = priority(a);
            int pb = priority(b);
            if (pa != pb) return Integer.compare(pa, pb);
            return Integer.compare(a.getId(), b.getId());
        });
        return sorted;
    }

    private static int priority(Entity e) {
        if (e instanceof ThrowableProjectile) return 0;
        if (BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().contains("wind_charge")) return 1;
        return 2;
    }
}
