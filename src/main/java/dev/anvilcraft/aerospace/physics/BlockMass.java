package dev.anvilcraft.aerospace.physics;

import dev.dubhe.anvilcraft.block.NegativeMatterBlock;
import dev.dubhe.anvilcraft.block.NeutronIrradiatorBlock;
import dev.ryanhcode.sable.physics.config.block_properties.PhysicsBlockPropertyHelper;
import net.minecraft.world.level.block.state.BlockState;

/** Sable 用正惯性质量求质心，重力质量等于惯性质量减去浮力材料抵消的部分。 */
public final class BlockMass {
    private BlockMass() {
    }

    public static double inertia(BlockState state, double mass) {
        if (state.getBlock() instanceof NegativeMatterBlock) {
            return Math.abs(mass);
        }
        // 仅剩辐照器时，零惯性会让 Sable 销毁整船。材料提供等额升力，净重仍为零。
        if (mass == 0 && state.getBlock() instanceof NeutronIrradiatorBlock) {
            var material = PhysicsBlockPropertyHelper.getFloatingMaterial(state);
            if (material != null) {
                return material.liftStrength() * PhysicsBlockPropertyHelper.getFloatingScale(state);
            }
        }
        return mass;
    }
}
