package com.hbm.handler.tinkers;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;

import com.hbm.config.TinkersConfig;
import com.hbm.handler.tinkers.TinkersMaterials.ToolStats;
import com.hbm.hazard.HazardData;
import com.hbm.hazard.HazardEntry;
import com.hbm.hazard.HazardSystem;
import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.material.NTMMaterial.MatTraits;
import com.hbm.inventory.material.MatDistribution;
import com.hbm.inventory.material.MaterialShapes;
import com.hbm.inventory.material.Mats;
import com.hbm.inventory.material.Mats.MaterialStack;
import com.hbm.inventory.material.NTMMaterial;
import com.hbm.inventory.material.NTMMaterial.SmeltingBehavior;
import com.hbm.inventory.recipes.CrucibleRecipe;
import com.hbm.inventory.recipes.CrucibleRecipes;
import com.hbm.inventory.recipes.loader.SerializableRecipe;
import com.hbm.main.MainRegistry;

import api.hbm.recipe.IRecipeRegisterListener;
import api.ntm1of90.compat.fluid.registry.FluidMappingRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.common.registry.GameRegistry.UniqueIdentifier;
import com.hbm.lib.RefStrings;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;
import com.hbm.blocks.ModBlocks;
import com.hbm.items.ModItems;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.IRecipe;
import java.util.Iterator;
import mantle.utils.ItemMetaWrapper;
import tconstruct.util.config.PHConstruct;
import tconstruct.world.TinkerWorld;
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
		if(TinkersConfig.smeltery) registerFluids();
		if(TinkersConfig.refractory) registerRefractory();
		registerToolMaterials();
		// part of the crucible smelting defaults, so they survive recipe reloads and a custom hbmCrucibleSmelting.json still overrides them
		SerializableRecipe.additionalListeners.add(new IRecipeRegisterListener() {
			@Override public void onRecipeLoad(String name) { if(MatDistribution.class.getSimpleName().equals(name)) registerCrucibleEntries(); }
		});
	}

	public static void init() {
		TinkersModifiers.register();
		if(TinkersConfig.materialTraits || TinkersConfig.weaponModifiers) TConstructRegistry.registerActiveToolMod(new TinkersToolTraits());
		MinecraftForge.EVENT_BUS.register(new TinkersEvents());
	}

	public static void postInit() {
		registerRepairMaterials();
		if(TinkersConfig.smeltery) {
			registerPartCasting();
			registerShapeMelting();
			if(TinkersConfig.alloys) registerAlloys();
		}
		adjustOreMelting();
		if(TinkersConfig.fuels) registerFuels();
		if(TinkersConfig.unifyMetals) unifyMetals();
		if(refractory != null) registerRefractoryRecipes();
		if(TinkersConfig.materialTraits) registerHazards();
		expandWildcardMelting();
		if(FMLCommonHandler.instance().getSide() == Side.CLIENT && !ownToolMats.isEmpty()) TinkersClient.addManualPages();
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
				+ TinkersMaterials.ticIdByMat.size() + " castable in the foundry, " + molds + " part molds, " + casting + " casting and " + melting + " melting recipes, " + fuels + " smeltery fuels, " + wildcards + " wildcard melting entries made exact");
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
							existing = new FluidType(TinkerSmeltery.glueBlock, 0, TinkersMaterials.getTemperature(mat), foreign, false);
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

			// Tinkers' postInit picks up every registered fluid type and sets up ore, ingot, nugget, dust and block melting plus casting for it.
			// Not flagged as a toolpart, the repair inputs that flag would add are registered in registerRepairMaterials so they don't depend on the smeltery.
			FluidType type = new FluidType(TinkerSmeltery.glueBlock, 0, TinkersMaterials.getTemperature(mat), fluid, false);
			FluidType.registerFluidType(mat.names[0], type);

			fluidByMat.put(mat, fluid);
			typeByMat.put(mat, type);
		}
	}

	/* ==================== TOOL MATERIALS ==================== */

	private static void registerToolMaterials() {

		if(TinkersConfig.toolMaterials) for(ToolStats stats : TinkersMaterials.tools) {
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

	/** Ingots and blocks of our own tool materials repair tools and make parts in the part builder, ore dictionary is complete by now */
	private static void registerRepairMaterials() {
		for(NTMMaterial mat : ownToolMats) {
			for(String name : mat.names) {
				TinkerTools.registerPatternMaterial("ingot" + name, 2, mat.names[0]);
				TinkerTools.registerPatternMaterial("block" + name, 18, mat.names[0]);
			}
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

	/** Tinkers melts every ore into two ingots, ores get the furnace's yield instead so NTM's shredder and centrifuge keep their purpose */
	private static void adjustOreMelting() {
		if(TinkersConfig.oreIngots <= 0) return;

		String[] prefixes = new String[] {"ore", "oreNether", "denseore", "orePoor"};
		// nether ores yield the same as the overworld ones, like NTM's
		double[] mult = new double[] {1D, 1D, 3D, 1D / 9D};
		int[] tempDiff = new int[] {0, 0, 75, 75};
		// what Tinkers' generic ore pass gives, anything else (emerald, obsidian...) was set up by hand and stays
		int[] tinkers = new int[] {(int) (144 * PHConstruct.ingotsPerOre), (int) (144 * PHConstruct.ingotsPerOre * 2), (int) (144 * PHConstruct.ingotsPerOre * 3), (int) (16 * PHConstruct.ingotsPerOre)};

		for(Entry<String, FluidType> entry : FluidType.fluidTypes.entrySet()) {
			FluidType type = entry.getValue();

			for(int i = 0; i < prefixes.length; i++) {
				int amount = Math.max(16, (int) Math.round(144 * TinkersConfig.oreIngots * mult[i]));
				for(ItemStack stack : OreDictionary.getOres(prefixes[i] + entry.getKey())) {
					FluidStack current = Smeltery.getSmelteryResult(stack);
					if(current == null || current.getFluid() != type.fluid || (current.amount != tinkers[i] && current.amount != tinkers[1])) continue;
					ItemStack single = stack.copy();
					single.stackSize = 1;
					Smeltery.addMelting(type, single, tempDiff[i], amount);
				}
			}
		}
	}

	private static int wildcards = 0;

	/**
	 * Melting by ore dictionary copies the dictionary's stacks, and NTM registers most ores with wildcard metadata. The smeltery
	 * only finds exact metadata, so those ores never melted. Every wildcard entry gets copied to the real metadata values.
	 */
	private static void expandWildcardMelting() {
		Map<ItemMetaWrapper, FluidStack> melting = Smeltery.getSmeltingList();
		Map<ItemMetaWrapper, Integer> temperatures = Smeltery.getTemperatureList();
		Map<ItemMetaWrapper, ItemStack> render = Smeltery.getRenderIndex();

		for(Entry<ItemMetaWrapper, FluidStack> entry : new ArrayList<>(melting.entrySet())) {
			ItemMetaWrapper key = entry.getKey();
			if(key.item == null || key.meta == null || key.meta != OreDictionary.WILDCARD_VALUE) continue;
			boolean block = Block.getBlockFromItem(key.item) != Blocks.air;
			// items with subtypes have no fixed range of metadata to copy to
			if(key.item.getHasSubtypes() && !block) continue;
			int max = key.item.getHasSubtypes() ? 15 : 0;

			for(int meta = 0; meta <= max; meta++) {
				ItemMetaWrapper exact = new ItemMetaWrapper(key.item, meta);
				if(melting.containsKey(exact)) continue;
				melting.put(exact, entry.getValue().copy());
				Integer temp = temperatures.get(key);
				if(temp != null) temperatures.put(exact, temp);
				ItemStack shown = render.get(key);
				if(shown != null) {
					shown = shown.copy();
					if(shown.getItemDamage() == OreDictionary.WILDCARD_VALUE) shown.setItemDamage(meta);
					render.put(exact, shown);
				}
				wildcards++;
			}
		}
	}

	/* ==================== FIREBRICKS ==================== */

	public static Fluid refractory;

	private static void registerRefractory() {
		refractory = FluidRegistry.getFluid("hbm.refractory");
		if(refractory == null) {
			refractory = new RefractoryFluid();
			FluidRegistry.registerFluid(refractory);
		}
	}

	/**
	 * NTM's whole early game (blast furnace, steel, steel anvil, crucible) starts with firebricks, so making them go through
	 * the Tinkers smeltery makes it the first metalworking step. Fireclay no longer fires in a furnace, it melts into refractory
	 * mass that casts into firebricks. Once built, NTM's blast furnace makes firebricks on its own.
	 */
	private static void registerRefractoryRecipes() {
		Smeltery.addMelting(new ItemStack(ModItems.ball_fireclay), Blocks.clay, 0, RefractoryFluid.MELTING, new FluidStack(refractory, 144));
		Smeltery.addMelting(new ItemStack(ModItems.ingot_firebrick), ModBlocks.brick_fire, 0, RefractoryFluid.MELTING, new FluidStack(refractory, 144));
		Smeltery.addMelting(new ItemStack(ModBlocks.brick_fire), ModBlocks.brick_fire, 0, RefractoryFluid.MELTING + 100, new FluidStack(refractory, 576));

		LiquidCasting table = TConstructRegistry.getTableCasting();
		table.addCastingRecipe(new ItemStack(ModItems.ingot_firebrick), new FluidStack(refractory, 144), new ItemStack(TinkerSmeltery.metalPattern, 1, 0), false, 50);
		if(TinkerSmeltery.clayPattern != null) table.addCastingRecipe(new ItemStack(ModItems.ingot_firebrick), new FluidStack(refractory, 144), new ItemStack(TinkerSmeltery.clayPattern, 1, 0), true, 50);
		TConstructRegistry.getBasinCasting().addCastingRecipe(new ItemStack(ModBlocks.brick_fire), new FluidStack(refractory, 576), null, true, 100);

		Iterator<Entry<ItemStack, ItemStack>> furnace = FurnaceRecipes.smelting().getSmeltingList().entrySet().iterator();
		while(furnace.hasNext()) {
			Entry<ItemStack, ItemStack> entry = furnace.next();
			if(entry.getKey() != null && entry.getKey().getItem() == ModItems.ball_fireclay && entry.getValue() != null && entry.getValue().getItem() == ModItems.ingot_firebrick) furnace.remove();
		}

		// every crafted firebrick except taking a firebrick block apart
		Iterator<IRecipe> crafting = CraftingManager.getInstance().getRecipeList().iterator();
		while(crafting.hasNext()) {
			IRecipe recipe = crafting.next();
			ItemStack out = recipe.getRecipeOutput();
			if(out != null && out.getItem() == ModItems.ingot_firebrick && !usesFirebrickBlock(recipe)) crafting.remove();
		}
	}

	private static boolean usesFirebrickBlock(IRecipe recipe) {
		Iterable<?> inputs = null;
		if(recipe instanceof ShapelessOreRecipe) inputs = ((ShapelessOreRecipe) recipe).getInput();
		if(recipe instanceof ShapedOreRecipe) inputs = Arrays.asList(((ShapedOreRecipe) recipe).getInput());
		if(recipe instanceof ShapelessRecipes) inputs = ((ShapelessRecipes) recipe).recipeItems;
		if(recipe instanceof ShapedRecipes) inputs = Arrays.asList(((ShapedRecipes) recipe).recipeItems);
		if(inputs == null) return false;
		for(Object o : inputs) if(o instanceof ItemStack && ((ItemStack) o).getItem() == Item.getItemFromBlock(ModBlocks.brick_fire)) return true;
		return false;
	}

	/* ==================== UNIFICATION ==================== */

	/**
	 * Tinkers gives way to NTM wherever both have the same metal item: casting, smelting and crafting give the NTM item,
	 * Tinkers stops generating those ores and NEI hides its copies. Tin, bronze, ardite and Tinkers' alloys have no NTM counterpart and stay.
	 * Old Tinkers items still melt in the smeltery, which is how they get converted.
	 */
	private static void unifyMetals() {
		HashMap<ComparableStack, ItemStack> replacement = new HashMap<>();
		Set<String> unifiedOres = new HashSet<>();

		for(String name : OreDictionary.getOreNames()) {
			if(!name.startsWith("ingot") && !name.startsWith("nugget") && !name.startsWith("block") && !name.startsWith("ore") && !name.startsWith("dust")) continue;
			List<ItemStack> ores = OreDictionary.getOres(name);
			ItemStack ntm = null;
			for(ItemStack stack : ores) if(isNTM(stack)) { ntm = stack; break; }
			if(ntm == null) continue;

			for(ItemStack stack : ores) {
				if(!isTinkersMetal(stack)) continue;
				ComparableStack key = new ComparableStack(stack).makeSingular();
				if(replacement.containsKey(key)) continue;
				ItemStack target = ntm.copy();
				target.stackSize = 1;
				if(target.getItemDamage() == OreDictionary.WILDCARD_VALUE) target.setItemDamage(0);
				replacement.put(key, target);
				TinkersCompat.duplicates.add(key.toStack());
				if(name.startsWith("ore")) unifiedOres.add(name.substring(3));
			}
		}

		for(LiquidCasting casting : new LiquidCasting[] {TConstructRegistry.getTableCasting(), TConstructRegistry.getBasinCasting()}) {
			for(CastingRecipe recipe : casting.getCastingRecipes()) {
				ItemStack target = recipe.output == null ? null : replacement.get(new ComparableStack(recipe.output).makeSingular());
				if(target == null) continue;
				ItemStack out = target.copy();
				out.stackSize = recipe.output.stackSize;
				recipe.output = out;
			}
		}

		for(Object o : FurnaceRecipes.smelting().getSmeltingList().entrySet()) {
			Entry<ItemStack, ItemStack> entry = (Entry<ItemStack, ItemStack>) o;
			ItemStack result = entry.getValue();
			ItemStack target = result == null ? null : replacement.get(new ComparableStack(result).makeSingular());
			if(target == null) continue;
			ItemStack out = target.copy();
			out.stackSize = result.stackSize;
			entry.setValue(out);
		}

		// NTM has its own recipes for all of these (blocks, nuggets)
		Iterator<IRecipe> it = CraftingManager.getInstance().getRecipeList().iterator();
		while(it.hasNext()) {
			ItemStack out = it.next().getRecipeOutput();
			if(out != null && out.getItem() != null && replacement.containsKey(new ComparableStack(out).makeSingular())) it.remove();
		}

		if(unifiedOres.contains("Copper")) PHConstruct.generateCopper = PHConstruct.generateCopperSurface = false;
		if(unifiedOres.contains("Aluminum") || unifiedOres.contains("Aluminium")) PHConstruct.generateAluminum = PHConstruct.generateAluminumSurface = false;
		if(unifiedOres.contains("Cobalt")) PHConstruct.generateCobalt = PHConstruct.generateCobaltSurface = false;
		if(unifiedOres.contains("Iron")) PHConstruct.generateIronSurface = false;
		if(unifiedOres.contains("Gold")) PHConstruct.generateGoldSurface = false;
	}

	private static boolean isNTM(ItemStack stack) {
		if(stack == null || stack.getItem() == null) return false;
		UniqueIdentifier id = GameRegistry.findUniqueIdentifierFor(stack.getItem());
		return id != null && RefStrings.MODID.equals(id.modId);
	}

	/** Tinkers' ingots, nuggets, metal blocks and ores, not oreberries or anything else that happens to share the ore name */
	private static boolean isTinkersMetal(ItemStack stack) {
		if(stack == null || stack.getItem() == null) return false;
		if(stack.getItem() == TinkerTools.materials) return true;
		Block block = Block.getBlockFromItem(stack.getItem());
		return block != null && (block == TinkerWorld.metalBlock || block == TinkerWorld.oreSlag || block == TinkerWorld.oreGravel);
	}

	/* ==================== FUELS ==================== */

	private static int fuels = 0;

	/**
	 * NTM fuels hotter than lava, each step one tier of NTM's fuel chain further. The powers line up with the heat tiers in
	 * {@link TinkersMaterials}: a tier's fuel melts every shape of that tier's metals, blocks included.
	 */
	private static void registerFuels() {
		// refinery and biomass fuels melt nothing new, just faster
		addFuel(1500, Fluids.HEATINGOIL, Fluids.LIGHTOIL, Fluids.LIGHTOIL_CRACK, Fluids.PETROIL, Fluids.PETROIL_LEADED, Fluids.LPG, Fluids.BIOFUEL, Fluids.ETHANOL);
		addFuel(1700, Fluids.DIESEL, Fluids.DIESEL_CRACK);
		addFuel(1950, Fluids.KEROSENE, Fluids.KEROSENE_REFORM);
		addFuel(2100, Fluids.GASOLINE, Fluids.GASOLINE_LEADED);
		addFuel(2250, Fluids.HYDRAZINE);
		addFuel(2650, Fluids.BALEFIRE, Fluids.BLOODGAS, Fluids.NMASSTETRANOL);
		addFuel(3050, Fluids.NITAN, Fluids.DICYANOACETYLENE);
	}

	private static void addFuel(int power, com.hbm.inventory.fluid.FluidType... types) {
		for(com.hbm.inventory.fluid.FluidType type : types) {
			Fluid fluid = FluidMappingRegistry.getForgeFluid(type);
			if(fluid == null || Smeltery.isSmelteryFuel(fluid)) continue;
			// burn time per 15 mB, lava has 80
			Smeltery.addSmelteryFuel(fluid, power, power / 20);
			fuels++;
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

	/** Schrabidium parts are just as radioactive as the ingots they were cast from, finished tools aren't, like NTM's own */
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
