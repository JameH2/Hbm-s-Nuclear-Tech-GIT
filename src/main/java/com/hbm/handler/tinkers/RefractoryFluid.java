package com.hbm.handler.tinkers;

import net.minecraft.util.StatCollector;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

/** Molten fireclay, melted in the Tinkers smeltery and cast into NTM's firebricks */
public class RefractoryFluid extends Fluid {

	public static final int COLOR = 0xD9804A;
	/** smeltery temperature, low enough for lava */
	public static final int MELTING = 700;

	public RefractoryFluid() {
		super("hbm.refractory");
		this.setDensity(2500);
		this.setViscosity(8000);
		this.setTemperature(MELTING + 300);
		this.setLuminosity(10);
	}

	@Override
	public int getColor() {
		return COLOR;
	}

	@Override
	public String getLocalizedName() {
		return StatCollector.translateToLocal("hbm.tinkers.refractory");
	}

	@Override
	public String getLocalizedName(FluidStack stack) {
		return getLocalizedName();
	}
}
