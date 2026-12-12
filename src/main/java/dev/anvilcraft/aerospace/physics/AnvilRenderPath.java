package dev.anvilcraft.aerospace.physics;

import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 保存两个客户端游戏刻之间收到的环道位置和偏转点，供渲染帧沿实际路径插值。
 */
public final class AnvilRenderPath {
    private final SubLevel ship;
    private List<Vec3> pending = new ArrayList<>();
    private List<Vec3> path = new ArrayList<>();
    private Vec3 latest;
    private @Nullable BlockPos turn;
    private double length;

    public AnvilRenderPath(SubLevel ship, Vec3 position, @Nullable BlockPos turn) {
        this.ship = ship;
        this.latest = position;
        this.turn = turn;
        this.pending.add(position);
        this.path.add(position);
    }

    public boolean belongsTo(SubLevel ship) {
        return this.ship == ship;
    }

    public void receive(Vec3 position, @Nullable BlockPos turn, double halfHeight) {
        if (turn != null && !Objects.equals(this.turn, turn)) {
            this.pending.add(turn.getCenter().subtract(0, halfHeight, 0));
        }
        if (!this.latest.equals(position) || !Objects.equals(this.turn, turn)) {
            this.pending.add(position);
        }
        this.latest = position;
        this.turn = turn;
    }

    public void tick() {
        List<Vec3> previous = this.path;
        this.path = this.pending;
        this.pending = previous;
        this.pending.clear();
        this.pending.add(this.latest);
        this.length = 0;
        for (int i = 1; i < this.path.size(); i++) {
            this.length += this.path.get(i - 1).distanceTo(this.path.get(i));
        }
    }

    public Vec3 position(float partialTick) {
        double remaining = this.length * partialTick;
        Vec3 from = this.path.getFirst();
        for (int i = 1; i < this.path.size(); i++) {
            Vec3 to = this.path.get(i);
            double distance = from.distanceTo(to);
            if (distance > 0 && remaining < distance) {
                return from.lerp(to, remaining / distance);
            }
            remaining -= distance;
            from = to;
        }
        return from;
    }
}
