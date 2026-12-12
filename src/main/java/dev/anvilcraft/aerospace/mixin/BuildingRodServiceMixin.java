package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.BlueprintCoordinates;
import dev.anvilcraft.aerospace.compat.ShipAnchor;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.dubhe.anvilcraft.building.BlueprintMultiblocks;
import dev.dubhe.anvilcraft.building.BlueprintPlacement;
import dev.dubhe.anvilcraft.building.BuildingRodService;
import dev.dubhe.anvilcraft.building.StructureSnapshot;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.function.Predicate;

@Mixin(value = BuildingRodService.class, remap = false)
abstract class BuildingRodServiceMixin {
    @Unique
    private static final Map<ServerPlayer, ShipAnchor> AEROSPACE_SELECTIONS = new WeakHashMap<>();

    @Unique
    private static final Map<ServerPlayer, ShipAnchor> AEROSPACE_CONFIRMATIONS = new WeakHashMap<>();
    @Unique
    private static final String AEROSPACE_COMMIT = "commit(Lnet/minecraft/server/level/ServerPlayer;Ljava/util/List;ZZ"
        + "Ljava/util/Map;Ljava/util/List;Lnet/minecraft/world/level/levelgen/structure/BoundingBox;J)Z";

    @WrapOperation(method = {
        "start(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;"
            + "Lnet/minecraft/world/phys/BlockHitResult;J)V",
        "box(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/core/Direction;Lnet/minecraft/world/phys/BlockHitResult;J)V",
        "withinReach"
    }, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/Vec3;distanceToSqr(Lnet/minecraft/world/phys/Vec3;)D"))
    private static double aerospace$reach(Vec3 eye, Vec3 point, Operation<Double> original, @Local(argsOnly = true) ServerPlayer player) {
        return original.call(eye, Sable.HELPER.projectOutOfSubLevel(player.level(), point));
    }

    @Inject(method = "start(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;"
        + "Lnet/minecraft/world/phys/BlockHitResult;J)V", at = @At("HEAD"))
    private static void aerospace$reset(
        ServerPlayer player, BlockPos first, Direction face, @Nullable BlockHitResult hit, long seed, CallbackInfo ci
    ) {
        AEROSPACE_SELECTIONS.remove(player);
    }

    @Inject(method = "start(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;"
        + "Lnet/minecraft/world/phys/BlockHitResult;J)V", at = @At(value = "INVOKE",
        target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"), cancellable = true)
    private static void aerospace$begin(
        ServerPlayer player, BlockPos first, Direction face, @Nullable BlockHitResult hit, long seed, CallbackInfo ci
    ) {
        if (hit != null && !ShipCoordinates.sameFrame(player.level(), first, hit.getBlockPos())) {
            ci.cancel();
            return;
        }
        ShipAnchor frame = ShipAnchor.at(player.level(), first);
        if (frame != null) {
            AEROSPACE_SELECTIONS.put(player, frame);
        }
    }

    @Inject(method = "box(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;"
        + "Lnet/minecraft/core/Direction;Lnet/minecraft/world/phys/BlockHitResult;J)V", at = @At(value = "INVOKE", ordinal = 0,
        target = "Ldev/dubhe/anvilcraft/building/BuildingRodService;withinReach("
            + "Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/BlockPos;I)Z"), cancellable = true)
    private static void aerospace$box(
        ServerPlayer player, BlockPos first, BlockPos last, Direction face, @Nullable BlockHitResult hit, long seed, CallbackInfo ci
    ) {
        ShipAnchor selected = AEROSPACE_SELECTIONS.remove(player);
        if (!ShipCoordinates.sameFrame(player.level(), first, last)
            || hit != null && !ShipCoordinates.sameFrame(player.level(), first, hit.getBlockPos())
            || selected != null && !selected.matches(player.level(), first)) {
            ci.cancel();
        }
    }

    @Inject(method = "blueprints", at = @At("HEAD"), cancellable = true)
    private static void aerospace$blueprints(
        ServerPlayer player, BlockPos first, BlockPos last, Rotation rotation, Mirror mirror, boolean partial, CallbackInfo ci
    ) {
        if (!ShipCoordinates.sameFrame(player.level(), first, last)) {
            ci.cancel();
        }
    }

    @WrapOperation(method = "blueprints", at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/building/BlueprintPlacement;"
        + "tile(Ldev/dubhe/anvilcraft/building/StructureSnapshot;Lnet/minecraft/core/BlockPos;)Ljava/util/List;"))
    private static List<BlueprintPlacement> aerospace$tiles(
        BlueprintPlacement placement, StructureSnapshot snapshot, BlockPos last, Operation<List<BlueprintPlacement>> original,
        @Local(argsOnly = true) ServerPlayer player
    ) {
        var copies = original.call(placement, snapshot, last);
        for (BlueprintPlacement copy : copies) {
            var bounds = copy.bounds(snapshot.size());
            var min = new BlockPos(bounds.minX(), bounds.minY(), bounds.minZ());
            var max = new BlockPos(bounds.maxX(), bounds.maxY(), bounds.maxZ());
            if (!ShipCoordinates.sameFrame(player.level(), placement.anchor(), min)
                || !ShipCoordinates.sameFrame(player.level(), placement.anchor(), max)
                || snapshot.ticks().stream().anyMatch(tick ->
                    !ShipCoordinates.sameFrame(player.level(), placement.anchor(), copy.worldOf(tick.pos())))) {
                return List.of();
            }
        }
        return copies;
    }

    @WrapOperation(method = "preview(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;"
        + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Lnet/minecraft/world/phys/BlockHitResult;"
        + "Lnet/minecraft/world/phys/BlockHitResult;J)Ljava/util/List;", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/building/BuildingRodService;volume(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)J"))
    private static long aerospace$previewVolume(
        BlockPos first, BlockPos last, Operation<Long> original, @Local(argsOnly = true) Player player
    ) {
        return ShipCoordinates.sameFrame(player.level(), first, last) ? original.call(first, last) : Long.MAX_VALUE;
    }

    @WrapOperation(method = "planBlueprint", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;"
            + "Ljava/util/function/Predicate;)Ljava/util/List;"))
    private static List<Entity> aerospace$duplicates(
        Level level, Class<Entity> type, AABB bounds, Predicate<Entity> originalFilter, Operation<List<Entity>> original,
        @Local EntityType<?> expected
    ) {
        Vec3 position = bounds.getCenter();
        var ship = Sable.HELPER.getContaining(level, position);
        if (ship == null) {
            return original.call(level, type, bounds, originalFilter);
        }
        Predicate<Entity> filter = entity -> entity.getType() == expected
            && ShipCoordinates.position(entity, ship, entity.position()).distanceToSqr(position) < 0.02;
        return original.call(level, type, bounds, filter);
    }

    @Inject(method = "canModify", at = @At("RETURN"), cancellable = true)
    private static void aerospace$permissions(Player player, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        Level level = player.level();
        if (cir.getReturnValueZ() && Sable.HELPER.isInPlotGrid(level, pos.getX() >> 4, pos.getZ() >> 4)) {
            var ship = Sable.HELPER.getContaining(level, pos);
            BlockPos world = BlockPos.containing(ShipCoordinates.world(ship, pos.getCenter()));
            cir.setReturnValue(ship != null && !ship.isRemoved() && level.getWorldBorder().isWithinBounds(world)
                && level.mayInteract(player, world));
        }
    }

    @WrapOperation(method = {"tile", "planBlocks"}, at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/building/BuildingRodService;canModify("
            + "Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;)Z"))
    private static boolean aerospace$part(
        Player player, BlockPos pos, Operation<Boolean> original, @Local(argsOnly = true, ordinal = 0) BlockPos first
    ) {
        return ShipCoordinates.sameFrame(player.level(), first, pos) && original.call(player, pos);
    }

    @ModifyReturnValue(method = "singlePlacement", at = @At("RETURN"))
    private static List<BuildingRodService.Cell> aerospace$singleGroup(List<BuildingRodService.Cell> cells, UseOnContext use) {
        for (var cell : cells) {
            if (!ShipCoordinates.sameFrame(use.getLevel(), use.getClickedPos(), cell.pos())) {
                return List.of();
            }
        }
        return cells;
    }

    @ModifyExpressionValue(method = "planBlueprint", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/building/BlueprintMultiblocks;expand(Ldev/dubhe/anvilcraft/building/StructureSnapshot;"
            + "Ldev/dubhe/anvilcraft/building/BlueprintPlacement;I)Ljava/util/List;"))
    private static List<BlueprintMultiblocks.PlacedBlock> aerospace$expanded(
        List<BlueprintMultiblocks.PlacedBlock> cells, @Local(argsOnly = true) ServerPlayer player,
        @Local(argsOnly = true) BlueprintPlacement placement
    ) {
        for (var cell : cells) {
            if (!ShipCoordinates.sameFrame(player.level(), placement.anchor(), cell.pos())
                || !BlueprintCoordinates.includesParts(player.level(), cell.pos(), cell.state())) {
                throw new IllegalArgumentException("蓝图多方块跨越结构边界 " + cell.pos());
            }
        }
        return cells;
    }

    @ModifyExpressionValue(method = "planBlueprint", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/building/BuildingEntityTransform;transform("
            + "Ldev/dubhe/anvilcraft/building/StructureSnapshot$EntityEntry;"
            + "Ldev/dubhe/anvilcraft/building/BlueprintPlacement;)Lnet/minecraft/nbt/CompoundTag;"))
    private static CompoundTag aerospace$entity(
        CompoundTag tag, @Local(argsOnly = true) ServerPlayer player, @Local(argsOnly = true) BlueprintPlacement placement
    ) {
        if (!BlueprintCoordinates.includesEntity(player.level(), placement.anchor(), tag)) {
            throw new IllegalArgumentException("蓝图实体跨越结构边界 " + placement.anchor());
        }
        return tag;
    }

    @ModifyExpressionValue(method = AEROSPACE_COMMIT, at = @At(value = "INVOKE",
        target = "Ljava/util/Map;remove(Ljava/lang/Object;)Ljava/lang/Object;"))
    private static @Nullable Object aerospace$priorConfirmation(
        @Nullable Object value, @Local(argsOnly = true) ServerPlayer player, @Local(argsOnly = true) @Nullable BoundingBox bounds
    ) {
        ShipAnchor anchor = AEROSPACE_CONFIRMATIONS.remove(player);
        if (bounds == null) {
            return anchor == null ? value : null;
        }
        return Objects.equals(anchor, ShipAnchor.at(player.level(), bounds.getCenter())) ? value : null;
    }

    @Inject(method = AEROSPACE_COMMIT, at = @At(value = "NEW",
        target = "dev/dubhe/anvilcraft/building/BuildingRodService$Confirmation"))
    private static void aerospace$confirmation(
        CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) ServerPlayer player,
        @Local(argsOnly = true) @Nullable BoundingBox bounds
    ) {
        if (bounds != null) {
            var anchor = ShipAnchor.at(player.level(), bounds.getCenter());
            if (anchor != null) {
                AEROSPACE_CONFIRMATIONS.put(player, anchor);
            }
        }
    }
}
