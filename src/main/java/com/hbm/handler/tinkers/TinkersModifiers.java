package com.hbm.handler.tinkers;

import com.hbm.config.TinkersConfig;
import com.hbm.config.ToolConfig;
import com.hbm.handler.ability.IWeaponAbility;
import com.hbm.items.ModItems;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import tconstruct.items.tools.BowBase;
import tconstruct.library.crafting.ModifyBuilder;
import tconstruct.library.modifier.ItemModifier;
import tconstruct.library.weaponry.ProjectileWeapon;

/**
 * NTM items put into a Tinkers tool forge give the tool NTM's abilities.
 * Machine upgrades give harvest abilities, one per tool like NTM's own tools, and only on tools of the mining level NTM's tools with that ability have.
 * Polonium and white phosphorus give weapon abilities that stack up to NTM's highest level.
 */
public class TinkersModifiers {

	public static final String TAG = "NTMHarvest";

	public static enum HarvestAbility {
		// NTM: schrabidium and CMB tools
		SMELTER("smelter", EnumChatFormatting.GOLD, 6, 3),
		// NTM: bismuth tools
		SHREDDER("shredder", EnumChatFormatting.GRAY, 3, 4),
		// NTM: chlorophyte tools
		MERCURY("mercury", EnumChatFormatting.RED, 1, 4),
		CENTRIFUGE("centrifuge", EnumChatFormatting.AQUA, 2, 5),
		// NTM: mese tools
		CRYSTALLIZER("crystallizer", EnumChatFormatting.GREEN, 0, 6);

		public final String id;
		public final EnumChatFormatting color;
		public final int effect;
		/** Tinkers mining level of the tool head, 3 obsidian, 4 cobalt, 5 manyullyn, 6 schrabidium */
		public final int minLevel;

		private HarvestAbility(String id, EnumChatFormatting color, int effect, int minLevel) {
			this.id = id;
			this.color = color;
			this.effect = effect;
			this.minLevel = minLevel;
		}

		public String getName() {
			return StatCollector.translateToLocal("tool.ability." + id);
		}

		public Item getItem() {
			switch(this) {
			case SMELTER: return ModItems.upgrade_smelter;
			case SHREDDER: return ModItems.upgrade_shredder;
			case CENTRIFUGE: return ModItems.upgrade_centrifuge;
			case CRYSTALLIZER: return ModItems.upgrade_crystallizer;
			default: return ModItems.ingot_mercury;
			}
		}

		public int getMinLevel() {
			return TinkersConfig.modifierTiers ? minLevel : 0;
		}

		/** Same server switches as NTM's own tools */
		public boolean isAllowed() {
			if(!TinkersConfig.harvestModifiers) return false;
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

	public static enum WeaponMod {
		// 15 and 50 RAD per hit, NTM's third level of 500 is reserved for its own endgame weapons
		RADIATION("NTMRadiation", IWeaponAbility.RADIATION, EnumChatFormatting.GREEN, 4, 2),
		// 60 and 90 seconds of burning phosphorus
		PHOSPHORUS("NTMPhosphorus", IWeaponAbility.PHOSPHORUS, EnumChatFormatting.YELLOW, 7, 2);

		public final String tag;
		public final IWeaponAbility ability;
		public final EnumChatFormatting color;
		public final int effect;
		public final int maxLevel;

		private WeaponMod(String tag, IWeaponAbility ability, EnumChatFormatting color, int effect, int maxLevel) {
			this.tag = tag;
			this.ability = ability;
			this.color = color;
			this.effect = effect;
			this.maxLevel = maxLevel;
		}

		public String getName() {
			return StatCollector.translateToLocal(ability.getName());
		}

		public Item getItem() {
			return this == RADIATION ? ModItems.ingot_polonium : ModItems.ingot_phosphorus;
		}
	}

	public static void register() {
		for(HarvestAbility ability : HarvestAbility.values()) ModifyBuilder.registerModifier(new ModNTMHarvest(ability));
		for(WeaponMod mod : WeaponMod.values()) ModifyBuilder.registerModifier(new ModNTMWeapon(mod));
	}

	public static HarvestAbility getAbility(ItemStack tool) {
		if(!TinkersConfig.harvestModifiers || tool == null || !tool.hasTagCompound()) return null;
		NBTTagCompound tags = tool.getTagCompound().getCompoundTag("InfiTool");
		if(!tags.hasKey(TAG)) return null;
		return HarvestAbility.byId(tags.getString(TAG));
	}

	/** -1 if the weapon doesn't have it */
	public static int getWeaponLevel(ItemStack tool, WeaponMod mod) {
		if(!TinkersConfig.weaponModifiers || tool == null || !tool.hasTagCompound()) return -1;
		NBTTagCompound tags = tool.getTagCompound().getCompoundTag("InfiTool");
		if(!tags.hasKey(mod.tag)) return -1;
		return Math.min(tags.getInteger(mod.tag), mod.maxLevel) - 1;
	}

	public static class ModNTMHarvest extends ItemModifier {

		public final HarvestAbility ability;

		public ModNTMHarvest(HarvestAbility ability) {
			super(new ItemStack[] {new ItemStack(ability.getItem())}, ability.effect, TAG + "." + ability.id);
			this.ability = ability;
		}

		@Override
		protected boolean canModify(ItemStack tool, ItemStack[] input) {
			NBTTagCompound tags = tool.getTagCompound().getCompoundTag(getTagName(tool));
			return ability.isAllowed() && tags.getInteger("Modifiers") > 0 && !tags.hasKey(TAG) && tags.getInteger("HarvestLevel") >= ability.getMinLevel();
		}

		@Override
		public void modify(ItemStack[] input, ItemStack tool) {
			NBTTagCompound tags = tool.getTagCompound().getCompoundTag(getTagName(tool));
			tags.setString(TAG, ability.id);
			tags.setInteger("Modifiers", tags.getInteger("Modifiers") - 1);
			addToolTip(tool, ability.color + ability.getName(), ability.color + ability.getName());
		}
	}

	public static class ModNTMWeapon extends ItemModifier {

		public final WeaponMod mod;

		public ModNTMWeapon(WeaponMod mod) {
			super(new ItemStack[] {new ItemStack(mod.getItem())}, mod.effect, mod.tag);
			this.mod = mod;
		}

		@Override
		protected boolean canModify(ItemStack tool, ItemStack[] input) {
			// bows and crossbows don't pass their modifiers on to what they fire, the arrows and bolts take these themselves
			if(tool.getItem() instanceof ProjectileWeapon || tool.getItem() instanceof BowBase) return false;
			NBTTagCompound tags = tool.getTagCompound().getCompoundTag(getTagName(tool));
			return TinkersConfig.weaponModifiers && tags.getInteger("Modifiers") > 0 && tags.getInteger(mod.tag) < mod.maxLevel;
		}

		@Override
		public void modify(ItemStack[] input, ItemStack tool) {
			NBTTagCompound tags = tool.getTagCompound().getCompoundTag(getTagName(tool));
			tags.setInteger(mod.tag, tags.getInteger(mod.tag) + 1);
			tags.setInteger("Modifiers", tags.getInteger("Modifiers") - 1);
			addToolTip(tool, mod.color + mod.getName(), mod.color + mod.getName());
		}
	}
}
