package com.hbm.handler.tinkers;

import com.hbm.config.ToolConfig;
import com.hbm.items.ModItems;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import tconstruct.library.crafting.ModifyBuilder;
import tconstruct.library.modifier.ItemModifier;

/**
 * NTM machine upgrades put into a Tinkers tool forge give the tool the matching NTM harvest ability.
 * A tool holds one harvest ability at a time, like NTM's own tools.
 */
public class TinkersModifiers {

	public static final String TAG = "NTMHarvest";

	public static enum HarvestAbility {
		SMELTER("smelter", EnumChatFormatting.GOLD, 6),
		SHREDDER("shredder", EnumChatFormatting.GRAY, 3),
		CENTRIFUGE("centrifuge", EnumChatFormatting.AQUA, 2),
		CRYSTALLIZER("crystallizer", EnumChatFormatting.GREEN, 0),
		MERCURY("mercury", EnumChatFormatting.RED, 1);

		public final String id;
		public final EnumChatFormatting color;
		public final int effect;

		private HarvestAbility(String id, EnumChatFormatting color, int effect) {
			this.id = id;
			this.color = color;
			this.effect = effect;
		}

		public String getName() {
			return StatCollector.translateToLocal("tool.ability." + id);
		}

		/** Same server switches as NTM's own tools */
		public boolean isAllowed() {
			switch(this) {
			case SMELTER: return ToolConfig.abilityFurnace;
			case SHREDDER: return ToolConfig.abilityShredder;
			case CENTRIFUGE: return ToolConfig.abilityCentrifuge;
			case CRYSTALLIZER: return ToolConfig.abilityCrystallizer;
			case MERCURY: return ToolConfig.abilityMercury;
			default: return false;
			}
		}

		public static HarvestAbility byId(String id) {
			for(HarvestAbility ability : values()) if(ability.id.equals(id)) return ability;
			return null;
		}
	}

	public static void register() {
		ModifyBuilder.registerModifier(new ModNTMHarvest(HarvestAbility.SMELTER, ModItems.upgrade_smelter));
		ModifyBuilder.registerModifier(new ModNTMHarvest(HarvestAbility.SHREDDER, ModItems.upgrade_shredder));
		ModifyBuilder.registerModifier(new ModNTMHarvest(HarvestAbility.CENTRIFUGE, ModItems.upgrade_centrifuge));
		ModifyBuilder.registerModifier(new ModNTMHarvest(HarvestAbility.CRYSTALLIZER, ModItems.upgrade_crystallizer));
		ModifyBuilder.registerModifier(new ModNTMHarvest(HarvestAbility.MERCURY, ModItems.ingot_mercury));
	}

	public static HarvestAbility getAbility(ItemStack tool) {
		if(tool == null || !tool.hasTagCompound()) return null;
		NBTTagCompound tags = tool.getTagCompound().getCompoundTag("InfiTool");
		if(!tags.hasKey(TAG)) return null;
		return HarvestAbility.byId(tags.getString(TAG));
	}

	public static class ModNTMHarvest extends ItemModifier {

		public final HarvestAbility ability;

		public ModNTMHarvest(HarvestAbility ability, Item item) {
			super(new ItemStack[] {new ItemStack(item)}, ability.effect, TAG + "." + ability.id);
			this.ability = ability;
		}

		@Override
		protected boolean canModify(ItemStack tool, ItemStack[] input) {
			NBTTagCompound tags = tool.getTagCompound().getCompoundTag(getTagName(tool));
			return ability.isAllowed() && tags.getInteger("Modifiers") > 0 && !tags.hasKey(TAG);
		}

		@Override
		public void modify(ItemStack[] input, ItemStack tool) {
			NBTTagCompound tags = tool.getTagCompound().getCompoundTag(getTagName(tool));
			tags.setString(TAG, ability.id);
			tags.setInteger("Modifiers", tags.getInteger("Modifiers") - 1);
			addToolTip(tool, ability.color + ability.getName(), ability.color + ability.getName());
		}
	}
}
