package dev.anvilcraft.aerospace.physics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * 巨型铁砧配方依次以工作台中心、输入立方体角点为原点。只转换配方坐标，读写方块时返回普通的船内坐标。
 */
public final class PressGrid extends BlockPos {
    private final BlockPos origin;
    private final Direction down;

    public PressGrid(BlockPos origin, Direction down) {
        super(origin.getX(), origin.getY(), origin.getZ());
        this.origin = origin;
        this.down = down;
    }

    public static BlockPos corner(BlockPos center, BlockPos pos) {
        return center instanceof PressGrid grid ? new PressGrid(pos, grid.down) : pos;
    }

    @Override
    public BlockPos immutable() {
        return this.origin;
    }

    @Override
    public BlockPos offset(int x, int y, int z) {
        return AnvilLanding.offset(this.origin, this.down, x, y, z);
    }

    @Override
    public BlockPos relative(Direction.Axis axis, int steps) {
        return axis == Direction.Axis.Y ? this.offset(0, steps, 0) : super.relative(axis, steps);
    }

    @Override
    public BlockPos below() {
        return this.origin.relative(this.down);
    }

    public BlockPos lowerCorner(int size) {
        int span = size - 1;
        BlockPos end = this.offset(span, span, span);
        return new BlockPos(Math.min(this.getX(), end.getX()), Math.min(this.getY(), end.getY()), Math.min(this.getZ(), end.getZ()));
    }

    public BlockPos inputCell(int size, int x, int y, int z) {
        int mid = size / 2;
        Direction inverse = this.down.getAxis() == Direction.Axis.Y ? this.down : this.down.getOpposite();
        return AnvilLanding.offset(new BlockPos(mid, mid, mid), inverse, x - mid, y - mid, z - mid);
    }
}
