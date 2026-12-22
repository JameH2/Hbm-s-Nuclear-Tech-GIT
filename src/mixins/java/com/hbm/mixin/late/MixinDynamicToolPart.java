package com.hbm.mixin.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.handler.tinkers.TinkersNames;

import net.minecraft.item.ItemStack;
import tconstruct.library.tools.DynamicToolPart;

@Mixin(DynamicToolPart.class)
public abstract class MixinDynamicToolPart {

	@Inject(method = "getItemStackDisplayName", at = @At("RETURN"), cancellable = true)
	private void hbm$garbleDNT(ItemStack stack, CallbackInfoReturnable<String> cir) {
		cir.setReturnValue(TinkersNames.partName(stack, cir.getReturnValue()));
	}
}
