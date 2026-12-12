package dev.anvilcraft.aerospace.mixin.client;

import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.List;

// Veil 给 ShaderInstance 加入动态缓冲区编译方法，调用点注入优先级必须高于该方法的声明方。
@Mixin(value = ShaderInstance.class, remap = false, priority = 1600)
abstract class MunShaderMixin {
    @ModifyArg(method = "veil$applyCompile", at = @At(value = "INVOKE", ordinal = 1,
        target = "Lcom/mojang/blaze3d/platform/GlStateManager;glShaderSource(ILjava/util/List;)V"), index = 1)
    private List<String> aerospace$restoreConditions(List<String> source) {
        String name = ((ShaderInstance) (Object) this).getName();
        if (!name.equals("anvilcraft:mun/mun_entity") && !name.equals("anvilcraft:mun/mun_terrain")) {
            return source;
        }
        // Veil 重写片段程序时会把比较运算移进三元表达式的最后一个分支，使两个分支分别返回浮点和布尔值。
        return source.stream().map(part -> part
            .replace("ShadowCount > 2 ? groundDistance : distance >= radius", "(ShadowCount > 2 ? groundDistance : distance) >= radius")
            .replace("OverlayMode == 0 ? alpha : texel.a < AlphaCutoff", "(OverlayMode == 0 ? alpha : texel.a) < AlphaCutoff"))
            .toList();
    }
}
