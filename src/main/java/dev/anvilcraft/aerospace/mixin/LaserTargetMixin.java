package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.aerospace.compat.LaserBeam;
import dev.anvilcraft.aerospace.compat.MovingLaser;
import dev.dubhe.anvilcraft.block.entity.BaseLaserBlockEntity;
import dev.dubhe.anvilcraft.block.entity.CelestialForgingAnvilLaserInterfaceBlockEntity;
import dev.dubhe.anvilcraft.block.entity.CelestialForgingAnvilPortalBlockEntity;
import dev.dubhe.anvilcraft.block.entity.CreativeLaserBlockEntity;
import dev.dubhe.anvilcraft.block.entity.LargeLaserBlockEntity;
import dev.dubhe.anvilcraft.block.entity.RubyLaserBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = {
    BaseLaserBlockEntity.class, RubyLaserBlockEntity.class, LargeLaserBlockEntity.class, CreativeLaserBlockEntity.class,
    CelestialForgingAnvilLaserInterfaceBlockEntity.class, CelestialForgingAnvilPortalBlockEntity.class
}, remap = false)
abstract class LaserTargetMixin {
    @WrapOperation(
        method = {"tick", "cancelLaserEmission", "serverTick", "tickLandingPortal", "onCancelingIrradiation",
            "resetLaserStateAfterMove", "setRemoved"},
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockEntity("
            + "Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;")
    )
    private @Nullable BlockEntity aerospace$lastReceiver(Level level, BlockPos pos, Operation<BlockEntity> original) {
        LaserBeam.Hit hit = ((MovingLaser) this).aerospace$getBeam();
        // 关闭和拆除发射器时上游仍会访问显示终点，不能在相邻存储区撤销其他光源的照射。
        if (hit != null && hit.target().equals(pos) && (!hit.blocked() || !level.hasChunkAt(pos))) {
            return null;
        }
        return original.call(level, pos);
    }
}
