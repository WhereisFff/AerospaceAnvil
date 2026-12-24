package dev.anvilcraft.aerospace.mixin;

import dev.anvilcraft.aerospace.physics.NeutroniumLoad;
import dev.ryanhcode.sable.api.physics.mass.MergedMassTracker;
import dev.ryanhcode.sable.physics.config.block_properties.PhysicsBlockPropertyHelper;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.util.SableMathUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3d;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.LinkedHashMap;
import java.util.Map;

@Mixin(value = MergedMassTracker.class, remap = false)
abstract class MergedMassTrackerMixin implements NeutroniumLoad {
    @Shadow
    @Final
    private ServerSubLevel subLevel;
    @Shadow
    private double mass;
    @Shadow
    private @Nullable Vector3d centerOfMass;
    @Shadow
    @Final
    private Matrix3d inertiaTensor;

    @Unique
    private final Map<ItemEntity, Vec3> aerospace$ingots = new LinkedHashMap<>();

    @Override
    public void aerospace$track(ItemEntity item) {
        // 实体每刻移动一次，物理子步之间用船内位置，避免转弯时重心在甲板上滑动。
        this.aerospace$ingots.put(item, this.subLevel.logicalPose().transformPositionInverse(item.getBoundingBox().getCenter()));
    }

    @Inject(method = "update", at = @At(value = "FIELD", target = "Ldev/ryanhcode/sable/api/physics/mass/MergedMassTracker;inverseMass:D"))
    private void aerospace$loadNeutronium(float partialTick, CallbackInfo ci) {
        Vector3d center = this.centerOfMass;
        if (center == null || this.aerospace$ingots.isEmpty()) {
            return;
        }
        double unit = PhysicsBlockPropertyHelper.getMass(this.subLevel.getLevel(), BlockPos.ZERO, Blocks.BEDROCK.defaultBlockState());
        var entries = this.aerospace$ingots.entrySet().iterator();
        while (entries.hasNext()) {
            var entry = entries.next();
            ItemEntity item = entry.getKey();
            if (NeutroniumLoad.support(item) != this.subLevel) {
                entries.remove();
                continue;
            }
            double load = unit * item.getItem().getCount();
            Vec3 point = entry.getValue();
            Vector3d offset = new Vector3d(point.x, point.y, point.z).sub(center);
            // 用平行轴定理合并点质量。两部分移到新质心所需的惯量系数等于约化质量。
            double fraction = load / (this.mass + load);
            SableMathUtils.fmaInertiaTensor(offset, this.mass * fraction, this.inertiaTensor);
            center.fma(fraction, offset);
            this.mass += load;
        }
    }
}
