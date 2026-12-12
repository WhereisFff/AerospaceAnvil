package dev.anvilcraft.aerospace.compat;

import dev.anvilcraft.aerospace.physics.FallingBlockPhysics;
import dev.dubhe.anvilcraft.building.BlueprintMultiblocks;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** 蓝图的方块、实体和附着点使用同一个坐标系，重建时只给离开结构的实体恢复平台速度。 */
public final class BlueprintCoordinates {
    private BlueprintCoordinates() {
    }

    /** 源选区使用开区间上界，不能把紧邻结构边缘的最后一格算到下一艘船。 */
    public static boolean contains(Level level, BlockPos source, AABB area) {
        BlockPos first = BlockPos.containing(area.getMinPosition());
        BlockPos last = BlockPos.containing(Math.nextDown(area.maxX), Math.nextDown(area.maxY), Math.nextDown(area.maxZ));
        return ShipCoordinates.sameFrame(level, source, first) && ShipCoordinates.sameFrame(level, source, last);
    }

    public static boolean includesParts(Level level, BlockPos pos, BlockState state) {
        if (!BlueprintMultiblocks.hasParts(state)) {
            return true;
        }
        for (var part : BlueprintMultiblocks.expectedParts(pos, state)) {
            if (!ShipCoordinates.sameFrame(level, pos, part.pos())) {
                return false;
            }
        }
        return true;
    }

    public static boolean includesEntity(Level level, BlockPos source, CompoundTag entity) {
        var values = entity.getList("Pos", Tag.TAG_DOUBLE);
        if (values.size() != 3) {
            return false;
        }
        Vec3 point = new Vec3(values.getDouble(0), values.getDouble(1), values.getDouble(2));
        BlockPos pos = BlockPos.containing(point);
        if (!Double.isFinite(point.lengthSqr()) || !ShipCoordinates.sameFrame(level, source, pos)) {
            return false;
        }
        for (String key : List.of("BlockPos", "CauldronPos", "TargetPos", "StartPos", Leashable.LEASH_TAG)) {
            var attachment = NbtUtils.readBlockPos(entity, key);
            if (attachment.isPresent() && !ShipCoordinates.sameFrame(level, source, attachment.get())) {
                return false;
            }
        }
        for (Tag part : entity.getCompound("SlidingBlocks").getList("blocks", Tag.TAG_COMPOUND)) {
            var offset = NbtUtils.readBlockPos((CompoundTag) part, "offset");
            if (offset.isEmpty() || !ShipCoordinates.sameFrame(level, source, pos.offset(offset.get()))) {
                return false;
            }
        }
        return !entity.contains("TileX") || ShipCoordinates.sameFrame(level, source,
            new BlockPos(entity.getInt("TileX"), entity.getInt("TileY"), entity.getInt("TileZ")));
    }

    public static List<Entity> entities(Level level, AABB area, List<Entity> entities) {
        if (entities.isEmpty()) {
            return entities;
        }
        var source = Sable.HELPER.getContaining(level, area.getCenter());
        var volume = new StructureVolume(level, BlockPos.containing(area.getCenter()), area);
        return entities.stream().filter(entity -> {
            SubLevel owner = Sable.HELPER.getContaining(entity);
            if (owner != source && (owner != null || entity instanceof HangingEntity)) {
                return false;
            }
            return volume.intersects(entity);
        }).distinct().toList();
    }

    public static @Nullable CompoundTag capture(Entity entity, @Nullable SubLevel frame, @Nullable CompoundTag tag) {
        if (tag == null || frame == null || Sable.HELPER.getContaining(entity) == frame) {
            return tag;
        }
        Pose local = Pose.capture(entity, frame);
        store(tag, local.position(), local.look(), local.velocity());
        for (String key : List.of("BlockPos", "CauldronPos", "TargetPos", "StartPos", Leashable.LEASH_TAG)) {
            NbtUtils.readBlockPos(tag, key).ifPresent(pos -> {
                if (Sable.HELPER.getContaining(entity.level(), pos) == null) {
                    Vec3 point = frame.logicalPose().transformPositionInverse(pos.getCenter());
                    tag.put(key, NbtUtils.writeBlockPos(BlockPos.containing(point)));
                }
            });
        }
        if (tag.contains("Facing", Tag.TAG_BYTE)) {
            Direction face = Direction.from3DDataValue(tag.getByte("Facing"));
            Vec3 normal = frame.logicalPose().transformNormalInverse(Vec3.atLowerCornerOf(face.getNormal()));
            tag.putByte("Facing", (byte) ShipCoordinates.nearest(normal).get3DDataValue());
        }
        return tag;
    }

    /** 撤销建造时按当前甲板位置还原同一份相对位置、视线和速度。 */
    public record Pose(Vec3 position, Vec3 look, Vec3 velocity) {
        public static Pose capture(Entity entity, SubLevel frame) {
            Vec3 point = ShipCoordinates.local(frame, entity.position());
            return new Pose(point, frame.logicalPose().transformNormalInverse(entity.getLookAngle()),
                ShipCoordinates.relativeVelocity(frame, point, entity.getDeltaMovement()));
        }

        public CompoundTag restore(CompoundTag original, SubLevel frame) {
            CompoundTag copy = original.copy();
            store(copy, ShipCoordinates.world(frame, this.position), ShipCoordinates.direction(frame, null, this.look),
                ShipCoordinates.worldVelocity(frame, this.position, this.velocity));
            return copy;
        }
    }

    private static void store(CompoundTag tag, Vec3 position, Vec3 look, Vec3 velocity) {
        tag.put("Pos", vector(position));
        tag.put("Motion", vector(velocity));
        ListTag angles = new ListTag();
        angles.add(FloatTag.valueOf((float) Math.toDegrees(Math.atan2(-look.x, look.z))));
        angles.add(FloatTag.valueOf((float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance()))));
        tag.put("Rotation", angles);
    }

    private static ListTag vector(Vec3 value) {
        ListTag list = new ListTag();
        list.add(DoubleTag.valueOf(value.x));
        list.add(DoubleTag.valueOf(value.y));
        list.add(DoubleTag.valueOf(value.z));
        return list;
    }

    public static void restoreMotion(Entity entity, CompoundTag nbt) {
        if (entity instanceof FallingBlockEntity || Sable.HELPER.getContaining(entity) != null) {
            return;
        }
        ListTag pos = nbt.getList("Pos", Tag.TAG_DOUBLE);
        if (pos.size() != 3) {
            return;
        }
        Vec3 local = new Vec3(pos.getDouble(0), pos.getDouble(1), pos.getDouble(2));
        SubLevel frame = Sable.HELPER.getContaining(entity.level(), local);
        if (frame != null) {
            // Sable 在 addFreshEntity 时已经旋转了局部速度。
            entity.addDeltaMovement(FallingBlockPhysics.velocityAt(entity.level(), frame, local));
        }
    }
}
