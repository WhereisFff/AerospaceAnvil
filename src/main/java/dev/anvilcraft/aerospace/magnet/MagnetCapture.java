package dev.anvilcraft.aerospace.magnet;

import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.anvilcraft.aerospace.mixin.accessor.FallingBlockAccess;
import dev.anvilcraft.aerospace.physics.FallingBlockPhysics;
import dev.dubhe.anvilcraft.AnvilCraft;
import dev.dubhe.anvilcraft.api.entity.IAnvilCraftEntityExtension;
import dev.dubhe.anvilcraft.block.MagnetBlock;
import dev.dubhe.anvilcraft.init.block.ModBlockTags;
import dev.dubhe.anvilcraft.util.MagnetUtil;
import dev.dubhe.anvilcraft.util.TriggerUtil;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * 在动态结构的局部吸附柱中选择铁砧，并使用结构坐标完成方块更新。
 */
public final class MagnetCapture {
    private MagnetCapture() {
    }

    public static boolean isActive(BlockState state) {
        return state.getBlock() instanceof MagnetBlock && !state.getValue(MagnetBlock.LIT);
    }

    public static void attract(ServerLevel level, BlockPos magnetPos, @Nullable ServerSubLevel subLevel) {
        if (subLevel != null && subLevel.isRemoved()) {
            return;
        }
        BlockState magnet = level.getBlockState(magnetPos);
        if (!isActive(magnet)) {
            if (subLevel != null) {
                ((MagnetIndex) subLevel.getPlot()).aerospace$updateMagnet(magnetPos, magnet);
            }
            return;
        }
        BlockPos destination = magnetPos.below();
        if (level.getBlockState(destination).is(BlockTags.ANVIL)) {
            return;
        }
        int distance = AnvilCraft.CONFIG.equipment.magnetAttractsDistance;
        if (distance <= 0) {
            return;
        }
        AABB column = new AABB(destination).expandTowards(0, 1 - distance, 0);
        List<FallingBlockEntity> entities = level.getEntitiesOfClass(
            FallingBlockEntity.class, column, entity -> entity.isAlive()
                && !((FallingBlockAccess) entity).aerospace$cancelDrop()
                && !(entity instanceof IAnvilCraftEntityExtension) && isMagneticAnvil(entity.getBlockState())
        );
        for (int offset = 1; offset <= distance; offset++) {
            BlockPos pos = magnetPos.below(offset);
            BlockState state = level.getBlockState(pos);
            if (isMagneticAnvil(state)) {
                if (obstructed(level, subLevel, destination, pos)) {
                    return;
                }
                level.destroyBlock(destination, true);
                level.setBlockAndUpdate(destination, state);
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                MagnetUtil.animateAnvilFromMagnet(level, pos.getBottomCenter(), state, magnetPos);
                TriggerUtil.liftingAnvil(level, pos);
                return;
            }
            StructureVolume cell = null;
            for (FallingBlockEntity entity : entities) {
                SubLevel owner = Sable.HELPER.getContaining(entity);
                if (!entity.isAlive() || owner != null && owner != subLevel) {
                    continue;
                }
                if (cell == null) {
                    cell = new StructureVolume(level, magnetPos, new AABB(pos));
                }
                if (!cell.intersects(entity)) {
                    continue;
                }
                if (obstructed(level, subLevel, destination, pos)) {
                    return;
                }
                final Vec3 start = ShipCoordinates.position(entity, subLevel, entity.position());
                BlockState capturedState = owner == subLevel
                    ? entity.getBlockState() : FallingBlockPhysics.stateForPlacement(entity, subLevel);
                // 邻居更新会再次触发其他磁铁，先移除实体可避免同一铁砧被重复捕获。
                entity.discard();
                level.destroyBlock(destination, true);
                level.setBlockAndUpdate(destination, capturedState);
                MagnetUtil.animateAnvilFromMagnet(level, start, capturedState, magnetPos, entity.getId());
                TriggerUtil.liftingAnvil(level, pos);
                return;
            }
            if (!state.isAir() && !(state.getBlock() instanceof LiquidBlock)) {
                return;
            }
        }
    }

    private static boolean isMagneticAnvil(BlockState state) {
        return state.is(BlockTags.ANVIL) && !state.is(ModBlockTags.NON_MAGNETIC);
    }

    private static boolean obstructed(ServerLevel level, @Nullable SubLevel owner, BlockPos top, BlockPos bottom) {
        // 只有找到候选铁砧才检查外部遮挡，避免每个磁铁每刻遍历整个世界吸附柱。
        AABB bounds = AABB.encapsulatingFullBlocks(top, bottom).deflate(1.0E-6);
        StructureVolume column = new StructureVolume(level, top, bounds);
        return column.blocks(owner != null, pos -> {
            if (owner != null && Sable.HELPER.getContaining(level, pos) == owner) {
                return false;
            }
            BlockState state = level.getBlockState(pos);
            return !state.isAir() && !(state.getBlock() instanceof LiquidBlock);
        }).iterator().hasNext();
    }
}
