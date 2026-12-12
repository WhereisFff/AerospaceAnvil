package dev.anvilcraft.aerospace.mixin.accessor;

import dev.dubhe.anvilcraft.util.GravityManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Collection;
import java.util.Map;

/** 刚体与实体共享同一组引力源，刚体额外排除自身携带的天体。 */
@Mixin(targets = "dev.dubhe.anvilcraft.util.GravityManager$GravityFieldIndex", remap = false)
public interface GravityIndexAccess {
    @Accessor("sourcesById")
    Map<BlockPos, GravityManager.GravitySource> aerospace$sourcesById();

    @Invoker("sourcesAt")
    Collection<GravityManager.GravitySource> aerospace$sourcesAt(Vec3 position);

    @Invoker("sourcesIntersecting")
    Collection<GravityManager.GravitySource> aerospace$sourcesIntersecting(AABB bounds);
}
