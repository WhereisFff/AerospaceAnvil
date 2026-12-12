package dev.anvilcraft.aerospace.physics;

import dev.anvilcraft.aerospace.AerospaceAnvil;
import dev.anvilcraft.aerospace.mixin.accessor.GravityFieldsAccess;
import dev.anvilcraft.aerospace.mixin.accessor.GravityIndexAccess;
import dev.anvilcraft.aerospace.mixin.accessor.GravitySourceAccess;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePrePhysicsTickEvent;
import dev.ryanhcode.sable.physics.config.dimension_physics.DimensionPhysics;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * 在结构质心采样铁砧工艺的局部引力，并按 Sable 物理子步施加冲量。
 */
@EventBusSubscriber(modid = AerospaceAnvil.MOD_ID)
public final class StructureGravity {
    private StructureGravity() {
    }

    @SubscribeEvent
    public static void onPhysicsTick(ForgeSablePrePhysicsTickEvent event) {
        SubLevelPhysicsSystem system = event.getPhysicsSystem();
        ServerLevel level = system.getLevel();
        var container = SubLevelContainer.getContainer(level);
        if (container == null) {
            return;
        }
        if (!(GravityFieldsAccess.aerospace$fields().get(level) instanceof GravityIndexAccess fields)
            || fields.aerospace$sourcesById().isEmpty()) {
            return;
        }
        // 局部引力沿用 Sable 的基准强度，零重力维度中的天体仍可产生引力。
        double referenceGravity = DimensionPhysics.DEFAULT_GRAVITY.length();
        for (ServerSubLevel target : container.getAllSubLevels()) {
            double mass = target.getMassTracker().getMass();
            Vector3dc localCenter = target.getMassTracker().getCenterOfMass();
            if (target.isRemoved() || mass <= 0 || localCenter == null) {
                continue;
            }
            Vec3 position = target.logicalPose().transformPosition(new Vec3(localCenter.x(), localCenter.y(), localCenter.z()));
            Vec3 acceleration = Vec3.ZERO;
            for (var source : fields.aerospace$sourcesAt(position)) {
                if (Sable.HELPER.getContaining(level, source.id()) != target) {
                    acceleration = acceleration.add(GravitySourceAccess.aerospace$calculate(source, position, referenceGravity));
                }
            }
            if (acceleration.lengthSqr() == 0) {
                continue;
            }
            // 原生管线已经施加维度重力，此处只加入局部引力；刚体接口接收局部坐标冲量。
            Vector3d impulse = new Vector3d(acceleration.x, acceleration.y, acceleration.z).mul(mass * event.getTimeStep());
            target.logicalPose().orientation().transformInverse(impulse);
            system.getPhysicsHandle(target).applyLinearImpulse(impulse);
        }
    }
}
