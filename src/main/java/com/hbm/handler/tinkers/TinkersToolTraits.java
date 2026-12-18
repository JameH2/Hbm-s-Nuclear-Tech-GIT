package com.hbm.handler.tinkers;

import java.util.ArrayList;
import java.util.List;

import com.hbm.config.TinkersConfig;
import com.hbm.handler.tinkers.TinkersMaterials.Trait;
import com.hbm.handler.tinkers.TinkersModifiers.WeaponMod;
import com.hbm.hazard.HazardEntry;
import com.hbm.inventory.material.NTMMaterial;
import com.hbm.util.ContaminationUtil;
import com.hbm.util.ContaminationUtil.ContaminationType;
import com.hbm.util.ContaminationUtil.HazardType;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.world.World;
import tconstruct.library.ActiveToolMod;
import tconstruct.library.tools.AbilityHelper;
import tconstruct.library.tools.ToolCore;

/** What NTM metals do when a Tinkers tool is made out of them */
public class TinkersToolTraits extends ActiveToolMod {

	private static final String[] PARTS = new String[] {"Head", "Handle", "Accessory", "Extra"};

	public static List<NTMMaterial> getMaterials(ItemStack stack) {
		List<NTMMaterial> mats = new ArrayList<>();
		if(stack == null || !stack.hasTagCompound()) return mats;
		NBTTagCompound tags = stack.getTagCompound().getCompoundTag("InfiTool");

		for(String part : PARTS) {
			if(!tags.hasKey(part)) continue;
			NTMMaterial mat = TinkersMaterials.matByTicId.get(tags.getInteger(part));
			if(mat != null) mats.add(mat);
		}

		return mats;
	}

	public static int countTrait(ItemStack stack, Trait trait) {
		if(!TinkersConfig.materialTraits || stack == null || !stack.hasTagCompound()) return 0;
		NBTTagCompound tags = stack.getTagCompound().getCompoundTag("InfiTool");
		int count = 0;

		for(String part : PARTS) {
			if(tags.hasKey(part) && TinkersMaterials.getTrait(tags.getInteger(part)) == trait) count++;
		}

		return count;
	}

	@Override
	public void updateTool(ToolCore tool, ItemStack stack, World world, Entity entity) {
		if(world.isRemote || !TinkersConfig.materialTraits || !(entity instanceof EntityLivingBase)) return;
		EntityLivingBase living = (EntityLivingBase) entity;

		// a schrabidium pickaxe is exactly as healthy to carry around as the ingots it was made from
		for(NTMMaterial mat : getMaterials(stack)) {
			for(HazardEntry hazard : TinkersBridge.getIngotHazards(mat)) hazard.applyHazard(stack, living);
		}

		int forging = countTrait(stack, Trait.SELF_FORGING);
		if(forging > 0 && world.getTotalWorldTime() % 80 == 0) {
			NBTTagCompound tags = stack.getTagCompound().getCompoundTag("InfiTool");
			if(tags.getInteger("Damage") > 0 && !tags.getBoolean("Broken")) {
				AbilityHelper.healTool(stack, forging, living, true);
			}
		}
	}

	@Override
	public boolean damageTool(ItemStack stack, int damage, EntityLivingBase entity) {
		if(damage <= 0) return false;
		int sturdy = countTrait(stack, Trait.STURDY);
		if(sturdy <= 0) return false;
		return random().nextFloat() < Math.min(0.75F, 0.25F * sturdy);
	}

	@Override
	public int attackDamage(int modDamage, int currentDamage, ToolCore tool, NBTTagCompound tags, NBTTagCompound toolTags, ItemStack stack, EntityLivingBase player, Entity entity) {
		return modDamage + countTrait(stack, Trait.BALLISTIC) * 2;
	}

	/** On-hit effects, called from {@link TinkersEvents} once the hit actually went through. The stack is the melee tool or the ammo that hit. */
	public static void onHit(ItemStack stack, EntityLivingBase attacker, EntityLivingBase victim) {

		int crushing = countTrait(stack, Trait.CRUSHING);
		if(crushing > 0) {
			victim.addPotionEffect(new PotionEffect(Potion.moveSlowdown.id, 40 * crushing, crushing));
			victim.addPotionEffect(new PotionEffect(Potion.weakness.id, 40 * crushing, crushing - 1));
		}

		int radioactive = countTrait(stack, Trait.RADIOACTIVE);
		if(radioactive > 0) {
			ContaminationUtil.contaminate(victim, HazardType.RADIATION, ContaminationType.CREATIVE, 15F * radioactive);
		}

		if(attacker instanceof EntityPlayer) {
			for(WeaponMod mod : WeaponMod.values()) {
				int level = TinkersModifiers.getWeaponLevel(stack, mod);
				if(level >= 0) mod.ability.onHit(level, victim.worldObj, (EntityPlayer) attacker, victim, stack.getItem());
			}
		}
	}

	@Override
	public float knockback(float modKnockback, float currentKnockback, ToolCore tool, NBTTagCompound tags, NBTTagCompound toolTags, ItemStack stack, EntityLivingBase player, Entity entity) {
		return modKnockback + countTrait(stack, Trait.DENSE) * 0.4F;
	}

	private static java.util.Random random() {
		return tconstruct.library.modifier.ItemModifier.random;
	}
}
