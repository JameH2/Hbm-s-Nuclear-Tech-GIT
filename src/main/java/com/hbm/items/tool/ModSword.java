package com.hbm.items.tool;

import java.util.List;

import com.hbm.items.ModItems;
import com.hbm.items.special.ItemAutogen;
import com.hbm.util.i18n.I18nUtil;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;

public class ModSword extends ItemSword {

	public ModSword(ToolMaterial mat) {
		super(mat);
	}

	@Override
	public void addInformation(ItemStack itemstack, EntityPlayer player, List list, boolean bool) {
		if(this == ModItems.pipe_lead)
			list.add(I18nUtil.resolveKey("item.pipe_lead.motto"));

		if(this == ModItems.reer_graar) {
			for(String line : I18nUtil.resolveKeyArray("item.reer_graar.desc")) {
				list.add(line);
			}
		}
	}

	@Override
	public boolean onEntityItemUpdate(EntityItem entityItem) {
		if(this == ModItems.pipe_lead) {
			ItemAutogen.handlePipeDrop(entityItem, false);
		}
		return false;
	}
}
