package com.hbm.handler.tinkers;

import com.hbm.inventory.material.NTMMaterial;

import net.minecraft.util.StatCollector;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

/** A molten NTM metal as a Forge fluid, so Tinkers' smeltery, casting table and tanks can hold it */
public class NTMMoltenFluid extends Fluid {

	public final NTMMaterial mat;

	public NTMMoltenFluid(String name, NTMMaterial mat) {
		super(name);
		this.mat = mat;
		this.setDensity(3000);
		this.setViscosity(6000);
		this.setTemperature(TinkersMaterials.getTemperature(mat) + 300);
		this.setLuminosity(12);
	}

	@Override
	public int getColor() {
		return mat.moltenColor;
	}

	@Override
	public String getLocalizedName() {
		return StatCollector.translateToLocalFormatted("hbm.tinkers.molten", mat.getLocalizedName());
	}

	@Override
	public String getLocalizedName(FluidStack stack) {
		return getLocalizedName();
	}
}
