package dev.anvilcraft.aerospace.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.anvilcraft.aerospace.compat.ShipAnchor;
import dev.dubhe.anvilcraft.block.item.HeliostatsItem;
import dev.ryanhcode.sable.Sable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = HeliostatsItem.class, remap = false)
abstract class HeliostatsItemMixin {
    @WrapMethod(method = "useOn")
    private InteractionResult aerospace$selectTarget(UseOnContext context, Operation<InteractionResult> original) {
        ItemStack stack = context.getItemInHand();
        boolean selected = HeliostatsItem.hasDataStored(stack);
        if (selected && context.getPlayer() != null && !context.getPlayer().isShiftKeyDown()) {
            var anchor = ShipAnchor.load(stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag());
            var target = HeliostatsItem.getData(stack);
            if (anchor == null ? Sable.HELPER.isInPlotGrid(context.getLevel(), target.getX() >> 4, target.getZ() >> 4)
                : !anchor.matches(context.getLevel(), target)) {
                return InteractionResult.FAIL;
            }
        }
        InteractionResult result = original.call(context);
        if (!selected && HeliostatsItem.hasDataStored(stack)) {
            var anchor = ShipAnchor.at(context.getLevel(), HeliostatsItem.getData(stack));
            if (anchor != null) {
                CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> ShipAnchor.save(tag, anchor));
            }
        }
        return result;
    }

    @Inject(method = "deleteData", at = @At("RETURN"))
    private static void aerospace$clearTarget(ItemStack stack, CallbackInfo ci) {
        if (stack.has(DataComponents.CUSTOM_DATA)) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> ShipAnchor.save(tag, null));
        }
    }
}
