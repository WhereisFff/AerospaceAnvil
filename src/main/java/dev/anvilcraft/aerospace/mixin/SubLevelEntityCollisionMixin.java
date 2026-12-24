package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.anvilcraft.aerospace.physics.AcceleratorImpact;
import dev.anvilcraft.aerospace.physics.FallingBlockOrientation;
import dev.anvilcraft.aerospace.physics.FallingBlockPhysics;
import dev.dubhe.anvilcraft.entity.FallingGiantAnvilEntity;
import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.dubhe.anvilcraft.util.AccelerateManager;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.math.LevelReusedVectors;
import dev.ryanhcode.sable.api.math.OrientedBoundingBox3d;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.entity_collision.SubLevelEntityCollision;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.function.Function;

@Mixin(value = SubLevelEntityCollision.class, remap = false)
abstract class SubLevelEntityCollisionMixin {
    @Inject(method = "collide", at = @At("HEAD"), cancellable = true)
    private static void aerospace$passThroughShip(
        Entity entity, Vec3 motion, Vec3 velocity, LevelReusedVectors sink,
        CallbackInfoReturnable<SubLevelEntityCollision.CollisionInfo> cir
    ) {
        if (entity instanceof ItemEntity item && item.getItem().is(ModItems.NEUTRONIUM_INGOT)) {
            var info = new SubLevelEntityCollision.CollisionInfo();
            info.motion = motion.add(velocity);
            cir.setReturnValue(info);
        }
    }

    @ModifyExpressionValue(method = "collide", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;"
        + "minmax(Lnet/minecraft/world/phys/AABB;)Lnet/minecraft/world/phys/AABB;"))
    private static AABB aerospace$anvilBounds(AABB bounds, @Local(argsOnly = true) Entity entity,
                                              @Share("anvilRotation") LocalRef<Quaterniondc> rotation) {
        boolean giant = entity instanceof FallingGiantAnvilEntity;
        if (entity instanceof FallingBlockEntity falling && (giant || FallingBlockPhysics.isSingleAnvil(falling))) {
            Quaternionf pose = ((FallingBlockOrientation) entity).aerospace$getOrientation();
            if (pose.x != 0 || pose.z != 0 || giant && pose.y != 0) {
                rotation.set(new Quaterniond(pose));
                // 铁砧绕自身中心转动，候选范围需包含旋转后伸出原碰撞箱的棱角。
                AABB box = entity.getBoundingBox();
                double radius = box.getMaxPosition().distanceTo(box.getMinPosition()) / 2;
                return bounds.inflate(radius - box.getXsize() / 2, radius - box.getYsize() / 2, radius - box.getZsize() / 2);
            }
        }
        return bounds;
    }

    @ModifyArg(method = "collide", at = @At(value = "INVOKE", target = "Ldev/ryanhcode/sable/api/math/OrientedBoundingBox3d;"
        + "setOrientation(Lorg/joml/Quaterniondc;)Ldev/ryanhcode/sable/api/math/OrientedBoundingBox3d;"))
    private static Quaterniondc aerospace$anvilBox(Quaterniondc original, @Share("anvilRotation") LocalRef<Quaterniondc> rotation) {
        return rotation.get() == null ? original : rotation.get();
    }

    @ModifyArg(
        method = "collide",
        at = @At(value = "INVOKE", target = "Ldev/ryanhcode/sable/mixinterface/EntityExtension;"
            + "sable$setPosSuperRaw(Lnet/minecraft/world/phys/Vec3;)V", ordinal = 0)
    )
    private static Vec3 aerospace$giantAnvilAnchor(Vec3 feet, @Local(argsOnly = true) Entity entity) {
        // 巨型铁砧以中层方块为原点，临时跟踪位置也需保留原点相对于碰撞箱底部的高度。
        return entity instanceof FallingGiantAnvilEntity ? feet.add(0, entity.getY() - entity.getBoundingBox().minY, 0) : feet;
    }

    @ModifyExpressionValue(
        method = "collide",
        at = @At(value = "INVOKE", target = "Ldev/ryanhcode/sable/companion/math/JOMLConversion;"
            + "toJOML(Lnet/minecraft/core/Position;)Lorg/joml/Vector3d;", ordinal = 0)
    )
    private static Vector3d aerospace$relativeMotion(
        Vector3d motion, @Local(argsOnly = true) Entity entity,
        @Share("carrier") LocalRef<Vec3> carrier
    ) {
        Vec3 velocity = entity instanceof FallingBlockEntity falling
            ? FallingBlockPhysics.collisionVelocity(falling, new Vec3(motion.x, motion.y, motion.z)) : Vec3.ZERO;
        carrier.set(velocity);
        // 仅拆分子步位移，碰撞候选范围与子步数仍使用完整世界位移。
        return motion.sub(velocity.x, velocity.y, velocity.z);
    }

    @ModifyExpressionValue(
        method = "collide",
        at = @At(value = "INVOKE", target = "Ldev/ryanhcode/sable/companion/math/JOMLConversion;"
            + "toJOML(Lnet/minecraft/core/Position;)Lorg/joml/Vector3d;", ordinal = 1)
    )
    private static Vector3d aerospace$carrierMotion(
        Vector3d motion, @Share("carrier") LocalRef<Vec3> carrier
    ) {
        // 接触飞艇后 Sable 会加入平台位移，继承速度走同一分量可避免着地时重复前进。
        Vec3 velocity = carrier.get();
        return motion.add(velocity.x, velocity.y, velocity.z);
    }

    @ModifyExpressionValue(method = "collide", at = {
        @At(value = "INVOKE", target = "Ljava/lang/Math;min(II)I"),
        @At(value = "INVOKE", target = "Ljava/lang/Math;clamp(JII)I")
    }, allow = 1)
    private static int aerospace$impactSteps(
        int steps, @Local(argsOnly = true) Entity entity, @Local(argsOnly = true, ordinal = 0) Vec3 motion,
        @Local ObjectSet<SubLevel> intersecting
    ) {
        if (!(entity instanceof FallingBlockEntity)) {
            return steps;
        }
        Vec3 center = entity.getBoundingBox().getCenter();
        double travel = motion.length();
        for (SubLevel ship : intersecting) {
            Vec3 local = ship.lastPose().transformPositionInverse(center);
            travel = Math.max(travel, ship.logicalPose().transformPosition(local).distanceTo(center.add(motion)));
        }
        return Math.max(steps, Mth.ceil(Math.min(travel, AccelerateManager.MAX_ACCELERATED_SPEED) * 2));
    }

    @WrapOperation(method = "collide", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/core/BlockPos;betweenClosed("
            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)Ljava/lang/Iterable;"))
    private static Iterable<BlockPos> aerospace$substepBounds(
        BlockPos min, BlockPos max, Operation<Iterable<BlockPos>> original, @Local(argsOnly = true) Entity entity,
        @Local(argsOnly = true) LevelReusedVectors sink, @Local(ordinal = 0) OrientedBoundingBox3d movingBox
    ) {
        if (!(entity instanceof FallingBlockEntity)
            || max.getX() - min.getX() <= 6 && max.getY() - min.getY() <= 6 && max.getZ() - min.getZ() <= 6) {
            return original.call(min, max);
        }
        // 高速长路径的每个子步只访问当前包围盒附近的方块，额外留出围墙和栅栏伸出的高度。
        var center = movingBox.getPosition();
        Vec3 point = sink.subLevelPose.transformPositionInverse(new Vec3(center.x(), center.y(), center.z()));
        double radius = movingBox.getDimensions().length() / 2 + 1;
        BlockPos low = BlockPos.containing(point.add(-radius, -radius - 1, -radius));
        BlockPos high = BlockPos.containing(point.add(radius, radius, radius));
        return original.call(low, high);
    }

    @WrapOperation(method = "collide", at = @At(value = "INVOKE",
        target = "Ljava/util/Map;computeIfAbsent(Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;"))
    private static Object aerospace$blockContact(
        Map<?, ?> collisions, Object key, Function<?, ?> record, Operation<Object> original,
        @Local(argsOnly = true) Entity entity, @Local(argsOnly = true) LevelReusedVectors sink
    ) {
        if (entity instanceof AcceleratorImpact impact && key instanceof SubLevel ship
            && Sable.HELPER.getContaining(entity.level(), sink.maxBlockPos) == ship) {
            impact.aerospace$contact(ship, sink);
        }
        return original.call(collisions, key, record);
    }
}
