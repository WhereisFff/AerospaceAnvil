package dev.anvilcraft.aerospace.mixin.accessor;

import dev.dubhe.anvilcraft.util.GravityManager;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/** 通过铁砧工艺的维度索引识别引力源所属世界，避免客户端与集成服务端共用状态。 */
@Mixin(value = GravityManager.class, remap = false)
public interface GravityFieldsAccess {
    @Accessor("GRAVITY_FIELDS")
    static Map<Level, ?> aerospace$fields() {
        throw new AssertionError("引力场索引访问器未应用");
    }
}
