package com.hbm.util.i18n;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.hbm.main.MainRegistry;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.nbt.NBTTagCompound;

public class I18nUtil {
	public static final String ITEM_NAME_KEY = "hbmI18nName";
	public static final String ITEM_LORE_KEY = "hbmI18nLore";

	// keys that were renamed after being written to item NBT
	private static final Map<String, String> LEGACY_STORED_KEYS = new HashMap<String, String>();

	static {
		LEGACY_STORED_KEYS.put("item.meteorite.star_blaster", "item.meteorite.starBlaster");
		LEGACY_STORED_KEYS.put("missile.preset.lil_bub", "missile.preset.lilBub");
		LEGACY_STORED_KEYS.put("missile.preset.long_boy", "missile.preset.longBoy");
		LEGACY_STORED_KEYS.put("missile.preset.uncle_kim", "missile.preset.uncleKim");
		LEGACY_STORED_KEYS.put("missile.preset.trotty_toy_rocket", "missile.preset.trottyRocket");
		LEGACY_STORED_KEYS.put("missile.preset.stealthy_shark", "missile.preset.stealthyShark");
		LEGACY_STORED_KEYS.put("missile.preset.polite_lad", "missile.preset.politeLad");
		LEGACY_STORED_KEYS.put("missile.preset.nerv_leftover_missile", "missile.preset.nervMissile");
		LEGACY_STORED_KEYS.put("missile.preset.auntie_blackjack", "missile.preset.auntieBlackjack");
		LEGACY_STORED_KEYS.put("missile.preset.hightower_missile", "missile.preset.hightowerMissile");
		LEGACY_STORED_KEYS.put("bobmazon.offer.lead_pipe", "bobmazon.offer.leadPipe");
		LEGACY_STORED_KEYS.put("item.kit_custom.fusion_man.name", "item.kit_custom.fusionMan.name");
		LEGACY_STORED_KEYS.put("item.kit_custom.fusion_man.lore", "item.kit_custom.fusionMan.lore");
	}

	private static final Map<String, EnumChatFormatting> STORED_NAME_COLORS = new HashMap<String, EnumChatFormatting>();

	static {
		STORED_NAME_COLORS.put("item.meteorite.starBlaster", EnumChatFormatting.BLUE);
		STORED_NAME_COLORS.put("missile.preset.lilBub", EnumChatFormatting.DARK_PURPLE);
		STORED_NAME_COLORS.put("missile.preset.longBoy", EnumChatFormatting.DARK_PURPLE);
		STORED_NAME_COLORS.put("missile.preset.uncleKim", EnumChatFormatting.DARK_PURPLE);
		STORED_NAME_COLORS.put("missile.preset.stealthyShark", EnumChatFormatting.DARK_PURPLE);
		STORED_NAME_COLORS.put("missile.preset.politeLad", EnumChatFormatting.DARK_PURPLE);
		STORED_NAME_COLORS.put("missile.preset.nervMissile", EnumChatFormatting.DARK_PURPLE);
		STORED_NAME_COLORS.put("missile.preset.trottyRocket", EnumChatFormatting.GREEN);
		STORED_NAME_COLORS.put("missile.preset.hightowerMissile", EnumChatFormatting.GREEN);
		STORED_NAME_COLORS.put("missile.preset.auntieBlackjack", EnumChatFormatting.RED);
	}

	public static String getStoredName(ItemStack stack) {
		String key = getStoredKey(stack, ITEM_NAME_KEY);
		EnumChatFormatting color = STORED_NAME_COLORS.get(key);
		return color != null ? color + resolveKey(key) + EnumChatFormatting.RESET : resolveKey(key);
	}

	public static String getStoredKey(ItemStack stack, String tag) {
		String key = stack.getTagCompound().getString(tag);
		String current = LEGACY_STORED_KEYS.get(key);
		return current != null ? current : key;
	}

	public static final int STANDARD_AUTOBREAK = 225;
	

	/**
	 * Simple wrapper for I18n, for consistency
	 * @param s
	 * @param args
	 * @return
	 */
	public static String resolveKey(String s, Object... args) {	return MainRegistry.proxy.getI18n().resolveKey(s, args); }
	public static String format(String s, Object... args) {		return MainRegistry.proxy.getI18n().resolveKey(s, args); } //alias

	public static ItemStack setItemName(ItemStack stack, String key) {
		if(!stack.hasTagCompound()) stack.setTagCompound(new NBTTagCompound());
		stack.getTagCompound().setString(ITEM_NAME_KEY, key);
		return stack;
	}

	/**
	 * Wrapper for I18n but cuts up the result using NTM's line break character ($)
	 * @param s
	 * @param args
	 * @return
	 */
	public static String[] resolveKeyArray(String s, Object... args) {
		return MainRegistry.proxy.getI18n().resolveKeyArray(s, args);
	}

	/**
	 * The same as autoBreak, but it also respects NTM's break character ($) for manual line breaking in addition to the automatic ones
	 * @param fontRenderer
	 * @param text
	 * @param width
	 * @return
	 */
	public static List<String> autoBreakWithParagraphs(Object fontRenderer, String text, int width) {
		return MainRegistry.proxy.getI18n().autoBreakWithParagraphs(fontRenderer, text, width);
	}

	/**
	 * Turns one string into a list of strings, cutting sentences up to fit within the defined width if they were rendered in a GUI
	 * @param fontRenderer
	 * @param text
	 * @param width
	 * @return
	 */
	public static List<String> autoBreak(Object fontRenderer, String text, int width) {
		return MainRegistry.proxy.getI18n().autoBreak(fontRenderer, text, width);
	}
}
