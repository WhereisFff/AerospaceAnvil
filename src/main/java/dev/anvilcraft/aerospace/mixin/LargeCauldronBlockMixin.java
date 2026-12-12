package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.dubhe.anvilcraft.block.LargeCauldronBlock;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LargeCauldronBlock.class, remap = false)
abstract class LargeCauldronBlockMixin {
    @WrapOperation(method = {"stepOn", "entityInside"}, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/AABB;intersects(Lnet/minecraft/world/phys/AABB;)Z"))
    private boolean aerospace$inside(
        AABB area, AABB item, Operation<Boolean> original, @Local(argsOnly = true) BlockPos pos, @Local(argsOnly = true) Entity entity
    ) {
        var frame = Sable.HELPER.getContaining(entity);
        return frame == Sable.HELPER.getContaining(entity.level(), pos) ? original.call(area, item)
            : new StructureVolume(entity.level(), pos, area).intersects(item, frame);
    }

    @Shadow
    @Final
    private static double CLIMBING_EPSILON;

    @Shadow
    @Final
    private static double BOTTOM_WALL_MIN_Y;

    @ModifyReturnValue(method = "findClimbableWall", at = @At("RETURN"))
    private static @Nullable BlockPos aerospace$findWall(
        @Nullable BlockPos original, LevelReader reader, LivingEntity entity
    ) {
        if (original != null || !(reader instanceof Level level) || !ShipCoordinates.hasShips(level)
            || Sable.HELPER.getContaining(entity) != null) {
            return original;
        }
        var bounds = entity.getBoundingBox().inflate(CLIMBING_EPSILON);
        var ships = Sable.HELPER.getAllIntersecting(level, new BoundingBox3d(bounds));
        for (SubLevel ship : ships) {
            var local = new BoundingBox3d(bounds).transformInverse(ship.logicalPose(), new BoundingBox3d()).toMojang();
            for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(local.getMinPosition()),
                BlockPos.containing(local.getMaxPosition()))) {
                if (Sable.HELPER.getContaining(level, pos) != ship || !level.hasChunkAt(pos)) {
                    continue;
                }
                BlockState state = level.getBlockState(pos);
                if (state.getBlock() instanceof LargeCauldronBlock block && aerospace$touches(block, state, pos, ship, entity)) {
                    return pos.immutable();
                }
            }
        }
        return null;
    }

    @WrapOperation(method = "isLadder", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/block/LargeCauldronBlock;touchesWall(Lnet/minecraft/world/level/block/state/BlockState;"
            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/AABB;)Z"))
    private boolean aerospace$ladder(
        BlockState state, BlockPos pos, AABB bounds, Operation<Boolean> original, @Local(argsOnly = true) LivingEntity entity
    ) {
        SubLevel ship = Sable.HELPER.getContaining(entity.level(), pos);
        if (ship == null || Sable.HELPER.getContaining(entity) == ship) {
            return original.call(state, pos, bounds);
        }
        return aerospace$touches((LargeCauldronBlock) (Object) this, state, pos, ship, entity);
    }

    @Unique
    private static boolean aerospace$touches(
        LargeCauldronBlock block, BlockState state, BlockPos pos, SubLevel ship, LivingEntity entity
    ) {
        var volume = new StructureVolume(entity.level(), entity.blockPosition(), entity.getBoundingBox());
        var part = state.getValue(LargeCauldronBlock.HALF);
        double minY = pos.getY() + (part.getOffsetY() == 0 ? BOTTOM_WALL_MIN_Y : 0);
        for (AABB shape : block.getPartShape(state).toAabbs()) {
            AABB wall = shape.move(pos);
            double bottom = Math.max(minY, wall.minY);
            if (wall.maxY <= bottom) {
                continue;
            }
            // 仅沿锅的两条水平轴放宽贴壁间隙，保留对锅脚、水平面和已经穿入墙体的排除。
            AABB side = wall.setMinY(bottom).deflate(0, CLIMBING_EPSILON, 0);
            if (volume.intersects(side.inflate(CLIMBING_EPSILON, 0, CLIMBING_EPSILON), ship)
                && !volume.intersects(side.deflate(CLIMBING_EPSILON, 0, CLIMBING_EPSILON), ship)) {
                return true;
            }
        }
        return false;
    }
}
