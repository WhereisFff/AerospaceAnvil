package dev.anvilcraft.aerospace.physics;

import dev.dubhe.anvilcraft.api.event.AnvilEvent;
import dev.ryanhcode.sable.api.math.LevelReusedVectors;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

/** 保留碰撞子步的实际方块和世界位置，避免移除方块改变质心后再反推命中坐标。 */
public record AnvilContact(BlockPos block, Vec3 center, Vec3 anvil, Vec3 platform, double speed, double normalSpeed) {
    public static AnvilContact capture(FallingBlockEntity entity, Vec3 velocity, SubLevel frame, LevelReusedVectors sink) {
        BlockPos block = sink.maxBlockPos.immutable();
        Vector3d point = new Vector3d(sink.entityBoundsCenter).add(sink.collisionMotion).add(sink.maxMTV);
        Vec3 center = new Vec3(point.x, point.y, point.z);
        Vec3 local = sink.subLevelPose.transformPositionInverse(center);
        var box = sink.maxAABB;
        Vec3 contact = new Vec3(Mth.clamp(local.x, box.minX, box.maxX), Mth.clamp(local.y, box.minY, box.maxY),
            Mth.clamp(local.z, box.minZ, box.maxZ));
        Vec3 platform = FallingBlockPhysics.velocityAt(entity.level(), frame, contact);
        Vec3 relative = velocity.subtract(platform);
        var direction = sink.normalizedMtv;
        double normal = -direction.dot(relative.x, relative.y, relative.z);
        Vec3 foot = center.add(0, entity.getY() - entity.getBoundingBox().getCenter().y, 0);
        return new AnvilContact(block, sink.subLevelPose.transformPosition(block.getCenter()), foot, platform, relative.length(), normal);
    }

    public boolean sufficient() {
        return AnvilEvent.CollisionBlock.hasSufficientNormalSpeed(this.speed, this.normalSpeed);
    }
}
