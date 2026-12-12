package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.physics.AcceleratorImpact;
import dev.dubhe.anvilcraft.api.event.AnvilEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = AnvilEvent.CollisionBlock.class, remap = false)
abstract class AcceleratorImpactEventMixin {
    @Unique
    private static final String AEROSPACE_IMPACT = "<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;"
        + "Lnet/minecraft/world/entity/item/FallingBlockEntity;DD)V";

    @ModifyVariable(method = AEROSPACE_IMPACT, at = @At("HEAD"), argsOnly = true, order = 900)
    private static BlockPos aerospace$block(
        BlockPos original, @Local(argsOnly = true) FallingBlockEntity entity,
        @Local(argsOnly = true, ordinal = 0) double speed, @Local(argsOnly = true, ordinal = 1) double normalSpeed
    ) {
        var impact = (AcceleratorImpact) entity;
        var contact = impact.aerospace$getContact();
        BlockPos target = impact.aerospace$impactBlock(original);
        // 沿用铁砧工艺的命中顺序，擦过地面时仍应允许同次移动中的正碰触发配方。
        return contact != null && contact.sufficient() && !AnvilEvent.CollisionBlock.hasSufficientNormalSpeed(speed, normalSpeed)
            ? contact.block() : target;
    }

    @ModifyVariable(method = AEROSPACE_IMPACT, at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static double aerospace$speed(
        double speed, @Local(argsOnly = true) BlockPos pos, @Local(argsOnly = true) FallingBlockEntity entity
    ) {
        var contact = ((AcceleratorImpact) entity).aerospace$getContact();
        return contact != null && contact.block().equals(pos) ? contact.speed() : speed;
    }

    @ModifyVariable(method = AEROSPACE_IMPACT, at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private static double aerospace$normalSpeed(
        double normal, @Local(argsOnly = true) BlockPos pos, @Local(argsOnly = true) FallingBlockEntity entity
    ) {
        var contact = ((AcceleratorImpact) entity).aerospace$getContact();
        return contact != null && contact.block().equals(pos) ? contact.normalSpeed() : normal;
    }
}
