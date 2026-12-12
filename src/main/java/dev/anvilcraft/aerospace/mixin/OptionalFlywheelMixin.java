package dev.anvilcraft.aerospace.mixin;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.llamalad7.mixinextras.sugar.Local;
import dev.ryanhcode.sable.physics.config.block_properties.PhysicsBlockPropertiesDefinitionLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.LinkedHashMap;
import java.util.Map;

@Mixin(value = PhysicsBlockPropertiesDefinitionLoader.class, remap = false)
abstract class OptionalFlywheelMixin {
    @ModifyVariable(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;"
        + "Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("HEAD"), argsOnly = true)
    private Map<ResourceLocation, JsonElement> aerospace$optionalFlywheel(
        Map<ResourceLocation, JsonElement> definitions, @Local(argsOnly = true) ResourceManager resources
    ) {
        // Sable 将机械动力声明为可选依赖，内置的飞轮质量与转动惯量也只在安装该方块时注册。
        var id = ResourceLocation.fromNamespaceAndPath("sable", "flywheel");
        if (ModList.get().isLoaded("create") || BuiltInRegistries.BLOCK.containsKey(ResourceLocation.parse("create:flywheel"))
            || !definitions.containsKey(id)) {
            return definitions;
        }
        var file = id.withPath("physics_block_properties/flywheel.json");
        String pack = resources.getResource(file).map(resource -> resource.sourcePackId()).orElse("");
        if (!pack.equals("mod/sable") && !pack.equals("mod_data")) {
            return definitions;
        }
        JsonElement entry = definitions.get(id);
        if (!entry.isJsonObject() || !(entry.getAsJsonObject().get("selector") instanceof JsonPrimitive selector)
            || !"create:flywheel".equals(selector.getAsString())) {
            return definitions;
        }
        Map<ResourceLocation, JsonElement> active = new LinkedHashMap<>(definitions);
        active.remove(id);
        return active;
    }
}
