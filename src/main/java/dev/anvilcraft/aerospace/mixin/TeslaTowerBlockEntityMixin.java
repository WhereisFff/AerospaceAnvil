package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.dubhe.anvilcraft.block.entity.TeslaTowerBlockEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

@Mixin(value = TeslaTowerBlockEntity.class, remap = false)
abstract class TeslaTowerBlockEntityMixin {
    @Shadow
    private @Nullable LivingEntity targetEntity;

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/phys/AABB;intersects(Lnet/minecraft/world/phys/AABB;)Z"))
    private boolean aerospace$stillInRange(AABB area, AABB box, Operation<Boolean> original) {
        var tower = (TeslaTowerBlockEntity) (Object) this;
        if (this.targetEntity == null) {
            return original.call(area, box);
        }
        return new StructureVolume(this.targetEntity.level(), tower.getBlockPos(), area).intersects(this.targetEntity);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<LivingEntity> aerospace$targets(Level level, Class<LivingEntity> type, AABB box, Operation<List<LivingEntity>> original) {
        var pos = ((TeslaTowerBlockEntity) (Object) this).getBlockPos();
        return new StructureVolume(level, pos, box).filter(original.call(level, type, box));
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/core/BlockPos;betweenClosedStream(Lnet/minecraft/world/phys/AABB;)Ljava/util/stream/Stream;"))
    private Stream<BlockPos> aerospace$rods(AABB box, Operation<Stream<BlockPos>> original) {
        var tower = (TeslaTowerBlockEntity) (Object) this;
        Level level = tower.getLevel();
        if (level == null || Sable.HELPER.getContaining(tower) == null
            && !Sable.HELPER.getAllIntersecting(level, new BoundingBox3d(box)).iterator().hasNext()) {
            return original.call(box);
        }
        var volume = new StructureVolume(level, tower.getBlockPos(), box);
        var rods = volume.blocks(true, pos -> level.getBlockState(pos).getBlock() instanceof LightningRodBlock);
        return StreamSupport.stream(rods.spliterator(), false);
    }

    @ModifyArg(method = "tick", at = @At(value = "INVOKE",
        target = "Ljava/util/stream/Stream;min(Ljava/util/Comparator;)Ljava/util/Optional;"))
    private Comparator<Object> aerospace$nearest(Comparator<Object> original) {
        var tower = (TeslaTowerBlockEntity) (Object) this;
        Level level = tower.getLevel();
        if (level == null) {
            return original;
        }
        Vec3 center = ShipCoordinates.center(level, tower.getBlockPos());
        return Comparator.comparingDouble(value -> center.distanceToSqr(value instanceof BlockPos pos
            ? ShipCoordinates.center(level, pos) : Sable.HELPER.projectOutOfSubLevel(level, ((LivingEntity) value).position())));
    }
}
