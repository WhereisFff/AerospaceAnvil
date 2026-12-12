package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.anvilcraft.aerospace.mixin.accessor.MagnetizedNodeAccess;
import dev.dubhe.anvilcraft.block.HeliostatsBlock;
import dev.dubhe.anvilcraft.block.entity.HeliostatsBlockEntity;
import dev.dubhe.anvilcraft.entity.CauldronOutletEntity;
import dev.dubhe.anvilcraft.entity.MagnetizedNodeEntity;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.util.LevelAccelerator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Mixin(value = SubLevelAssemblyHelper.class, remap = false)
abstract class SubLevelAssemblyMixin {
    @WrapOperation(method = "moveBlocks", at = @At(value = "INVOKE",
        target = "Ldev/ryanhcode/sable/util/LevelAccelerator;getBlockState("
            + "Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private static BlockState aerospace$moveOutlets(
        LevelAccelerator accelerator, BlockPos pos, Operation<BlockState> original, @Local(argsOnly = true) ServerLevel level,
        @Local(argsOnly = true) SubLevelAssemblyHelper.AssemblyTransform transform,
        @Share("mirrors") LocalRef<Map<BlockPos, BlockPos>> mirrors
    ) {
        BlockState state = original.call(accelerator, pos);
        if (state.getBlock() instanceof HeliostatsBlock && level.getBlockEntity(pos) instanceof HeliostatsBlockEntity mirror
            && mirror.getIrritatePos() != null) {
            if (mirrors.get() == null) {
                mirrors.set(new HashMap<>());
            }
            mirrors.get().put(pos.immutable(), mirror.getIrritatePos());
        }
        if (state.is(BlockTags.CAULDRONS)) {
            for (var outlet : level.getEntitiesOfClass(CauldronOutletEntity.class, new AABB(pos).inflate(1),
                entity -> entity.getCauldronPos().equals(pos))) {
                Vec3 point = transform.apply(outlet.position());
                BlockPos cauldron = transform.apply(pos);
                var direction = transform.getRotation().rotate(outlet.getAttachedDirection());
                if (level == transform.getLevel()) {
                    outlet.setCauldronPos(cauldron);
                    outlet.setAttachedDirection(direction);
                    outlet.moveTo(point);
                } else {
                    var moved = new CauldronOutletEntity(transform.getLevel(), point, cauldron, direction);
                    if (transform.getLevel().addFreshEntity(moved)) {
                        outlet.discard();
                    }
                }
            }
        }
        return state;
    }

    @Inject(method = "assembleBlocks", at = @At("RETURN"))
    private static void aerospace$initialBounds(CallbackInfoReturnable<ServerSubLevel> cir) {
        ServerSubLevel ship = cir.getReturnValue();
        if (!ship.isRemoved() && ship.getPlot().getBoundingBox() != null) {
            // 组装在最后一步才确定世界姿态，首个物理子步之前也会发生物品和电荷查询。
            ship.updateBoundingBox();
        }
    }

    @Inject(method = "moveBlocks", at = @At("RETURN"))
    private static void aerospace$relocateTargets(
        ServerLevel level, SubLevelAssemblyHelper.AssemblyTransform transform, Iterable<BlockPos> blocks, CallbackInfo ci,
        @Share("mirrors") LocalRef<Map<BlockPos, BlockPos>> mirrors
    ) {
        var nodes = BoundingBox.encapsulatingPositions(blocks)
            .map(box -> level.getEntitiesOfClass(MagnetizedNodeEntity.class, AABB.of(box).inflate(1))).orElseGet(List::of);
        if (mirrors.get() == null && nodes.isEmpty()) {
            return;
        }
        Set<BlockPos> moved = new HashSet<>();
        for (BlockPos pos : blocks) {
            moved.add(pos.immutable());
        }
        for (var node : nodes) {
            if (!moved.contains(node.blockPos)) {
                continue;
            }
            Vec3 point = transform.apply(node.position());
            BlockPos support = transform.apply(node.blockPos);
            var destination = transform.getLevel();
            BlockState state = destination.getBlockState(support);
            if (state.isAir()) {
                continue;
            }
            if (level == destination) {
                ((MagnetizedNodeAccess) node).aerospace$setSupport(support, state);
                node.moveTo(point);
            } else if (destination.addFreshEntity(new MagnetizedNodeEntity(destination, point, support))) {
                node.discard();
            }
        }
        if (mirrors.get() == null) {
            return;
        }
        mirrors.get().forEach((pos, target) -> {
            if (moved.contains(target)
                && transform.getLevel().getBlockEntity(transform.apply(pos)) instanceof HeliostatsBlockEntity mirror) {
                mirror.setIrritatePos(transform.apply(target));
            }
        });
    }
}
