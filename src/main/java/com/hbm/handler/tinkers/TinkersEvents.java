package com.hbm.handler.tinkers;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.hbm.config.ToolConfig;
import com.hbm.handler.tinkers.TinkersMaterials.Trait;
import com.hbm.handler.tinkers.TinkersModifiers.HarvestAbility;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.recipes.CentrifugeRecipes;
import com.hbm.inventory.recipes.CrystallizerRecipes;
import com.hbm.inventory.recipes.CrystallizerRecipes.CrystallizerRecipe;
import com.hbm.inventory.recipes.ShredderRecipes;
import com.hbm.items.ModItems;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.BreakSpeed;
import net.minecraftforge.event.world.BlockEvent.HarvestDropsEvent;
import tconstruct.library.entity.ProjectileBase;
import tconstruct.library.tools.ToolCore;

public class TinkersEvents {

	@SubscribeEvent(priority = EventPriority.LOW)
	public void onHarvestDrops(HarvestDropsEvent event) {
		EntityPlayer player = event.harvester;
		if(player == null || event.world.isRemote) return;

		ItemStack held = player.getHeldItem();
		if(held == null || !(held.getItem() instanceof ToolCore)) return;

		HarvestAbility ability = TinkersModifiers.getAbility(held);
		if(ability != null && !event.isSilkTouching) {
			List<ItemStack> result = applyAbility(ability, event.block, event.blockMetadata, event.drops);
			if(result != null) {
				event.drops.clear();
				event.drops.addAll(result);
				event.dropChance = 1F;
			}
		}

		if(TinkersToolTraits.countTrait(held, Trait.MAGNETIC) > 0) {
			Iterator<ItemStack> it = event.drops.iterator();
			while(it.hasNext()) {
				ItemStack drop = it.next();
				if(drop == null || player.inventory.addItemStackToInventory(drop)) it.remove();
			}
			player.inventoryContainer.detectAndSendChanges();
		}
	}

	/** null means the ability doesn't apply and the drops stay as they are */
	private static List<ItemStack> applyAbility(HarvestAbility ability, Block block, int meta, List<ItemStack> drops) {
		if(block == Blocks.lit_redstone_ore) block = Blocks.redstone_ore;
		ItemStack blockStack = new ItemStack(block, 1, meta);
		List<ItemStack> out = new ArrayList<>();

		switch(ability) {
		case SMELTER: {
			if(!ToolConfig.abilityFurnace) return null;
			boolean smelted = false;
			for(ItemStack drop : drops) {
				if(drop == null) continue;
				ItemStack result = FurnaceRecipes.smelting().getSmeltingResult(drop);
				if(result != null) {
					result = result.copy();
					result.stackSize *= drop.stackSize;
					out.add(result);
					smelted = true;
				} else {
					out.add(drop);
				}
			}
			return smelted ? out : null;
		}
		case SHREDDER: {
			if(!ToolConfig.abilityShredder || blockStack.getItem() == null) return null;
			ItemStack result = ShredderRecipes.getShredderResult(blockStack);
			if(result == null || result.getItem() == ModItems.scrap) return null;
			out.add(result.copy());
			return out;
		}
		case CENTRIFUGE: {
			if(!ToolConfig.abilityCentrifuge || blockStack.getItem() == null) return null;
			ItemStack[] result = CentrifugeRecipes.getOutput(blockStack);
			if(result == null) return null;
			for(ItemStack stack : result) if(stack != null) out.add(stack.copy());
			return out;
		}
		case CRYSTALLIZER: {
			if(!ToolConfig.abilityCrystallizer || blockStack.getItem() == null) return null;
			CrystallizerRecipe result = CrystallizerRecipes.getOutput(blockStack, Fluids.PEROXIDE);
			if(result == null) return null;
			out.add(result.output.copy());
			return out;
		}
		case MERCURY: {
			if(!ToolConfig.abilityMercury) return null;
			int mercury = 0;
			if(block == Blocks.redstone_ore) mercury = 4 + (int) (Math.random() * 5);
			if(block == Blocks.redstone_block) mercury = 8 + (int) (Math.random() * 7);
			if(mercury <= 0) return null;
			out.add(new ItemStack(ModItems.ingot_mercury, mercury));
			return out;
		}
		}

		return null;
	}

	/** LivingHurtEvent only fires once the victim accepted the hit (no invulnerability frames, not cancelled), unlike Tinkers' attackDamage hook */
	@SubscribeEvent(priority = EventPriority.LOWEST)
	public void onLivingHurt(LivingHurtEvent event) {
		EntityLivingBase victim = event.entityLiving;
		if(victim.worldObj.isRemote || !(event.source.getEntity() instanceof EntityLivingBase)) return;
		EntityLivingBase attacker = (EntityLivingBase) event.source.getEntity();
		Entity direct = event.source.getSourceOfDamage();

		ItemStack stack = null;
		if(direct instanceof ProjectileBase) {
			stack = ((ProjectileBase) direct).returnStack;
		} else if(direct == attacker) {
			stack = attacker.getHeldItem();
		}

		if(stack == null || !(stack.getItem() instanceof ToolCore)) return;
		TinkersToolTraits.onHit(stack, attacker, victim);
	}

	@SubscribeEvent
	public void onBreakSpeed(BreakSpeed event) {
		EntityPlayer player = event.entityPlayer;
		ItemStack held = player.getHeldItem();
		if(held == null || !(held.getItem() instanceof ToolCore)) return;

		int starlit = TinkersToolTraits.countTrait(held, Trait.STARLIT);
		if(starlit > 0 && player.worldObj.canBlockSeeTheSky(event.x, event.y + 1, event.z)) {
			float bonus = 0.2F * starlit;
			if(!player.worldObj.isDaytime()) bonus *= 2;
			event.newSpeed *= 1F + bonus;
		}
	}
}
