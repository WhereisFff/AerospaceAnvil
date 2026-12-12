package dev.anvilcraft.aerospace.compat;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/** 持久化目标结构的标识，避免拆船后复用的存储位置被识别为原来的方块。 */
public record ShipAnchor(String dimension, UUID id) {
    private static final String KEY = "aerospace_anvil:target";

    public static @Nullable ShipAnchor at(Level level, BlockPos pos) {
        SubLevel ship = Sable.HELPER.getContaining(level, pos);
        return ship == null ? null : new ShipAnchor(level.dimension().location().toString(), ship.getUniqueId());
    }

    public boolean matches(Level level, BlockPos pos) {
        SubLevel ship = Sable.HELPER.getContaining(level, pos);
        return ship != null && !ship.isRemoved() && this.dimension.equals(level.dimension().location().toString())
            && this.id.equals(ship.getUniqueId());
    }

    public static void save(CompoundTag tag, @Nullable ShipAnchor anchor) {
        if (anchor == null) {
            tag.remove(KEY);
            return;
        }
        CompoundTag target = new CompoundTag();
        target.putString("dimension", anchor.dimension);
        target.putUUID("ship", anchor.id);
        tag.put(KEY, target);
    }

    public static @Nullable ShipAnchor load(CompoundTag tag) {
        CompoundTag target = tag.getCompound(KEY);
        return target.hasUUID("ship") ? new ShipAnchor(target.getString("dimension"), target.getUUID("ship")) : null;
    }
}
