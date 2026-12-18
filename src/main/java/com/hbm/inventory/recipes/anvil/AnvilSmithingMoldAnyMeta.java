package com.hbm.inventory.recipes.anvil;

import com.hbm.inventory.RecipesCommon.ComparableStack;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** Imprints a mold from a single item of any metadata, for parts that store their material as metadata */
public class AnvilSmithingMoldAnyMeta extends AnvilSmithingMold {

	private final Item shape;

	public AnvilSmithingMoldAnyMeta(int meta, ItemStack demo) {
		super(meta, new ComparableStack(demo), null);
		this.shape = demo.getItem();
	}

	@Override
	public boolean matches(ItemStack left, ItemStack right) {
		return doesStackMatch(right, this.right) && left != null && left.getItem() == shape && left.stackSize == 1;
	}
}
