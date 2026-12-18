package com.hbm.handler.tinkers;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map.Entry;
import java.util.Set;

import com.hbm.handler.tinkers.TinkersMaterials.ToolStats;
import com.hbm.hazard.HazardData;
import com.hbm.hazard.HazardEntry;
import com.hbm.hazard.HazardSystem;
import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.inventory.material.NTMMaterial.MatTraits;
import com.hbm.inventory.material.MaterialShapes;
import com.hbm.inventory.material.Mats;
import com.hbm.inventory.material.Mats.MaterialStack;
import com.hbm.inventory.material.NTMMaterial;
import com.hbm.inventory.material.NTMMaterial.SmeltingBehavior;
import com.hbm.inventory.recipes.CrucibleRecipe;
import com.hbm.inventory.recipes.CrucibleRecipes;
import com.hbm.main.MainRegistry;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.relauncher.Side;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.oredict.OreDictionary;
import tconstruct.library.TConstructRegistry;
import tconstruct.library.crafting.CastingRecipe;
import tconstruct.library.crafting.FluidType;
import tconstruct.library.crafting.LiquidCasting;
import tconstruct.library.crafting.PatternBuilder;
import tconstruct.library.crafting.Smeltery;
import tconstruct.library.tools.DynamicToolPart;
import tconstruct.library.tools.ToolMaterial;
import tconstruct.library.util.IPattern;
import tconstruct.smeltery.TinkerSmeltery;
import tconstruct.tools.TinkerTools;

/**
 * Everything that touches Tinkers' Construct classes. Only ever loaded when Tinkers is installed.
 */
public class TinkersBridge {

	/** 1 NTM quantum (1/72 ingot) is 2 mB in Tinkers (144 mB per ingot) */
	public static final int MB_PER_QUANTUM = 2;

	public static final LinkedHashMap<NTMMaterial, Fluid> fluidByMat = new LinkedHashMap<>();
	public static final HashMap<NTMMaterial, FluidType> typeByMat = new HashMap<>();
	public static final List<NTMMoltenFluid> ownFluids = new ArrayList<>();
	/** NTM materials whose Tinkers tool material was made by us, so casting and part builder setup is our job */
	public static final Set<NTMMaterial> ownToolMats = new HashSet<>();

	public static void preInit() {
		if(FMLCommonHandler.instance().getSide() == Side.CLIENT) MinecraftForge.EVENT_BUS.register(new TinkersClient());
		registerFluids();
		registerToolMaterials();
	}

	public static void init() {
		TinkersModifiers.register();
		TConstructRegistry.registerActiveToolMod(new TinkersToolTraits());
		MinecraftForge.EVENT_BUS.register(new TinkersEvents());
	}

	public static void postInit() {
		registerPartCasting();
		registerShapeMelting();
		registerAlloys();
		registerCrucibleEntries();
		registerHazards();
		logSummary();
	}

	private static void logSummary() {
		Set<Fluid> fluids = new HashSet<>(fluidByMat.values());
		int casting = 0;
		for(CastingRecipe recipe : TConstructRegistry.getTableCasting().getCastingRecipes()) if(recipe.castingMetal != null && fluids.contains(recipe.castingMetal.getFluid())) casting++;
		for(CastingRecipe recipe : TConstructRegistry.getBasinCasting().getCastingRecipes()) if(recipe.castingMetal != null && fluids.contains(recipe.castingMetal.getFluid())) casting++;
		int melting = 0;
		for(FluidStack out : Smeltery.getSmeltingList().values()) if(out != null && fluids.contains(out.getFluid())) melting++;
		int molds = 0;
		for(com.hbm.items.machine.ItemMold.Mold mold : com.hbm.items.machine.ItemMold.molds) if(mold instanceof MoldTinkerPart) molds++;
		MainRegistry.logger.info("[NTM x Tinkers] " + fluidByMat.size() + " metals (" + ownFluids.size() + " new fluids), " + ownToolMats.size() + " new tool materials, "
				+ TinkersMaterials.ticIdByMat.size() + " castable in the foundry, " + molds + " part molds, " + casting + " casting and " + melting + " melting recipes");
	}

	/* ==================== FLUIDS ==================== */

	private static void registerFluids() {

		for(NTMMaterial mat : Mats.orderedList) {
			if(mat.smeltable != SmeltingBehavior.SMELTABLE || !mat.traits.contains(MatTraits.METAL)) continue;

			FluidType existing = null;
			for(String name : mat.names) {
				existing = FluidType.getFluidType(name);
				if(existing != null) break;
			}

			if(existing == null) {
				for(String name : mat.names) {
					Fluid foreign = FluidRegistry.getFluid(name.toLowerCase(Locale.US) + ".molten");
					if(foreign != null) {
						existing = FluidType.getFluidType(foreign);
						if(existing == null) {
							existing = new FluidType(TinkerSmeltery.glueBlock, 0, TinkersMaterials.getTemperature(mat), foreign, TinkersMaterials.statsByMat.containsKey(mat));
							FluidType.registerFluidType(mat.names[0], existing);
						}
						break;
					}
				}
			}

			if(existing != null) {
				fluidByMat.put(mat, existing.fluid);
				typeByMat.put(mat, existing);
				continue;
			}

			String fluidName = "hbm.molten." + mat.names[0].toLowerCase(Locale.US);
			Fluid fluid = FluidRegistry.getFluid(fluidName);

			if(fluid == null) {
				NTMMoltenFluid molten = new NTMMoltenFluid(fluidName, mat);
				FluidRegistry.registerFluid(molten);
				ownFluids.add(molten);
				fluid = molten;
			}

			boolean toolpart = TinkersMaterials.statsByMat.containsKey(mat);
			// Tinkers' postInit picks up every registered fluid type and sets up ore, ingot, nugget, dust and block melting plus casting for it
			FluidType type = new FluidType(TinkerSmeltery.glueBlock, 0, TinkersMaterials.getTemperature(mat), fluid, toolpart);
			FluidType.registerFluidType(mat.names[0], type);

			fluidByMat.put(mat, fluid);
			typeByMat.put(mat, type);
		}
	}

	/* ==================== TOOL MATERIALS ==================== */

	private static void registerToolMaterials() {

		for(ToolStats stats : TinkersMaterials.tools) {
			NTMMaterial mat = stats.mat;
			String name = mat.names[0];

			int foreignId = findMaterialId(mat);
			if(foreignId != -1) {
				TinkersMaterials.link(mat, foreignId);
				continue;
			}

			if(TConstructRegistry.toolMaterials.containsKey(stats.id)) {
				MainRegistry.logger.warn("[NTM x Tinkers] Material id " + stats.id + " for " + name + " is already taken by " + TConstructRegistry.getMaterial(stats.id).materialName + ", skipping");
				continue;
			}

			ToolMaterial tool = new ToolMaterial(name, mat.getUnlocalizedName(), stats.harvestLevel, stats.durability, stats.speed, stats.attack, stats.handle, stats.reinforced, stats.stonebound, TinkersCompat.chatColor(mat), partColor(mat));
			TConstructRegistry.addtoolMaterial(stats.id, tool);
			TConstructRegistry.addDefaultToolPartMaterial(stats.id);
			TConstructRegistry.addDefaultShardMaterial(stats.id);
			TConstructRegistry.addBowMaterial(stats.id, Math.max(20, 70 - stats.harvestLevel * 4), 4.6F + stats.harvestLevel * 0.15F);
			TConstructRegistry.addArrowMaterial(stats.id, 2.4F + stats.attack * 0.25F, 0.9F - stats.reinforced * 0.15F);
			// lets the tool station repair with ingots and chunks of this metal
			PatternBuilder.instance.registerMaterialSet(name, new ItemStack(TinkerTools.toolShard, 1, stats.id), new ItemStack(TinkerTools.toolRod, 1, stats.id), stats.id);

			TinkersMaterials.link(mat, stats.id);
			ownToolMats.add(mat);
		}

		// NTM metals that Tinkers already knows (iron, steel, cobalt, ardite...) still get linked so the foundry can cast their parts.
		// Nonmetals like stone and obsidian don't follow the ingot pricing the molds and crucible entries assume.
		for(NTMMaterial mat : Mats.orderedList) {
			if(TinkersMaterials.ticIdByMat.containsKey(mat) || mat.smeltable != SmeltingBehavior.SMELTABLE || !mat.traits.contains(MatTraits.METAL)) continue;
			int id = findMaterialId(mat);
			if(id != -1) TinkersMaterials.link(mat, id);
		}
	}

	private static int findMaterialId(NTMMaterial mat) {
		for(Entry<Integer, ToolMaterial> entry : TConstructRegistry.toolMaterials.entrySet()) {
			for(String name : mat.names) {
				if(entry.getValue().materialName.equalsIgnoreCase(name)) return entry.getKey();
			}
		}
		return -1;
	}

	/** Light enough to read on the dark default part textures */
	private static int partColor(NTMMaterial mat) {
		int light = mat.solidColorLight;
		int dark = mat.solidColorDark;
		int r = (((light >> 16) & 0xFF) * 3 + ((dark >> 16) & 0xFF)) / 4;
		int g = (((light >> 8) & 0xFF) * 3 + ((dark >> 8) & 0xFF)) / 4;
		int b = ((light & 0xFF) * 3 + (dark & 0xFF)) / 4;
		return (r << 16) | (g << 8) | b;
	}

	/* ==================== CASTING ==================== */

	/** Same as Tinkers' own IMC handler: copy every iron tool part casting recipe for our fluids */
	private static void registerPartCasting() {

		LiquidCasting table = TConstructRegistry.getTableCasting();
		List<CastingRecipe> ironRecipes = new ArrayList<>();

		for(CastingRecipe recipe : table.getCastingRecipes()) {
			if(recipe.castingMetal == null || recipe.castingMetal.getFluid() != TinkerSmeltery.moltenIronFluid) continue;
			if(recipe.cast == null || !(recipe.cast.getItem() instanceof IPattern)) continue;
			if(recipe.output == null || !(recipe.output.getItem() instanceof DynamicToolPart)) continue;
			ironRecipes.add(recipe);
		}

		for(NTMMaterial mat : ownToolMats) {
			Fluid fluid = fluidByMat.get(mat);
			FluidType type = typeByMat.get(mat);
			Integer id = TinkersMaterials.ticIdByMat.get(mat);
			if(fluid == null || type == null || id == null) continue;

			for(CastingRecipe recipe : ironRecipes) {
				ItemStack output = recipe.output.copy();
				output.setItemDamage(id);
				FluidStack metal = new FluidStack(fluid, recipe.castingMetal.amount);
				table.addCastingRecipe(output, metal, recipe.cast, recipe.consumeCast, recipe.coolTime);
				Smeltery.addMelting(type, output, 0, metal.amount);
			}

			Smeltery.addMelting(type, new ItemStack(TinkerTools.toolShard, 1, id), 0, 72);
		}
	}

	/* ==================== MELTING ==================== */

	private static final Set<String> tinkersPrefixes = new HashSet<>(Arrays.asList("nugget", "ingot", "dust", "block", "ore", "oreNether", "crystalline", "orePoor", "denseore"));

	/** Plates, wires, billets, gun parts and every other NTM shape melt in the smeltery too */
	private static void registerShapeMelting() {

		for(Entry<NTMMaterial, Fluid> entry : fluidByMat.entrySet()) {
			NTMMaterial mat = entry.getKey();
			FluidType type = typeByMat.get(mat);

			for(MaterialShapes shape : MaterialShapes.allShapes) {
				if(shape.q(1) <= 0) continue;

				for(String prefix : shape.prefixes) {
					if(tinkersPrefixes.contains(prefix)) continue;

					for(String name : mat.names) {
						for(ItemStack stack : OreDictionary.getOres(prefix + name)) {
							if(Smeltery.getSmelteryResult(stack) != null) continue;
							int amount = shape.q(1) * MB_PER_QUANTUM;
							int tempDiff = amount >= 1296 ? 100 : amount >= 144 ? 0 : -50;
							ItemStack single = stack.copy();
							single.stackSize = 1;
							Smeltery.addMelting(type, single, tempDiff, amount);
						}
					}
				}
			}
		}
	}

	/** Every NTM crucible alloy whose ingredients are all metals can be mixed in the smeltery as well */
	private static void registerAlloys() {

		for(CrucibleRecipe recipe : CrucibleRecipes.INSTANCE.recipeOrderedList) {
			if(recipe.input == null || recipe.output == null || recipe.output.length != 1) continue;

			Fluid out = fluidByMat.get(recipe.output[0].material);
			// Tinkers' own alloys are already set up, adding them again would double the output
			if(!(out instanceof NTMMoltenFluid)) continue;

			int divisor = recipe.output[0].amount;
			for(MaterialStack stack : recipe.input) divisor = gcd(divisor, stack.amount);

			List<FluidStack> inputs = new ArrayList<>();
			for(MaterialStack stack : recipe.input) {
				Fluid in = fluidByMat.get(stack.material);
				if(in == null) {
					inputs = null;
					break;
				}
				inputs.add(new FluidStack(in, stack.amount / divisor * MB_PER_QUANTUM));
			}

			if(inputs == null || inputs.isEmpty()) continue;
			Smeltery.addAlloyMixing(new FluidStack(out, recipe.output[0].amount / divisor * MB_PER_QUANTUM), inputs.toArray(new FluidStack[0]));
		}
	}

	private static int gcd(int a, int b) {
		return b == 0 ? a : gcd(b, a % b);
	}

	/** NTM's crucible can melt Tinkers parts back down */
	private static void registerCrucibleEntries() {

		for(Entry<NTMMaterial, Integer> entry : TinkersMaterials.ticIdByMat.entrySet()) {
			NTMMaterial mat = entry.getKey();
			int id = entry.getValue();

			for(int i = 0; i < TinkerTools.patternOutputs.length; i++) {
				Item part = TinkerTools.patternOutputs[i];
				if(!(part instanceof DynamicToolPart)) continue;
				int cost = getPatternCost(i);
				if(cost <= 0) continue;
				addCrucibleEntry(new ItemStack(part, 1, id), new MaterialStack(mat, cost * MaterialShapes.INGOT.q(1) / 2));
			}

			addCrucibleEntry(new ItemStack(TinkerTools.toolShard, 1, id), new MaterialStack(mat, MaterialShapes.INGOT.q(1) / 2));
		}
	}

	private static void addCrucibleEntry(ItemStack stack, MaterialStack mat) {
		ComparableStack key = new ComparableStack(stack).makeSingular();
		if(Mats.materialEntries.containsKey(key)) return;
		List<MaterialStack> list = new ArrayList<>();
		list.add(mat);
		Mats.materialEntries.put(key, list);
	}

	/** Pattern cost of a Tinkers part in half ingots, the index being the one of {@link TinkerTools#patternOutputs} */
	public static int getPatternCost(int partIndex) {
		return ((IPattern) TinkerTools.woodPattern).getPatternCost(new ItemStack(TinkerTools.woodPattern, 1, partIndex + 1));
	}

	public static ItemStack getPart(int partIndex, int materialId) {
		if(TinkerTools.patternOutputs == null || partIndex < 0 || partIndex >= TinkerTools.patternOutputs.length) return null;
		Item part = TinkerTools.patternOutputs[partIndex];
		if(part == null) return null;
		return new ItemStack(part, 1, materialId);
	}

	public static boolean isToolPart(Item item) {
		return item instanceof DynamicToolPart;
	}

	/* ==================== HAZARDS ==================== */

	/** cached hazards of one ingot of every linked material, filled lazily since the hazard system loads late */
	private static final HashMap<NTMMaterial, List<HazardEntry>> ingotHazards = new HashMap<>();

	public static List<HazardEntry> getIngotHazards(NTMMaterial mat) {
		List<HazardEntry> hazards = ingotHazards.get(mat);
		if(hazards != null) return hazards;

		hazards = new ArrayList<>();
		for(String name : mat.names) {
			List<ItemStack> ingots = OreDictionary.getOres("ingot" + name);
			if(!ingots.isEmpty()) {
				hazards = HazardSystem.getHazardsFromStack(ingots.get(0));
				break;
			}
		}

		ingotHazards.put(mat, hazards);
		return hazards;
	}

	/** Schrabidium parts are just as radioactive as the ingots they were cast from */
	private static void registerHazards() {

		for(Entry<NTMMaterial, Integer> entry : TinkersMaterials.ticIdByMat.entrySet()) {
			List<HazardEntry> hazards = getIngotHazards(entry.getKey());
			if(hazards.isEmpty()) continue;

			for(int i = 0; i < TinkerTools.patternOutputs.length; i++) {
				Item part = TinkerTools.patternOutputs[i];
				if(!(part instanceof DynamicToolPart)) continue;
				registerHazard(new ItemStack(part, 1, entry.getValue()), hazards, getPatternCost(i) / 2F);
			}

			registerHazard(new ItemStack(TinkerTools.toolShard, 1, entry.getValue()), hazards, 0.5F);
		}
	}

	private static void registerHazard(ItemStack stack, List<HazardEntry> hazards, float mult) {
		if(mult <= 0) return;
		HazardData data = new HazardData();
		for(HazardEntry hazard : hazards) data.addEntry(hazard.clone(mult));
		HazardSystem.register(stack, data);
	}
}
