package com.hbm.tileentity.machine;

import api.hbm.redstoneoverradio.IRORInteractive;
import api.hbm.redstoneoverradio.IRORValueProvider;
import api.hbm.redstoneoverradio.RORFunctionException;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.hbm.dim.trait.CBT_Atmosphere;
import com.hbm.handler.CompatHandler;
import com.hbm.handler.ThreeInts;
import com.hbm.handler.atmosphere.AtmosphereBlob;
import com.hbm.handler.atmosphere.ChunkAtmosphereManager;
import com.hbm.handler.atmosphere.IAtmosphereProvider;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.main.MainRegistry;
import com.hbm.module.portmanager.ModulePortManFluidAdaptive;
import com.hbm.module.portmanager.ModulePortManPower;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.TilePort.PortDef;
import com.hbm.tileentity.TilePortShapes;
import com.hbm.util.RORFluidUtil;

import api.hbm.fluidmk2.IFluidStandardReceiverMK2;
import cpw.mods.fml.common.Optional;
import io.netty.buffer.ByteBuf;
import li.cil.oc.api.machine.Arguments;
import li.cil.oc.api.machine.Callback;
import li.cil.oc.api.machine.Context;
import li.cil.oc.api.network.SimpleComponent;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

@Optional.InterfaceList({@Optional.Interface(iface = "li.cil.oc.api.network.SimpleComponent", modid = "OpenComputers")})
public class TileEntityAirPump extends TileEntityMachineBase implements IFluidStandardReceiverMK2, IAtmosphereProvider, SimpleComponent, CompatHandler.OCComponent, IRORValueProvider, IRORInteractive {

	private int onTicks = 0;
	private boolean registered = false;

	// Bubble registration wait, so it has time to fill out the bubble before running (for recovering fill in a chunk that just loaded)
	private int recovering = 0;

	// Tile initialisation wait, for systems that run too fast and finish bubbling before chunks have time to load
	private int registerWait = 10;

	private AtmosphereBlob currentBlob;
	private int airFill = 0; // How many blocks are filled with air in the blob
	private int wasteFill = 0; // How many air blocks worth of waste gas has been produced
	private int bonusFill = 0; // How much waste gas has been returned, is consumed before the tank

	public FluidTank tank;

	private Random rand = new Random();

	// Used for synchronizing printable info
	public CBT_Atmosphere currentAtmosphere;

	private TileEntityAirScrubber scrubber;

	protected ModulePortManFluidAdaptive moduleFluidPorts;

	public TileEntityAirPump() {
		super(1);
		tank = new FluidTank(Fluids.OXYGEN, 16000);

		moduleFluidPorts = new ModulePortManFluidAdaptive(this).setInputTanks(getReceivingTanks());
	}
	
	protected PortDef[] cachedPorts;
	public PortDef[] getPorts() { if(cachedPorts == null) cachedPorts = TilePortShapes.around(xCoord, yCoord, zCoord); return cachedPorts; }

	@Override
	public World getWorld() {
		return worldObj;
	}

	public void spawnParticles() {

		if(worldObj.getTotalWorldTime() % 2 == 0) {
			NBTTagCompound data = new NBTTagCompound();
			data.setString("type", "tower");
			data.setFloat("lift", 0.1F);
			data.setFloat("base", 0.3F);
			data.setFloat("max", 1F);
			data.setInteger("life", 20 + worldObj.rand.nextInt(20));
			data.setInteger("color",tank.getTankType().getColor());

			data.setDouble("posX", xCoord + 0.5 + worldObj.rand.nextDouble() - 0.5);
			data.setDouble("posZ", zCoord + 0.5 + worldObj.rand.nextDouble() -0.5);
			data.setDouble("posY", yCoord + 1);

			MainRegistry.proxy.effectNT(data);

		}
	}

	@Override
	public void updateEntity() {
		if(!worldObj.isRemote) {
			moduleFluidPorts.update(getPorts());

			if(onTicks > 0) onTicks--;
			if(registerWait > 0) registerWait--;

			if(tank.getFill() + bonusFill >= 20) {
				onTicks = 20;

				if(registerWait > 0) {
					// do nothing
				} else if(!registered) {
					ChunkAtmosphereManager.proxy.registerAtmosphere(this);
					registered = true;

					if(airFill > 1) {
						recovering = 100;
					}
				} else if(recovering > 0) {
					recovering--;
					if(currentBlob != null) {
						recovering = 0;
					}
				} else {
					if(currentBlob != null) {
						int size = currentBlob.getBlobSize();
						if(size != 0) {
							if(airFill > size) airFill = size;
							if(wasteFill > size) wasteFill = size;

							// Fill the blob from the tank, 1mB per block
							int toFill = Math.min(size - airFill, 20);
							airFill += toFill;

							// Fill to the brim, and then trickle randomly afterwards
							if(toFill > 0) {
								consumeFromTank(toFill);
							} else if(rand.nextBoolean()) {
								consumeFromTank(1);
								wasteFill++;
							}

							// Fill scrubbers with waste gas
							if(scrubber != null && scrubber.isLoaded && !scrubber.isInvalid()) {
								int toScrub = MathHelper.clamp_int(wasteFill, 0, 20);
								int scrubbed = scrubber.scrub(toScrub);
								wasteFill -= scrubbed;
							}
						} else {
							currentBlob = null;
						}
					}

					if(currentBlob == null) {
						// Venting to vacuum
						consumeFromTank(20);
						airFill = 0;
						wasteFill = 0;
					}
				}
			} else {
				if(registered) {
					ChunkAtmosphereManager.proxy.unregisterAtmosphere(this);
					registered = false;
					currentBlob = null;
					airFill = 0;
					wasteFill = 0;
				}
			}

			if(worldObj.getTotalWorldTime() % 5 == 0) {
				currentAtmosphere = ChunkAtmosphereManager.proxy.getAtmosphere(worldObj, xCoord, yCoord, zCoord);
			}

			this.networkPackNT(100);

		} else {
			if(onTicks > 0) {
				this.spawnParticles();
			}
		}
	}

	private void consumeFromTank(int amount) {
		int bonusConsumption = MathHelper.clamp_int(amount, 0, bonusFill);
		bonusFill -= bonusConsumption;
		amount -= bonusConsumption;

		tank.setFill(tank.getFill() - amount);
	}

	@Override
	public void invalidate() {
		super.invalidate();
		this.moduleFluidPorts.destroy();

		if(registered) {
			ChunkAtmosphereManager.proxy.unregisterAtmosphere(this);
			registered = false;
		}
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeInt(onTicks);
		buf.writeInt(airFill);
		buf.writeInt(wasteFill);
		buf.writeInt(bonusFill);
		tank.serialize(buf);

		if(currentAtmosphere != null) {
			buf.writeBoolean(true);
			currentAtmosphere.writeToBytes(buf);
		} else {
			buf.writeBoolean(false);
		}
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		onTicks = buf.readInt();
		airFill = buf.readInt();
		wasteFill = buf.readInt();
		bonusFill = buf.readInt();
		tank.deserialize(buf);

		if(buf.readBoolean()) {
			currentAtmosphere = new CBT_Atmosphere();
			currentAtmosphere.readFromBytes(buf);
		} else {
			currentAtmosphere = null;
		}
	}

	// I WILL GET THAT ART :contempt:
	@Override
	@Optional.Method(modid = "OpenComputers")
	public String getComponentName() {
		return "ntm_atmospheric_vent";
	}

	@Callback(direct = true)
	@Optional.Method(modid = "OpenComputers")
	public Object[] getAtmosphereDetails(Context context, Arguments args) {
		List<Object[]> fluids = new ArrayList<>();
		if(currentAtmosphere != null && currentAtmosphere.fluids != null && currentAtmosphere.fluids.size() != 0) {
			for (CBT_Atmosphere.FluidEntry fluid : currentAtmosphere.fluids) {
				fluids.add(new Object[]{fluid.fluid.getName(), fluid.pressure});
			}
		} else {
			// If there is no atmosphere, return that it's a vacuum.
			return new Object[] {"VACUUM"};
		}
		/* the return format should look something like the following:
			{{fluid_1_name, fluid_1_pressure},
			{fluid_2_name, fluid_2_pressure}}
		 */
		return fluids.toArray();
	}

	@Callback(direct = true)
	@Optional.Method(modid = "OpenComputers")
	public Object[] getFluid(Context context, Arguments args) {
		return new Object[] {tank.getFill(), tank.getMaxFill()};
	}

	@Callback(direct = true)
	@Optional.Method(modid = "OpenComputers")
	public Object[] isSealed(Context context, Arguments args) {
		return new Object[] {hasSeal()};
	}

	// alright so I'm NOT going to define the `methods()` and `invoke()` functions
	// (they are reserved for blocks with proxies)

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		tank.readFromNBT(nbt, "at");
		airFill = nbt.getInteger("fill");
		wasteFill = nbt.getInteger("waste");
		bonusFill = nbt.getInteger("bonus");
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		tank.writeToNBT(nbt, "at");
		nbt.setInteger("fill", airFill);
		nbt.setInteger("waste", wasteFill);
		nbt.setInteger("bonus", bonusFill);
	}

	@Override
	public FluidTank[] getAllTanks() {
		return new FluidTank[] {tank};
	}

	@Override
	public FluidTank[] getReceivingTanks() {
		return new FluidTank[] {tank};
	}
	@Override
	public String getName() {
		return "container.atmosphereVent";
	}


	@Override
	public int getMaxBlobRadius() {
		return 256;
	}

	@Override
	public ThreeInts getRootPosition() {
		return new ThreeInts(xCoord, yCoord, zCoord);
	}

	@Override
	public FluidType getFluidType() {
		return tank.getTankType();
	}

	@Override
	public double getFluidPressure() {
		if(currentBlob == null || currentBlob.getBlobSize() == 0) return 0;

		return ((double)airFill / (double)currentBlob.getBlobSize()) * 0.2;
	}

	public boolean hasSeal() {
		return airFill > 1;
	}

	@Override
	public void onBlobCreated(AtmosphereBlob blob) {
		currentBlob = blob;
	}

	@Override
	public void consume(int amount) {
		airFill -= amount;
		wasteFill += amount;
		if(airFill < 1) airFill = 1;
	}

	@Override
	public void produce(int amount) {
		int produced = MathHelper.clamp_int(amount, 0, wasteFill);
		bonusFill += produced;
		wasteFill -= produced;
	}

	public boolean isRecycling() {
		return bonusFill > 0;
	}

	public boolean registerScrubber(TileEntityAirScrubber scrubber) {
		if(!this.isLoaded || this.isInvalid()) return false;
		if(tank.getTankType() != Fluids.OXYGEN) return false;
		if(this.scrubber == scrubber) return true;
		if(this.scrubber != null && this.scrubber.isLoaded && !this.scrubber.isInvalid() && this.scrubber.canOperate()) return false;
		this.scrubber = scrubber;
		return true;
	}


	@Override
	public String[] getFunctionInfo() {
		String[] info = new String[] {
				RORFluidUtil.SET_FLUID_INFO,
		};
		info = RORFluidUtil.addSingleTankInfo(info);
		return info;
	}

	@Override
	public String provideRORValue(String name) {
		String fluidValue = RORFluidUtil.getSingleTankValue(name, tank);
		if(fluidValue != null) return fluidValue;

		return null;
	}

	@Override
	public String runRORFunction(String name, String[] params) {
		if(RORFluidUtil.SET_FLUID.equals(name)) {
			if(RORFluidUtil.setFluid(tank, params, type -> {
				RORFluidUtil.requireGas(type);
				// Atmosphere and recycling amounts share the tank's fluid type.
				if(airFill > 0 || bonusFill > 0 || wasteFill > 0)
					throw new RORFunctionException("Exception: Atmosphere And Recycling Must Be Empty");
			})) {
				this.markDirty();
				if(worldObj != null) worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
			}
			return null;
		}
		return null;
	}

	@Override
	public void onChunkUnload() {
		super.onChunkUnload();
		this.moduleFluidPorts.destroy();
	}
}
