package dev.anvilcraft.aerospace.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.ClientSubLevelAccess;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

/** 将世界渲染阶段的相机和局部顶点换到同一帧，保留结构平移的双精度。 */
public final class ShipRender {
    private ShipRender() {
    }

    public static @Nullable Pose3dc pose(Level level, Vec3 position) {
        SubLevel ship = Sable.HELPER.getContaining(level, position);
        if (ship instanceof ClientSubLevelAccess client) {
            Minecraft minecraft = Minecraft.getInstance();
            return client.renderPose(minecraft.getTimer().getGameTimeDeltaPartialTick(minecraft.isPaused()));
        }
        return ship == null ? null : ship.logicalPose();
    }

    public static Vec3 world(Level level, Vec3 point) {
        Pose3dc frame = pose(level, point);
        return frame == null ? point : frame.transformPosition(point);
    }

    public static void rotate(PoseStack poses, Pose3dc frame) {
        poses.mulPose(new Quaternionf(frame.orientation()));
        var scale = frame.scale();
        poses.scale((float) scale.x(), (float) scale.y(), (float) scale.z());
    }

    public static void translate(PoseStack poses, double x, double y, double z) {
        Minecraft client = Minecraft.getInstance();
        Vec3 camera = client.gameRenderer.getMainCamera().getPosition();
        Vec3 position = camera.add(x, y, z);
        Pose3dc frame = client.level == null ? null : pose(client.level, position);
        if (frame == null) {
            poses.translate(x, y, z);
        } else {
            Vec3 offset = frame.transformPosition(position).subtract(camera);
            poses.translate(offset.x, offset.y, offset.z);
            rotate(poses, frame);
        }
    }
}
