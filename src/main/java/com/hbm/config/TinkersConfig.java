package com.hbm.config;

import net.minecraftforge.common.config.Configuration;

/** Tinkers' Construct integration. Registry-relevant options have to match between server and clients. */
public class TinkersConfig {

	public static boolean enabled = true;
	public static boolean toolMaterials = true;
	public static boolean materialTraits = true;
	public static boolean smeltery = true;
	public static boolean alloys = true;
	public static boolean foundryMolds = true;
	public static boolean heatTiers = true;
	public static boolean fuels = true;
	public static double oreIngots = 1.0D;
	public static boolean harvestModifiers = true;
	public static boolean modifierTiers = true;
	public static boolean weaponModifiers = true;
	public static boolean unifyMetals = true;
	public static boolean refractory = true;

	public static void loadFromConfig(Configuration config) {

		final String CATEGORY = CommonConfig.CATEGORY_TINKERS;
		config.setCategoryComment(CATEGORY, "Integration with Tinkers' Construct, only does anything when Tinkers is installed");

		enabled = config.get(CATEGORY, "20.00_enabled", true, "Master switch, false makes NTM ignore Tinkers' Construct entirely").getBoolean(true);
		toolMaterials = config.get(CATEGORY, "20.01_toolMaterials", true, "NTM metals (desh, schrabidium, starmetal...) become Tinkers tool materials").getBoolean(true);
		materialTraits = config.get(CATEGORY, "20.02_materialTraits", true, "Tools made of NTM metals get their material traits (a desh head makes a tool unbreakable), parts carry the metal's hazards (radiation, heat...)").getBoolean(true);
		smeltery = config.get(CATEGORY, "20.03_smeltery", true, "NTM metals melt in the smeltery and cast on Tinkers casting tables and basins").getBoolean(true);
		alloys = config.get(CATEGORY, "20.04_alloys", true, "NTM crucible alloys mix in the smeltery, Tinkers alloys (manyullyn, alumite, aluminum brass) mix in the NTM crucible").getBoolean(true);
		foundryMolds = config.get(CATEGORY, "20.05_foundryMolds", true, "The NTM foundry can cast Tinkers tool parts with molds smithed from a part").getBoolean(true);
		heatTiers = config.get(CATEGORY, "20.06_heatTiers", true, "Refractory and exotic NTM metals melt too hot for lava, the smeltery needs NTM fuels to melt them. False lets lava melt everything").getBoolean(true);
		fuels = config.get(CATEGORY, "20.07_fuels", true, "NTM fuels (diesel, kerosene, gasoline, hydrazine, balefire, nitan...) fire the smeltery hotter than lava").getBoolean(true);
		oreIngots = config.get(CATEGORY, "20.08_oreIngots", 1.0D, "Ingots per ore in the smeltery, for every ore. NTM's own ore processing is what multiplies ores. 0 keeps Tinkers' own 'Ingots per ore' setting").getDouble(1.0D);
		harvestModifiers = config.get(CATEGORY, "20.09_harvestModifiers", true, "NTM machine upgrades give Tinkers tools the matching NTM harvest ability (auto-smelter, shredder, centrifuge, crystallizer, mercury)").getBoolean(true);
		modifierTiers = config.get(CATEGORY, "20.10_modifierTiers", true, "Harvest abilities need a tool of the same mining level as NTM's own tools with that ability").getBoolean(true);
		weaponModifiers = config.get(CATEGORY, "20.11_weaponModifiers", true, "Polonium and white phosphorus give Tinkers weapons NTM's radiation and phosphorus abilities").getBoolean(true);
		unifyMetals = config.get(CATEGORY, "20.12_unifyMetals", true, "Tinkers' copper, aluminum, steel and cobalt give way to NTM's: casting, smelting and crafting give NTM items, Tinkers stops generating those ores and NEI hides its copies. Tin, bronze, ardite and Tinkers' alloys stay").getBoolean(true);
		refractory = config.get(CATEGORY, "20.13_refractory", true, "Fireclay no longer fires in a furnace, it melts in the Tinkers smeltery and casts into firebricks. NTM's early game (blast furnace, steel, crucible) then starts with the Tinkers smeltery. A built blast furnace still makes firebricks").getBoolean(true);
	}
}
