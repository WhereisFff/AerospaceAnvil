package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.anvilcraft.aerospace.compat.StructureVolume;
import dev.anvilcraft.aerospace.physics.AnvilLanding;
import dev.anvilcraft.aerospace.physics.ShockPlane;
import dev.dubhe.anvilcraft.api.event.AnvilEvent;
import dev.dubhe.anvilcraft.event.giantanvil.shock.ShockContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.function.Predicate;

@Mixin(value = ShockContext.class, remap = false)
abstract class ShockContextMixin {
    @ModifyReturnValue(method = "inflate", at = @At("RETURN"))
    private static ShockContext aerospace$rotate(ShockContext context, AnvilEvent.GiantOnLand event) {
        Direction support = AnvilLanding.support(event.getEntity());
        BlockPos center = event.getPos();
        int radius = (int) Math.sqrt(context.rangePosList().size()) / 2;
        if (support != Direction.DOWN) {
            context.rangePosList().replaceAll(pos -> AnvilLanding.offset(center, support,
                pos.getX() - center.getX(), -1, pos.getZ() - center.getZ()));
        }
        if (!ShipCoordinates.sameFrame(event.getLevel(), center, center.offset(-radius, 0, -radius))
            || !ShipCoordinates.sameFrame(event.getLevel(), center, center.offset(radius, 0, radius))) {
            context.rangePosList().removeIf(pos -> !ShipCoordinates.sameFrame(event.getLevel(), center, pos));
        }
        return new ShockContext(context.level(), center.relative(support, 2),
            context.fallingGiantAnvil(), context.rangePosList(), context.fallDistance());
    }

    @Inject(method = "getShockRadius", at = @At("HEAD"), cancellable = true)
    private void aerospace$radius(CallbackInfoReturnable<Integer> cir) {
        var context = (ShockContext) (Object) this;
        var axis = AnvilLanding.support(context.fallingGiantAnvil()).getAxis();
        if (axis.isHorizontal()) {
            BlockPos center = context.centerPos();
            int radius = 0;
            for (BlockPos pos : context.rangePosList()) {
                int horizontal = axis == Direction.Axis.X ? pos.getZ() - center.getZ() : pos.getX() - center.getX();
                radius = Math.max(radius, Math.max(Math.abs(horizontal), Math.abs(pos.getY() - center.getY())));
            }
            cir.setReturnValue(radius);
        }
    }

    @WrapOperation(method = {"testCorner*", "testBorder*", "getBorderAnvilBehavior"}, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/core/BlockPos;relative(Lnet/minecraft/core/Direction;)Lnet/minecraft/core/BlockPos;"))
    private BlockPos aerospace$frame(BlockPos pos, Direction direction, Operation<BlockPos> original) {
        Direction support = AnvilLanding.support(((ShockContext) (Object) this).fallingGiantAnvil());
        return support == Direction.DOWN ? original.call(pos, direction)
            : AnvilLanding.offset(pos, support, direction.getStepX(), 0, direction.getStepZ());
    }

    @ModifyExpressionValue(method = "getShockEntitiesInRange", at = @At(value = "NEW", target = "net/minecraft/world/phys/AABB"))
    private AABB aerospace$bounceArea(AABB box) {
        return ShockPlane.range((ShockContext) (Object) this, box);
    }

    @WrapOperation(method = {"shockEntitiesAt", "getShockEntitiesInRange"}, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass("
            + "Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private List<Entity> aerospace$entities(
        Level level, Class<Entity> type, AABB box, Predicate<Entity> filter, Operation<List<Entity>> original
    ) {
        var context = (ShockContext) (Object) this;
        return new StructureVolume(level, context.centerPos(), box).filter(original.call(level, type, box, filter));
    }
}
