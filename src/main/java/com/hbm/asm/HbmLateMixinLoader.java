package com.hbm.asm;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.gtnewhorizon.gtnhmixins.ILateMixinLoader;
import com.gtnewhorizon.gtnhmixins.LateMixin;

@LateMixin
public class HbmLateMixinLoader implements ILateMixinLoader {

	@Override
	public String getMixinConfig() {
		return "mixins.hbm.late.json";
	}

	@Override
	public List<String> getMixins(Set<String> loadedMods) {
		List<String> mixins = new ArrayList<>();
		if(loadedMods.contains("StorageDrawers")) mixins.add("MixinTileEntityDrawers");
		if(loadedMods.contains("TConstruct")) {
			mixins.add("MixinToolCore");
			mixins.add("MixinDynamicToolPart");
		}
		return mixins;
	}
}
