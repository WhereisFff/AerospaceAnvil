package dev.anvilcraft.aerospace.physics;

import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.world.entity.item.ItemEntity;
import org.jspecify.annotations.Nullable;

/** 只在甲板实际承托掉落物时计入载荷，避免按每艘船的包围盒搜索实体。 */
public interface NeutroniumLoad {
    void aerospace$track(ItemEntity item);

    static @Nullable ServerSubLevel support(ItemEntity item) {
        if (!item.isAlive() || !item.onGround() || item.isPassenger() || item.level().isClientSide) {
            return null;
        }
        var stack = item.getItem();
        if (!stack.is(ModItems.STABLE_NEUTRONIUM_INGOT) && !stack.is(ModItems.CHARGED_NEUTRONIUM_INGOT)) {
            return null;
        }
        return Sable.HELPER.getTrackingSubLevel(item) instanceof ServerSubLevel ship && !ship.isRemoved() ? ship : null;
    }
}
