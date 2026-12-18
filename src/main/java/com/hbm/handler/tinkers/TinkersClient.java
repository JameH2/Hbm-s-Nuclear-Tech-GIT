package com.hbm.handler.tinkers;

import com.hbm.config.TinkersConfig;
import com.hbm.handler.tinkers.TinkersModifiers.HarvestAbility;
import com.hbm.handler.tinkers.TinkersModifiers.WeaponMod;
import com.hbm.items.ModItems;
import com.hbm.lib.RefStrings;
import com.hbm.render.icon.RGBMutatorInterpolatedComponentRemap;
import com.hbm.render.icon.TextureAtlasSpriteMutatable;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.item.Item;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import tconstruct.library.util.HarvestLevels;

/** Molten metal textures, plus tooltips on the NTM items that work as Tinkers modifiers */
@SideOnly(Side.CLIENT)
public class TinkersClient {

	@SubscribeEvent
	public void onTooltip(ItemTooltipEvent event) {
		if(event.itemStack == null) return;
		Item item = event.itemStack.getItem();

		if(TinkersConfig.harvestModifiers) {
			for(HarvestAbility ability : HarvestAbility.values()) {
				if(ability.getItem() != item || !ability.isAllowed()) continue;
				event.toolTip.add(StatCollector.translateToLocalFormatted("hbm.tinkers.modifier", ability.color + ability.getName() + EnumChatFormatting.GRAY));
				if(ability.getMinLevel() > 0) event.toolTip.add(EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted("hbm.tinkers.minLevel", HarvestLevels.getHarvestLevelName(ability.getMinLevel())));
			}
		}

		if(TinkersBridge.refractory != null && item == ModItems.ball_fireclay) {
			event.toolTip.add(EnumChatFormatting.GOLD + StatCollector.translateToLocal("hbm.tinkers.fireclay"));
		}

		if(TinkersConfig.weaponModifiers) {
			for(WeaponMod mod : WeaponMod.values()) {
				if(mod.getItem() != item) continue;
				event.toolTip.add(StatCollector.translateToLocalFormatted("hbm.tinkers.modifier", mod.color + mod.getName() + EnumChatFormatting.GRAY));
				event.toolTip.add(EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted("hbm.tinkers.stacks", mod.maxLevel));
			}
		}
	}

	/** Generates the still and flowing textures of every molten NTM metal from one grayscale template */
	@SubscribeEvent
	public void onTextureStitch(TextureStitchEvent.Pre event) {
		if(event.map.getTextureType() != 0) return;

		if(TinkersBridge.refractory instanceof RefractoryFluid) {
			int color = RefractoryFluid.COLOR;
			TextureAtlasSpriteMutatable still = sprite("tic_molten_still-hbm.refractory", mix(color, 0xFFFFFF, 0.35F), mix(color, 0x000000, 0.55F));
			TextureAtlasSpriteMutatable flow = sprite("tic_molten_flow-hbm.refractory", mix(color, 0xFFFFFF, 0.35F), mix(color, 0x000000, 0.55F));
			event.map.setTextureEntry(still.getIconName(), still);
			event.map.setTextureEntry(flow.getIconName(), flow);
			TinkersBridge.refractory.setIcons(still, flow);
		}

		for(NTMMoltenFluid fluid : TinkersBridge.ownFluids) {
			int color = fluid.mat.moltenColor;
			int light = mix(color, 0xFFFFFF, 0.35F);
			int dark = mix(color, 0x000000, 0.55F);

			TextureAtlasSpriteMutatable still = sprite("tic_molten_still-" + fluid.getName(), light, dark);
			TextureAtlasSpriteMutatable flow = sprite("tic_molten_flow-" + fluid.getName(), light, dark);
			event.map.setTextureEntry(still.getIconName(), still);
			event.map.setTextureEntry(flow.getIconName(), flow);
			fluid.setIcons(still, flow);
		}
	}

	private static TextureAtlasSpriteMutatable sprite(String name, int light, int dark) {
		return new TextureAtlasSpriteMutatable(RefStrings.MODID + ":" + name, new RGBMutatorInterpolatedComponentRemap(0xFFFFFF, 0x505050, light, dark)).setBlockAtlas();
	}

	private static int mix(int color, int target, float amount) {
		int r = (int) (((color >> 16) & 0xFF) * (1 - amount) + ((target >> 16) & 0xFF) * amount);
		int g = (int) (((color >> 8) & 0xFF) * (1 - amount) + ((target >> 8) & 0xFF) * amount);
		int b = (int) ((color & 0xFF) * (1 - amount) + (target & 0xFF) * amount);
		return (r << 16) | (g << 8) | b;
	}
}
