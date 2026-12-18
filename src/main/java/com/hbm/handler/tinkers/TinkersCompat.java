package com.hbm.handler.tinkers;

import java.util.ArrayList;
import java.util.List;

import com.hbm.config.TinkersConfig;
import com.hbm.inventory.material.NTMMaterial;
import com.hbm.inventory.recipes.anvil.AnvilSmithingRecipe;
import com.hbm.items.machine.ItemMold;
import com.hbm.util.Compat;

import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

/**
 * Entry points for the Tinkers' Construct integration. Holds no Tinkers classes itself, so it is safe to call without Tinkers installed.
 */
public class TinkersCompat {

	/** Tinkers' metal items replaced by NTM's, hidden in NEI */
	public static final List<ItemStack> duplicates = new ArrayList<>();

	/** Tinkers is installed and the integration isn't turned off in the config */
	public static boolean isLoaded() {
		return TinkersConfig.enabled && Compat.isModLoaded(Compat.MOD_TIC);
	}

	public static boolean moldsActive() {
		return isLoaded() && TinkersConfig.foundryMolds;
	}

	/**
	 * Right after the config, adds the NTM materials for Tinkers' own metals. Always, so crucibles and molds holding them
	 * keep their contents in a world that is loaded without Tinkers.
	 */
	public static void preInitMaterials() {
		TinkersMaterials.init();
	}

	/** After items, registers fluids and tool materials. Tinkers' own preInit has already run at this point. */
	public static void preInit() {
		if(isLoaded()) TinkersBridge.preInit();
	}

	public static void init() {
		if(isLoaded()) TinkersBridge.init();
	}

	public static void postInit() {
		if(isLoaded()) TinkersBridge.postInit();
	}

	public static void registerMolds(ItemMold mold) {
		MoldTinkerPart.registerAll(mold);
	}

	public static void registerSmithing(List<AnvilSmithingRecipe> recipes) {
		if(moldsActive()) MoldTinkerPart.registerSmithing(recipes);
	}

	private static final int[] chatRGB = new int[] {
		0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
		0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
	};

	/** The chat color closest to the material's color, Tinkers uses it for the material's name in tooltips */
	public static String chatColor(NTMMaterial mat) {
		int color = mat.moltenColor;
		int best = 15;
		long bestDist = Long.MAX_VALUE;

		for(int i = 1; i < chatRGB.length; i++) {
			int dr = ((color >> 16) & 0xFF) - ((chatRGB[i] >> 16) & 0xFF);
			int dg = ((color >> 8) & 0xFF) - ((chatRGB[i] >> 8) & 0xFF);
			int db = (color & 0xFF) - (chatRGB[i] & 0xFF);
			long dist = dr * dr + dg * dg + db * db;
			if(dist < bestDist) {
				bestDist = dist;
				best = i;
			}
		}

		return EnumChatFormatting.values()[best].toString();
	}
}
