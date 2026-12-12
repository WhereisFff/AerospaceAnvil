package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.aerospace.compat.ShipCoordinates;
import dev.anvilcraft.aerospace.mixin.accessor.GravityIndexAccess;
import dev.anvilcraft.aerospace.network.GravityShipPacket;
import dev.dubhe.anvilcraft.util.GravityManager;
import dev.dubhe.anvilcraft.util.GravityManager.GravitySource;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;

@Mixin(value = GravityManager.GravitySourceManager.class, remap = false)
abstract class GravityBodiesMixin {
    @WrapOperation(method = "findFirstBodyCollision", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/util/GravityManager$GravityFieldIndex;sourcesAlong("
            + "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Ljava/util/Collection;"))
    private static Collection<GravitySource> aerospace$sweptBox(
        @Coerce Object index, Vec3 start, Vec3 end, Operation<Collection<GravitySource>> original,
        @Local(argsOnly = true) AABB box, @Local(argsOnly = true) Vec3 movement
    ) {
        // 实体的边缘可以先碰到球面。长斜线分段查区块，避免遍历整片对角矩形。
        var fields = (GravityIndexAccess) index;
        if (fields.aerospace$sourcesById().isEmpty()) {
            return List.of();
        }
        int count = Mth.ceil(movement.length() / 16);
        if (count <= 1) {
            return fields.aerospace$sourcesIntersecting(box.expandTowards(movement));
        }
        Vec3 step = movement.scale(1d / count);
        var result = new LinkedHashSet<GravitySource>();
        AABB segment = box.expandTowards(step);
        for (int i = 0; i < count; i++) {
            result.addAll(fields.aerospace$sourcesIntersecting(segment.move(step.scale(i))));
        }
        return result;
    }

    @ModifyArgs(method = "findFirstBodyCollision", at = @At(value = "INVOKE",
        target = "Ldev/dubhe/anvilcraft/util/AabbSphereCollision;findFirst(Lnet/minecraft/world/phys/AABB;"
            + "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;D)Ldev/dubhe/anvilcraft/util/AabbSphereCollision$Hit;"))
    private static void aerospace$localCollision(Args args) {
        // 大坐标下把接触时刻加回世界坐标会损失精度，导致刚求得的交点被球面容差排除。
        AABB box = args.get(0);
        Vec3 center = args.get(2);
        args.set(0, box.move(-center.x, -center.y, -center.z));
        args.set(2, Vec3.ZERO);
    }

    @WrapMethod(method = "wakeAffectedFallingBlocks")
    private static void aerospace$wake(
        Level level, @Nullable GravitySource previous, @Nullable GravitySource current, Operation<Void> original
    ) {
        original.call(level, previous, current);
        if (!(level instanceof ServerLevel)) {
            return;
        }
        if (previous != null && current != null && previous.center().equals(current.center())) {
            aerospace$wakeOtherFrames(level, previous.type().radius() > current.type().radius() ? previous : current, original);
            return;
        }
        if (previous != null) {
            aerospace$wakeOtherFrames(level, previous, original);
        }
        if (current != null) {
            aerospace$wakeOtherFrames(level, current, original);
        }
    }

    @Unique
    private static void aerospace$wakeOtherFrames(Level level, GravitySource source, Operation<Void> original) {
        SubLevel owner = Sable.HELPER.getContaining(level, source.id());
        Vec3 center = ShipCoordinates.world(owner, source.center());
        if (owner != null) {
            original.call(level, null, new GravitySource(BlockPos.containing(center), center, source.type()));
        } else if (Sable.HELPER.isInPlotGrid(level, source.id().getX() >> 4, source.id().getZ() >> 4)) {
            return;
        }
        var area = new BoundingBox3d(new AABB(center, center).inflate(source.type().radius()));
        for (SubLevel ship : Sable.HELPER.getAllIntersecting(level, area)) {
            if (ship != owner && !ship.isRemoved()) {
                Vec3 point = ship.logicalPose().transformPositionInverse(center);
                original.call(level, null, new GravitySource(ship.getPlot().getCenterBlock(), point, source.type()));
            }
        }
    }

    @WrapOperation(method = "wakeAffectedFallingBlocks", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/level/ServerChunkCache;getChunkNow(II)Lnet/minecraft/world/level/chunk/LevelChunk;"))
    private static @Nullable LevelChunk aerospace$ownedChunk(
        ServerChunkCache chunks, int x, int z, Operation<LevelChunk> original, @Local(argsOnly = true) Level level,
        @Local(argsOnly = true, ordinal = 0) @Nullable GravitySource old,
        @Local(argsOnly = true, ordinal = 1) @Nullable GravitySource current
    ) {
        GravitySource field = current == null ? old : current;
        return field != null && ShipCoordinates.sameFrame(level, field.id(), new BlockPos(x << 4, 0, z << 4))
            ? original.call(chunks, x, z) : null;
    }

    @WrapOperation(method = "upsertSource", at = @At(value = "INVOKE",
        target = "Lnet/neoforged/neoforge/network/PacketDistributor;sendToPlayersInDimension(Lnet/minecraft/server/level/ServerLevel;"
            + "Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;"
            + "[Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;)V"))
    private static void aerospace$syncSource(
        ServerLevel level, CustomPacketPayload payload, CustomPacketPayload[] extras, Operation<Void> original
    ) {
        if (GravityShipPacket.attach(level, payload) instanceof GravityShipPacket packet) {
            packet.send(level, extras);
        } else {
            original.call(level, payload, extras);
        }
    }
}
