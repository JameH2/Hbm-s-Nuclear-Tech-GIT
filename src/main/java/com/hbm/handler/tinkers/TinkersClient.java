package com.hbm.handler.tinkers;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.hbm.config.TinkersConfig;
import com.hbm.handler.tinkers.TinkersMaterials.ToolStats;
import com.hbm.handler.tinkers.TinkersMaterials.Trait;
import com.hbm.handler.tinkers.TinkersModifiers.HarvestAbility;
import com.hbm.handler.tinkers.TinkersModifiers.WeaponMod;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.material.NTMMaterial;
import com.hbm.items.ModItems;
import com.hbm.lib.RefStrings;
import com.hbm.main.MainRegistry;
import com.hbm.render.icon.RGBMutatorInterpolatedComponentRemap;
import com.hbm.render.icon.TextureAtlasSpriteMutatable;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import mantle.books.BookData;
import mantle.books.BookDataStore;
import mantle.lib.client.MantleClientRegistry;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.oredict.OreDictionary;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import tconstruct.library.crafting.ToolBuilder;
import tconstruct.library.tools.ToolCore;
import tconstruct.library.util.HarvestLevels;
import tconstruct.tools.TinkerTools;

/** Molten metal textures, plus tooltips on the NTM items that work as Tinkers modifiers */
@SideOnly(Side.CLIENT)
public class TinkersClient {

	@SubscribeEvent
	public void onTooltip(ItemTooltipEvent event) {
		if(event.itemStack == null) return;
		Item item = event.itemStack.getItem();

		if(item instanceof ToolCore && TinkersToolTraits.hasUnbreakableHead(event.itemStack)) {
			event.toolTip.add(EnumChatFormatting.LIGHT_PURPLE + StatCollector.translateToLocal("hbm.tinkers.unbreakable"));
		}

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

	/** One stats page per NTM tool material in Materials and You, right after Tinkers' own materials */
	public static void addManualPages() {
		BookData book = BookDataStore.getBookfromName("TConstruct", "tconstruct.manual.toolstation");
		Document doc = book != null ? book.getDoc() : null;
		if(doc == null) return;

		NodeList pages = doc.getElementsByTagName("page");
		Element last = null;
		for(int i = 0; i < pages.getLength(); i++) {
			Element page = (Element) pages.item(i);
			if("materialstats".equals(page.getAttribute("type"))) last = page;
		}
		if(last == null) return;

		List<Element> added = new ArrayList<>();
		for(ToolStats stats : TinkersMaterials.tools) {
			if(!TinkersBridge.ownToolMats.contains(stats.mat)) continue;
			Element page = materialPage(doc, stats);
			if(page != null) added.add(page);
		}

		Node next = last.getNextSibling();
		for(Element page : added) last.getParentNode().insertBefore(page, next);

		// the book shows two pages at once, keep the modifier chapter starting on the left
		if(added.size() % 2 == 1) {
			Element after = added.get(added.size() - 1);
			Node sibling = after.getNextSibling();
			while(sibling != null && !(sibling instanceof Element)) sibling = sibling.getNextSibling();
			if(sibling != null && "blank".equals(((Element) sibling).getAttribute("type"))) {
				sibling.getParentNode().removeChild(sibling);
			} else {
				Element blank = doc.createElement("page");
				blank.setAttribute("type", "blank");
				after.getParentNode().insertBefore(blank, after.getNextSibling());
			}
		}

		MainRegistry.logger.info("[NTM x Tinkers] Added " + added.size() + " material pages to Materials and You");
	}

	private static Element materialPage(Document doc, ToolStats stats) {
		NTMMaterial mat = stats.mat;
		ItemStack ingot = null;
		for(String name : mat.names) {
			List<ItemStack> ores = OreDictionary.getOres("ingot" + name);
			if(!ores.isEmpty()) {
				ingot = ores.get(0).copy();
				if(ingot.getItemDamage() == OreDictionary.WILDCARD_VALUE) ingot.setItemDamage(0);
				break;
			}
		}
		if(ingot == null) return null;

		String key = "hbm_" + mat.names[0].toLowerCase(Locale.US);
		MantleClientRegistry.registerManualIcon(key + "_ingot", ingot);
		ItemStack pick = ToolBuilder.instance.buildTool(new ItemStack(TinkerTools.pickaxeHead, 1, stats.id), new ItemStack(TinkerTools.toolRod, 1, stats.id), new ItemStack(TinkerTools.binding, 1, stats.id), "");
		MantleClientRegistry.registerManualIcon(key + "_pick", pick != null ? pick : ingot);

		StringBuilder text = new StringBuilder();
		if(TinkersConfig.materialTraits && stats.trait != Trait.NONE) text.append(StatCollector.translateToLocal("hbm.tinkers.book.trait." + stats.trait.name().toLowerCase(Locale.US))).append("\n");
		text.append(TinkersBridge.fluidByMat.containsKey(mat) ? StatCollector.translateToLocalFormatted("hbm.tinkers.book.heat", fuelName(mat)) : StatCollector.translateToLocal("hbm.tinkers.book.foundry"));

		Element page = doc.createElement("page");
		page.setAttribute("type", "materialstats");
		child(doc, page, "title", mat.getLocalizedName());
		child(doc, page, "icon", key + "_pick");
		child(doc, page, "toolmaterial", mat.names[0]);
		child(doc, page, "text", text.toString());
		// MaterialPage reads the second child node of <material>, the whitespace before <main> is the first
		Element material = doc.createElement("material");
		material.appendChild(doc.createTextNode("\n "));
		child(doc, material, "main", key + "_ingot");
		page.appendChild(material);
		return page;
	}

	private static void child(Document doc, Element parent, String tag, String text) {
		Element e = doc.createElement(tag);
		e.setTextContent(text);
		parent.appendChild(e);
	}

	private static String fuelName(NTMMaterial mat) {
		int temp = TinkersMaterials.getTemperature(mat);
		if(temp <= TinkersMaterials.LAVA_MAX) return FluidRegistry.LAVA.getLocalizedName();
		if(temp <= TinkersMaterials.HEAT_DIESEL) return Fluids.DIESEL.getLocalizedName();
		if(temp <= TinkersMaterials.HEAT_KEROSENE) return Fluids.KEROSENE.getLocalizedName();
		if(temp <= TinkersMaterials.HEAT_GASOLINE) return Fluids.GASOLINE.getLocalizedName();
		if(temp <= TinkersMaterials.HEAT_BALEFIRE) return Fluids.BALEFIRE.getLocalizedName();
		return Fluids.NITAN.getLocalizedName();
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
