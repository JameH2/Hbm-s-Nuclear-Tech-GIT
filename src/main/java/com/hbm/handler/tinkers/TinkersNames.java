package com.hbm.handler.tinkers;

import java.util.Locale;
import java.util.Random;

import com.hbm.inventory.material.Mats;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;
import tconstruct.library.util.IToolPart;

/** Tinkers items with a dineutronium head or made of dineutronium get the same garbled names as NTM's dineutronium armor */
public class TinkersNames {

	private static final String VOWELS = "aeiouаеиоуыэюя";

	public static String toolName(ItemStack stack, String name) {
		if(name == null || stack == null || !stack.hasTagCompound()) return name;
		NBTTagCompound tags = stack.getTagCompound().getCompoundTag("InfiTool");
		if(!tags.hasKey("Head") || !isDNT(tags.getInteger("Head"))) return name;
		return garble(name, stack.getItem().getClass().getName().hashCode());
	}

	public static String partName(ItemStack stack, String name) {
		if(name == null || stack == null || !(stack.getItem() instanceof IToolPart)) return name;
		if(!isDNT(((IToolPart) stack.getItem()).getMaterialID(stack))) return name;
		return garble(name, stack.getItem().getClass().getName().hashCode() * 31 + stack.getItem().getUnlocalizedName().hashCode());
	}

	private static boolean isDNT(int ticId) {
		return TinkersMaterials.matByTicId.get(ticId) == Mats.MAT_DNT;
	}

	/** Mangles the material's word in the name, the same way for every item of one kind, and lowercases everything */
	private static String garble(String name, long seed) {
		String lower = name.toLowerCase(Locale.ROOT);
		String mat = StatCollector.translateToLocal(Mats.MAT_DNT.getUnlocalizedName()).toLowerCase(Locale.ROOT);
		// Russian names decline the material, so match its stem
		String stem = mat.length() > 6 ? mat.substring(0, mat.length() - 2) : mat;
		int start = lower.indexOf(stem);
		int end;
		if(start >= 0) {
			end = start;
			while(end < lower.length() && Character.isLetter(lower.charAt(end))) end++;
		} else {
			start = 0;
			end = lower.indexOf(' ');
			if(end < 0) end = lower.length();
		}
		return lower.substring(0, start) + mangle(lower.substring(start, end), seed) + lower.substring(end);
	}

	private static String mangle(String word, long seed) {
		if(word.length() < 4) return word;
		Random rand = new Random(seed);
		StringBuilder sb = new StringBuilder(word);

		for(int i = 0; i < 2 + rand.nextInt(2); i++) {
			int pos = 1 + rand.nextInt(sb.length() - 2);
			switch(rand.nextInt(4)) {
			case 0: // swap two letters
				char c = sb.charAt(pos);
				sb.setCharAt(pos, sb.charAt(pos + 1));
				sb.setCharAt(pos + 1, c);
				break;
			case 1: // wrong vowel
				int v = vowelNear(sb, pos);
				if(v >= 0) sb.setCharAt(v, otherVowel(sb.charAt(v), rand));
				break;
			case 2: // extra vowel
				sb.insert(pos, otherVowel(sb.charAt(pos), rand));
				break;
			case 3: // lost letter
				if(sb.length() > 6) sb.deleteCharAt(pos);
				break;
			}
		}

		if(sb.toString().equals(word)) sb.insert(1, otherVowel(word.charAt(1), rand));
		return sb.toString();
	}

	private static int vowelNear(StringBuilder sb, int from) {
		for(int i = from; i < sb.length() - 1; i++) if(VOWELS.indexOf(sb.charAt(i)) >= 0) return i;
		for(int i = from; i > 0; i--) if(VOWELS.indexOf(sb.charAt(i)) >= 0) return i;
		return -1;
	}

	private static char otherVowel(char near, Random rand) {
		boolean cyrillic = Character.UnicodeBlock.of(near) == Character.UnicodeBlock.CYRILLIC;
		String set = cyrillic ? "аеиоуыэюя" : "aeiou";
		char c;
		do c = set.charAt(rand.nextInt(set.length())); while(c == near);
		return c;
	}
}
