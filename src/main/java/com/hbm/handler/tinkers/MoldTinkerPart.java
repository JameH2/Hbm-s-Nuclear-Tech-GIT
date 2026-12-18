package com.hbm.handler.tinkers;

import java.util.List;

import com.hbm.inventory.material.MaterialShapes;
import com.hbm.inventory.material.NTMMaterial;
import com.hbm.inventory.recipes.anvil.AnvilSmithingMoldAnyMeta;
import com.hbm.inventory.recipes.anvil.AnvilSmithingRecipe;
import com.hbm.items.machine.ItemMold;
import com.hbm.items.machine.ItemMold.Mold;
import com.hbm.lib.RefStrings;
import com.hbm.main.MainRegistry;
import com.hbm.render.icon.TextureAtlasSpriteMoldImprint;
import com.hbm.util.i18n.I18nUtil;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;

/** Foundry mold that casts a Tinkers tool part out of any NTM metal Tinkers knows as a tool material */
public class MoldTinkerPart extends Mold {

	public static final int ID_BASE = 300;

	/** Indices match Tinkers' pattern outputs, the texture names are the ones of Tinkers' default part textures */
	private static final String[][] PARTS = new String[][] {
		{"rod", "_rod"},
		{"pickaxe_head", "_pickaxe_head"},
		{"shovel_head", "_shovel_head"},
		{"axe_head", "_axe_head"},
		{"sword_blade", "_sword_blade"},
		{"wide_guard", "_large_guard"},
		{"hand_guard", "_medium_guard"},
		{"crossbar", "_crossbar"},
		{"binding", "_binding"},
		{"frypan_head", "_frypan_head"},
		{"sign_head", "_battlesign_head"},
		{"knife_blade", "_knife_blade"},
		{"chisel_head", "_chisel_head"},
		{"tough_rod", "_toughrod"},
		{"tough_binding", "_toughbind"},
		{"large_plate", "_largeplate"},
		{"broad_axe_head", "_lumberaxe_head"},
		{"scythe_head", "_scythe_head"},
		{"excavator_head", "_excavator_head"},
		{"large_sword_blade", "_large_sword_blade"},
		{"hammer_head", "_hammer_head"}
	};

	/** Tinkers' default pattern costs in half ingots, used when Tinkers is absent so old mold stacks keep their capacity */
	private static final int[] DEFAULT_COSTS = new int[] {1, 2, 2, 2, 2, 1, 1, 1, 1, 2, 2, 1, 1, 6, 6, 16, 16, 16, 16, 16, 16};

	public final int partIndex;
	public final String texture;

	public MoldTinkerPart(int partIndex, int size) {
		super(ID_BASE + partIndex, size, "tic_" + PARTS[partIndex][0]);
		this.partIndex = partIndex;
		this.texture = PARTS[partIndex][1];
	}

	/**
	 * Without Tinkers, or with the molds turned off, the molds stay registered but hidden and inert, so mold stacks from a world
	 * that had them keep their id instead of falling back to the nugget mold. The foundry refuses to pour into a mold without output.
	 */
	public static void registerAll(ItemMold item) {
		boolean loaded = TinkersCompat.moldsActive();
		for(int i = 0; i < PARTS.length; i++) {
			if(loaded && TinkersBridge.getPart(i, 2) == null) continue;
			MoldTinkerPart mold = new MoldTinkerPart(i, 0);
			// over 100 large custom shapes in hbmShapes.json would reach these ids, those keep theirs
			if(ItemMold.moldById.containsKey(mold.id)) {
				MainRegistry.logger.warn("[NTM x Tinkers] Mold id " + mold.id + " is already taken, skipping the " + mold.name + " mold");
				continue;
			}
			int cost = mold.getHalfIngots();
			if(cost <= 0) continue;
			// anything from three ingots up goes into the basin
			mold.size = cost >= 6 ? 1 : 0;
			mold.hidden = !loaded;
			item.registerMold(mold);
		}
	}

	private int getHalfIngots() {
		return TinkersCompat.moldsActive() ? TinkersBridge.getPatternCost(partIndex) : DEFAULT_COSTS[partIndex];
	}

	public static void registerSmithing(List<AnvilSmithingRecipe> recipes) {
		for(Mold mold : ItemMold.molds) {
			if(!(mold instanceof MoldTinkerPart)) continue;
			// any part of the right shape imprints the mold, iron is just what NEI shows
			ItemStack demo = TinkersBridge.getPart(((MoldTinkerPart) mold).partIndex, 2);
			if(demo != null) recipes.add(new AnvilSmithingMoldAnyMeta(mold.id, demo));
		}
	}

	@Override
	public ItemStack getOutput(NTMMaterial mat) {
		if(!TinkersCompat.moldsActive()) return null;
		Integer id = TinkersMaterials.ticIdByMat.get(mat);
		if(id == null) return null;
		return TinkersBridge.getPart(partIndex, id);
	}

	@Override
	public int getCost() {
		return getHalfIngots() * MaterialShapes.INGOT.q(1) / 2;
	}

	@Override
	public String getTitle() {
		return I18nUtil.resolveKey("shape.tic_" + PARTS[partIndex][0]) + " x1";
	}

	@Override
	@SideOnly(Side.CLIENT)
	public IIcon registerIcon(IIconRegister reg) {
		if(!(reg instanceof TextureMap)) return super.registerIcon(reg);
		String name = RefStrings.MODID + ":mold_tic-" + this.name;
		TextureAtlasSpriteMoldImprint sprite = new TextureAtlasSpriteMoldImprint(name, "tinker:textures/items/parts/" + texture + ".png");
		((TextureMap) reg).setTextureEntry(name, sprite);
		return sprite;
	}
}
