package dev.anvilcraft.aerospace.compat;

import dev.dubhe.anvilcraft.block.HeliostatsBlock;
import dev.dubhe.anvilcraft.block.entity.HeliostatsBlockEntity;
import dev.dubhe.anvilcraft.block.entity.HeliostatsBlockEntity.WorkResult;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jspecify.annotations.Nullable;

/** 用世界日照和反射方向算出镜面在所属结构内的法线。 */
public final class HeliostatPath {
    private HeliostatPath() {
    }

    public static WorkResult validate(HeliostatsBlockEntity mirror, Level level, BlockPos target, Vec3 surface) {
        SubLevel ship = Sable.HELPER.getContaining(mirror);
        Vec3 pivot = ShipCoordinates.world(ship, mirror.getBlockPos().getBottomCenter().add(0, 1.3, 0));
        BlockPos sky = BlockPos.containing(pivot);
        if (!level.hasChunkAt(sky) || !level.hasChunkAt(target) || level.isRainingAt(sky)
            || level.getBrightness(LightLayer.SKY, sky) < 15
            || level.isRaining() && level.getBiome(sky).value().getPrecipitationAt(sky) == Biome.Precipitation.SNOW) {
            return WorkResult.NO_SUN;
        }
        if (shaded(level, pivot, mirror.getBlockPos())) {
            return WorkResult.OBSCURED;
        }
        var hit = level.clip(new ClipContext(pivot, surface, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        if (hit.getType() != HitResult.Type.BLOCK || !target.equals(hit.getBlockPos())) {
            return WorkResult.OBSCURED;
        }
        double angle = level.getSunAngle(1);
        angle = angle <= Math.PI * 1.5 ? angle + Math.PI / 2 : angle - Math.PI * 1.5;
        if (angle > Math.PI) {
            return WorkResult.NO_SUN;
        }
        Vec3 outgoing = surface.subtract(pivot).normalize();
        Vec3 sun = new Vec3(Math.cos(angle), Math.sin(angle), 0);
        Vec3 normal = ShipCoordinates.direction(null, ship, sun.add(outgoing)).normalize();
        if (normal.y <= 0 || outgoing.lengthSqr() == 0) {
            return WorkResult.NO_ROTATION_ANGLE;
        }
        mirror.setNormalVector3f(normal.toVector3f());
        mirror.setIrritateVector3f(ShipCoordinates.direction(null, ship, outgoing).toVector3f());
        return WorkResult.SUCCESS;
    }

    private static boolean shaded(Level level, Vec3 pivot, BlockPos mirror) {
        Vec3 top = new Vec3(pivot.x, level.getMaxBuildHeight(), pivot.z);
        if (blocksSun(level, null, pivot, top, mirror)) {
            return true;
        }
        for (SubLevel frame : Sable.HELPER.getAllIntersecting(level, new BoundingBox3d(new AABB(pivot, top).inflate(1.0E-6)))) {
            if (blocksSun(level, frame, ShipCoordinates.local(frame, pivot), ShipCoordinates.local(frame, top), mirror)) {
                return true;
            }
        }
        return false;
    }

    private static boolean blocksSun(Level level, @Nullable SubLevel frame, Vec3 from, Vec3 to, BlockPos mirror) {
        return BlockGetter.traverseBlocks(from, to, new BeamBlocks(level, frame), (view, pos) -> {
            var state = view.get(pos);
            if (state == null || state.is(Blocks.AIR) || pos.equals(mirror)) {
                return null;
            }
            return state.getBlock() instanceof HeliostatsBlock || state.getLightBlock(level, pos) > 0 ? Boolean.TRUE : null;
        }, view -> false);
    }
}
