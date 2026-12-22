package com.hbm.handler.tinkers;

import static com.hbm.inventory.material.Mats.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import com.hbm.config.TinkersConfig;
import com.hbm.inventory.OreDictManager.DictFrame;
import com.hbm.inventory.material.Mats;
import com.hbm.inventory.material.NTMMaterial;

/**
 * Tinkers' Construct stats for NTM metals, plus the NTM materials that only exist for Tinkers' own metals.
 * Pure data, safe to load without Tinkers installed.
 */
public class TinkersMaterials {

	public static final int ID_BASE = 1700;

	public static final List<ToolStats> tools = new ArrayList<>();
	public static final HashMap<NTMMaterial, ToolStats> statsByMat = new HashMap<>();

	/** Tinkers material id for every NTM material that has one, NTM's own and the ones shared with Tinkers (iron, steel...) */
	public static final HashMap<NTMMaterial, Integer> ticIdByMat = new HashMap<>();
	public static final HashMap<Integer, NTMMaterial> matByTicId = new HashMap<>();

	public static NTMMaterial MAT_ARDITE;
	public static NTMMaterial MAT_MANYULLYN;
	public static NTMMaterial MAT_ALUMITE;
	public static NTMMaterial MAT_ALUBRASS;

	public static enum Trait {
		NONE,
		/** hits irradiate the target */
		RADIOACTIVE,
		/** half of all durability loss is ignored */
		STURDY,
		/** slowly mends itself */
		SELF_FORGING,
		/** mines faster under the open sky */
		STARLIT,
		/** hits slow and weaken the target */
		CRUSHING,
		/** flat bonus damage */
		BALLISTIC,
		/** block drops go straight to the inventory */
		MAGNETIC,
		/** extra knockback */
		DENSE,
		/** a head of it never wears out, like NTM's own desh tools */
		UNBREAKABLE
	}

	/*
	 * Smeltery heat ladder. An item melts at its fluid's base temperature (ingots -50, ores +0, blocks +100) and the smeltery
	 * only heats up to the power of its fuel. Lava is 1300, the NTM fuels are in TinkersBridge#registerFuels.
	 */
	/** lava, every common metal */
	public static final int HEAT_LAVA = 900;
	/** diesel (1700): refractory and mid-game alloys */
	public static final int HEAT_DIESEL = 1600;
	/** kerosene (1950) */
	public static final int HEAT_KEROSENE = 1800;
	/** gasoline (2100) melts ingots and ores, blocks need hydrazine (2250) */
	public static final int HEAT_GASOLINE = 2050;
	/** balefire, bloodgas, N-mass tetranol (2650) */
	public static final int HEAT_BALEFIRE = 2500;
	/** nitan, dicyanoacetylene (3050) */
	public static final int HEAT_NITAN = 2900;
	/** highest base temperature lava can melt every shape of, blocks included */
	public static final int LAVA_MAX = 1150;

	private static final HashMap<NTMMaterial, Integer> temperatures = new HashMap<>();

	public static class ToolStats {
		public final NTMMaterial mat;
		public final int id;
		public final int harvestLevel;
		public final int durability;
		/** mining speed x100, as Tinkers wants it */
		public final int speed;
		public final int attack;
		public final float handle;
		public final int reinforced;
		public final float stonebound;
		public final Trait trait;

		public ToolStats(NTMMaterial mat, int offset, int harvestLevel, int durability, int speed, int attack, float handle, int reinforced, float stonebound, Trait trait) {
			this.mat = mat;
			this.id = ID_BASE + offset;
			this.harvestLevel = harvestLevel;
			this.durability = durability;
			this.speed = speed;
			this.attack = attack;
			this.handle = handle;
			this.reinforced = reinforced;
			this.stonebound = stonebound;
			this.trait = trait;
		}
	}

	private static void add(NTMMaterial mat, int offset, int harvest, int durability, int speed, int attack, float handle, int reinforced, float stonebound, Trait trait, int temperature) {
		ToolStats stats = new ToolStats(mat, offset, harvest, durability, speed, attack, handle, reinforced, stonebound, trait);
		tools.add(stats);
		statsByMat.put(mat, stats);
		temperatures.put(mat, temperature);
	}

	private static void heat(int temperature, NTMMaterial... mats) {
		for(NTMMaterial mat : mats) temperatures.put(mat, temperature);
	}

	private static boolean init = false;

	/** Has to run before anything iterates the NTM material list, i.e. right after the config is loaded. */
	public static void init() {
		if(init) return;
		init = true;

		MAT_ARDITE		= makeSmeltable(23_100, new DictFrame("Ardite"),		0xFFC34D, 0x5A1E00, 0xF97128).m();
		MAT_MANYULLYN	= makeSmeltable(23_101, new DictFrame("Manyullyn"),		0xD39BFF, 0x2E0A48, 0xA15CF8).m();
		MAT_ALUMITE		= makeSmeltable(23_102, new DictFrame("Alumite"),		0xFFC4F7, 0x5E2B60, 0xE57EF3).m();
		MAT_ALUBRASS	= makeSmeltable(23_103, new DictFrame("AluminumBrass", "AluminiumBrass"), 0xFFE58A, 0x6D4C12, 0xECC54B).m();

		// Tinkers for reference: iron 2/250/600/2, bronze 2/550/800/2, steel 4/750/1000/4, cobalt 4/800/1400/3, manyullyn 5/1200/900/4
		// harvest 5 is manyullyn, 6 schrabidium, 7 dineutronium
		//		mat				id	harvest	dur		speed	atk	handle	reinf	stone	trait					temp
		add(MAT_MINGRADE,		20,	1,		200,	550,	2,	1.20F,	0,		0F,		Trait.NONE,				600);
		add(MAT_GUNMETAL,		12,	2,		450,	700,	3,	1.20F,	1,		0F,		Trait.BALLISTIC,		700);
		add(MAT_BBRONZE,		13,	3,		650,	850,	3,	1.25F,	1,		0F,		Trait.NONE,				700);
		add(MAT_ABRONZE,		14,	3,		700,	800,	3,	1.25F,	1,		0F,		Trait.NONE,				700);
		add(MAT_ZIRCONIUM,		17,	3,		600,	950,	2,	1.30F,	0,		0F,		Trait.NONE,				HEAT_LAVA);
		add(MAT_TITANIUM,		0,	4,		850,	1100,	3,	1.50F,	1,		0F,		Trait.NONE,				HEAT_LAVA);
		add(MAT_STAINLESS,		19,	4,		950,	1050,	3,	1.40F,	2,		0F,		Trait.STURDY,			1000);
		add(MAT_WEAPONSTEEL,	11,	4,		1000,	950,	5,	1.30F,	2,		0F,		Trait.BALLISTIC,		1050);
		add(MAT_DURA,			10,	4,		1300,	1300,	4,	1.40F,	3,		0F,		Trait.STURDY,			1100);
		add(MAT_BISMUTH,		18,	4,		300,	1600,	2,	0.60F,	0,		-0.5F,	Trait.NONE,				HEAT_LAVA);
		add(MAT_TUNGSTEN,		1,	4,		1100,	750,	4,	1.00F,	2,		0F,		Trait.DENSE,			HEAT_DIESEL);
		add(MAT_TANTALIUM,		21,	4,		950,	1000,	3,	1.30F,	2,		0F,		Trait.NONE,				HEAT_DIESEL);
		add(MAT_CDALLOY,		9,	4,		1300,	1150,	3,	1.50F,	2,		0F,		Trait.NONE,				HEAT_DIESEL);
		add(MAT_TCALLOY,		8,	4,		1400,	1200,	3,	1.60F,	2,		0F,		Trait.STURDY,			HEAT_DIESEL);
		add(MAT_DESH,			2,	5,		1500,	1400,	3,	1.60F,	2,		0F,		Trait.UNBREAKABLE,		HEAT_DIESEL);
		add(MAT_FERRO,			4,	5,		1250,	1100,	5,	1.20F,	2,		0F,		Trait.CRUSHING,			HEAT_DIESEL);
		add(MAT_SATURN,			3,	5,		1700,	1500,	4,	1.70F,	2,		0F,		Trait.SELF_FORGING,		HEAT_DIESEL);
		add(MAT_MAGTUNG,		16,	5,		1600,	950,	5,	1.50F,	2,		0F,		Trait.MAGNETIC,			HEAT_KEROSENE);
		add(MAT_STAR,			5,	5,		2200,	1700,	4,	2.00F,	3,		0F,		Trait.STARLIT,			HEAT_KEROSENE);
		add(MAT_OSMIRIDIUM,		15,	6,		2800,	1900,	5,	2.10F,	3,		0F,		Trait.DENSE,			HEAT_KEROSENE);
		add(MAT_SCHRABIDIUM,	6,	6,		3500,	2300,	6,	2.30F,	3,		0F,		Trait.RADIOACTIVE,		HEAT_GASOLINE);
		add(MAT_CMB,			7,	6,		4500,	2000,	7,	1.80F,	3,		0F,		Trait.CRUSHING,			HEAT_BALEFIRE);
		add(MAT_DNT,			22,	7,		6000,	2800,	8,	2.50F,	3,		0F,		Trait.DENSE,			HEAT_NITAN);

		heat(HEAT_DIESEL, MAT_NIOBIUM, MAT_HAFNIUM, MAT_IRIDIUM, MAT_BSCCO);
		heat(HEAT_KEROSENE, MAT_AUSTRALIUM, MAT_TASMANITE, MAT_AYERITE);
		heat(HEAT_GASOLINE, MAT_SOLINIUM, MAT_SCHRABIDATE, MAT_SCHRARANIUM);
		heat(HEAT_BALEFIRE, MAT_GHIORSIUM);
	}

	/** Base smeltery temperature of an NTM metal, lava melts anything up to {@link #LAVA_MAX} */
	public static int getTemperature(NTMMaterial mat) {
		Integer temp = temperatures.get(mat);
		int t = temp != null ? temp : 600;
		return TinkersConfig.heatTiers ? t : Math.min(t, LAVA_MAX);
	}

	public static Trait getTrait(int ticId) {
		NTMMaterial mat = matByTicId.get(ticId);
		if(mat == null) return Trait.NONE;
		ToolStats stats = statsByMat.get(mat);
		return stats != null ? stats.trait : Trait.NONE;
	}

	public static void link(NTMMaterial mat, int ticId) {
		ticIdByMat.put(mat, ticId);
		matByTicId.put(ticId, mat);
	}

	public static NTMMaterial byName(String name) {
		return Mats.matByName.get(name);
	}
}
