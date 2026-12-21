package com.hbm.tileentity.machine;

import java.util.ArrayList;
import java.util.List;
import java.util.Stack;
import java.util.stream.IntStream;

import com.hbm.blocks.ModBlocks;
import com.hbm.dim.CelestialBody;
import com.hbm.dim.SolarSystem;
import com.hbm.dim.orbit.OrbitalStation;
import com.hbm.entity.missile.EntityRideableRocket;
import com.hbm.entity.missile.EntityRideableRocket.RocketState;
import com.hbm.handler.CompatHandler;
import com.hbm.handler.RocketStruct;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.inventory.fluid.trait.FT_Rocket;
import com.hbm.items.weapon.ItemCustomRocket;
import com.hbm.module.portmanager.ModulePortManFluidAdaptive;
import com.hbm.tileentity.TileEntityMachineBase;
import com.hbm.tileentity.TilePort.PortDef;

import api.hbm.fluidmk2.IFluidStandardReceiverMK2;
import cpw.mods.fml.common.Optional;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import li.cil.oc.api.machine.Arguments;
import li.cil.oc.api.machine.Callback;
import li.cil.oc.api.machine.Context;
import li.cil.oc.api.network.SimpleComponent;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.common.util.ForgeDirection;

@Optional.InterfaceList({@Optional.Interface(iface = "li.cil.oc.api.network.SimpleComponent", modid = "OpenComputers")})
public class TileEntityOrbitalStation extends TileEntityMachineBase implements IFluidStandardReceiverMK2, SimpleComponent, CompatHandler.OCComponent {

	private OrbitalStation station;
	private EntityRideableRocket docked;

	private FluidTank[] tanks;

	public boolean isReserved = false;

	// Client synced state information
	public boolean hasDocked = false;
	public boolean hasRider = false;
	public boolean needsFuel = false;
	public boolean hasFuel = false;

	public float rot;
	public float prevRot;

	protected ModulePortManFluidAdaptive moduleFluidPorts;

	public TileEntityOrbitalStation() {
		super(16);
		tanks = new FluidTank[1];
		tanks[0] = new FluidTank(Fluids.HYDRAZINE, 16_000);

		moduleFluidPorts = new ModulePortManFluidAdaptive(this).setInputTanks(getReceivingTanks());
	}

	@Override
	public String getName() {
		return "container.orbitalStation";
	}

	@Override
	public void updateEntity() {
		if(!CelestialBody.inOrbit(worldObj)) return;

		if(!worldObj.isRemote) {
			moduleFluidPorts.update(getPorts());

			// Station TEs handle syncing information about the current orbital parameters to players on the station
			station = OrbitalStation.getStationFromPosition(xCoord, zCoord);

			if(isCore()) station.update(worldObj);
			station.addPort(this);

			if(docked != null && docked.isReusable()) {
				int fillRequirement = getFillRequirement(false); // Use higher fill requirement for tank sizing

				// Update tank sizes based on fuel requirement, preserving existing fills
				for(FluidTank tank : tanks) {
					tank.changeTankSize(Math.max(fillRequirement, tank.getFill()));
				}
			}

			if(docked != null && (docked.isDead || docked.getState() == RocketState.UNDOCKING)) {
				// Drain tanks only upon successful undocking, just in case the pod gets stashed before the player can launch (in multi-player stations)
				if(!docked.isDead && docked.isReusable()) {
					boolean toOrbit = docked.getTarget().inOrbit;
					for(FluidTank tank : tanks) tank.changeTankSize(Math.max(0, tank.getFill() - getFillRequirement(toOrbit)));
				}

				undockRocket();
			}

			// if we have enough fuel, transition to ready to launch
			if(docked != null && docked.isReusable()) {
				boolean hasFuel = hasSufficientFuel(docked.getTarget().inOrbit);

				if(hasFuel && docked.getState() == RocketState.NEEDSFUEL) {
					docked.setState(docked.navDrive != null ? RocketState.AWAITING : RocketState.LANDED);
				} else if (!hasFuel && docked.getState() != RocketState.NEEDSFUEL) {
					docked.setState(RocketState.NEEDSFUEL);
				}
			}

			hasDocked = docked != null;
			hasRider = hasDocked && docked.riddenByEntity != null;
			needsFuel = hasDocked && docked.isReusable();
			hasFuel = needsFuel && hasSufficientFuel(docked.getTarget().inOrbit);

			if(hasDocked) isReserved = false;

			this.networkPackNT(OrbitalStation.STATION_SIZE / 2);
		} else {
			if(isCore() && station != null) station.update(worldObj);

			prevRot = rot;
			if(hasDocked) {
				rot += 2.25F;
				if(rot > 90) rot = 90;
			} else {
				rot -= 2.25F;
				if(rot < 0) rot = 0;
			}
		}
	}

	@Override
	public void invalidate() {
		super.invalidate();
		this.moduleFluidPorts.destroy();

		if(!worldObj.isRemote && station != null) {
			if(!isCore()) station.removePort(this);
			if(docked != null) docked.dropNDie(null);
		}
	}

	public boolean isCore() {
		return getBlockType() == ModBlocks.orbital_station;
	}

	protected PortDef[] cachedPorts;

	public PortDef[] getPorts() {
		if(cachedPorts == null) {
			cachedPorts = new PortDef[] {
				PortDef.make(xCoord - 1, yCoord + 1, zCoord + 2, ForgeDirection.SOUTH),
				PortDef.make(xCoord + 0, yCoord + 1, zCoord + 2, ForgeDirection.SOUTH),
				PortDef.make(xCoord + 1, yCoord + 1, zCoord + 2, ForgeDirection.SOUTH),
	
				PortDef.make(xCoord - 1, yCoord + 1, zCoord - 2, ForgeDirection.NORTH),
				PortDef.make(xCoord + 0, yCoord + 1, zCoord - 2, ForgeDirection.NORTH),
				PortDef.make(xCoord + 1, yCoord + 1, zCoord - 2, ForgeDirection.NORTH),
	
				PortDef.make(xCoord + 2, yCoord + 1, zCoord - 1, ForgeDirection.EAST),
				PortDef.make(xCoord + 2, yCoord + 1, zCoord + 0, ForgeDirection.EAST),
				PortDef.make(xCoord + 2, yCoord + 1, zCoord + 1, ForgeDirection.EAST),
	
				PortDef.make(xCoord - 2, yCoord + 1, zCoord - 1, ForgeDirection.WEST),
				PortDef.make(xCoord - 2, yCoord + 1, zCoord + 0, ForgeDirection.WEST),
				PortDef.make(xCoord - 2, yCoord + 1, zCoord + 1, ForgeDirection.WEST),
			};
		}

		return cachedPorts;
	}

	public void enterCapsule(EntityPlayer player) {
		if(docked == null || docked.riddenByEntity != null) return;
		docked.interactFirst(player);
	}

	public void dockRocket(EntityRideableRocket rocket) {
		despawnRocket();

		docked = rocket;
	}

	public void undockRocket() {
		docked = null;
	}

	public void despawnRocket() {
		if(docked != null) {
			Stack<ItemStack> itemsToStuff = new Stack<ItemStack>();

			RocketStruct rocket = docked.getRocket();
			if(rocket.stages.size() > 0) {
				itemsToStuff.push(ItemCustomRocket.build(docked.getRocket(), true));
			} else {
				itemsToStuff.push(new ItemStack(rocket.capsule.part));
			}

			if(docked.navDrive != null) itemsToStuff.push(docked.navDrive.copy());

			for(int i = 0; i < slots.length; i++) {
				if(slots[i] == null) {
					slots[i] = itemsToStuff.pop();
					if(itemsToStuff.empty()) break;
				}
			}

			docked.setDead();
			docked = null;
		}
	}

	public void reservePort() {
		isReserved = true;
	}

	public void spawnRocket(ItemStack stack) {
		EntityRideableRocket rocket = new EntityRideableRocket(worldObj, xCoord + 0.5F, yCoord + 1.5F, zCoord + 0.5F, stack);
		rocket.posY -= rocket.height;
		rocket.setState(rocket.isReusable() ? RocketState.NEEDSFUEL : RocketState.LANDED);
		worldObj.spawnEntityInWorld(rocket);

		dockRocket(rocket);
	}

	public EntityRideableRocket getDocked() {
		return docked;
	}

	public boolean hasStoredItems() {
		for(ItemStack stack : slots) {
			if(stack != null) return true;
		}

		return false;
	}

	public void giveStoredItems(EntityPlayer player) {
		for(int i = 0; i < slots.length; i++) {
			if(slots[i] != null) {
				if(!player.inventory.addItemStackToInventory(slots[i].copy())) {
					player.dropPlayerItemWithRandomChoice(slots[i].copy(), false);
				}
				slots[i] = null;
			}
		}
		player.inventoryContainer.detectAndSendChanges();
		markDirty();
	}

	public boolean hasSufficientFuel(boolean toOrbit) {
		int fillRequirement = getFillRequirement(toOrbit);
		for(FluidTank tank : tanks) {
			if(tank.getFill() < fillRequirement) return false;
		}

		return true;
	}

	public int getFillRequirement(boolean toOrbit) {
		if(toOrbit) return 500; // Transferring between stations is much cheaper

		int mass = docked != null ? docked.getRocket().getLaunchMass() : 4_000;

		FT_Rocket fuelTrait = tanks[0].getTankType().getTrait(FT_Rocket.class);
		int thrust = fuelTrait != null ? (int)fuelTrait.getThrust() : 600_000;
		int isp = fuelTrait != null ? fuelTrait.getISP() : 300;

		return SolarSystem.getCostBetween(station.orbiting, station.orbiting, mass, thrust, isp, false, true);
	}

	@Override
	public boolean canExtractItem(int i, ItemStack itemStack, int j) {
		return true;
	}

	@Override
	public int[] getAccessibleSlotsFromSide(int side) {
		return IntStream.range(0, slots.length).toArray();
	}

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);

		if(isCore()) station.serialize(buf);

		buf.writeBoolean(hasDocked);
		buf.writeBoolean(hasRider);
		buf.writeBoolean(needsFuel);
		buf.writeBoolean(hasFuel);

		for(int i = 0; i < slots.length; i++) {
			if(slots[i] != null) {
				buf.writeShort(Item.getIdFromItem(slots[i].getItem()));
			} else {
				buf.writeShort(-1);
			}
		}

		for(int i = 0; i < tanks.length; i++) tanks[i].serialize(buf);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);

		if(isCore()) OrbitalStation.clientStation = station = OrbitalStation.deserialize(buf);

		hasDocked = buf.readBoolean();
		hasRider = buf.readBoolean();
		needsFuel = buf.readBoolean();
		hasFuel = buf.readBoolean();

		for(int i = 0; i < slots.length; i++) {
			short id = buf.readShort();
			if(id > 0) {
				slots[i] = new ItemStack(Item.getItemById(id));
			} else {
				slots[i] = null;
			}
		}

		for(int i = 0; i < tanks.length; i++) tanks[i].deserialize(buf);
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		for(int i = 0; i < tanks.length; i++) tanks[i].writeToNBT(nbt, "t" + i);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		for(int i = 0; i < tanks.length; i++) tanks[i].readFromNBT(nbt, "t" + i);

		// Migrate old hydrogen tanks
		tanks[0].setTankType(Fluids.HYDRAZINE);
	}

	AxisAlignedBB bb = null;

	@Override
	public AxisAlignedBB getRenderBoundingBox() {
		if(bb == null) {
			bb = AxisAlignedBB.getBoundingBox(
				xCoord - 2,
				yCoord - 2,
				zCoord - 2,
				xCoord + 3,
				yCoord + 2,
				zCoord + 3
			);
		}

		return bb;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public double getMaxRenderDistanceSquared() {
		return 65536.0D;
	}

	@Override
	public FluidTank[] getAllTanks() {
		return tanks;
	}

	@Override
	public FluidTank[] getReceivingTanks() {
		return tanks;
	}

	// opencomputers integratingation
	@Override
	@Optional.Method(modid = "OpenComputers")
	public String getComponentName() {
		return "ntm_station_port";
	}

	@Callback(direct = true, doc = "function():table -- Gets most port information.")
	@Optional.Method(modid = "OpenComputers")
	public Object[] getInfo(Context context, Arguments args) {
		if (station == null) return new Object[] {null};
		return new Object[] {isCore(), hasDocked, hasRider, needsFuel, hasFuel, xCoord, yCoord, zCoord};
	}

	@Callback(direct = true, doc = "function():table -- Gets tank information.")
	@Optional.Method(modid = "OpenComputers")
	public Object[] getTanks(Context context, Arguments args) {
		if (station == null) return new Object[]{null};
		List<Object[]> tanksInfo = new ArrayList<>();
		for (int i = 0; i < tanks.length; i++) {
			List<Object> tankInfo = new ArrayList<>();
			tanksInfo.add(new Object[] {tanks[i].getFill(), tanks[i].getMaxFill(), tanks[i].getTankType().getUnlocalizedName()});
		}
		return new Object[] {tanks.length, tanksInfo.toArray()};
	}

	@Callback(direct = true, doc = "function():table -- Gets port coordinates.")
	@Optional.Method(modid = "OpenComputers")
	public Object[] getCoordinates(Context context, Arguments args) {
		return new Object[] {xCoord, yCoord, zCoord};
	}

	@Override
	@Optional.Method(modid = "OpenComputers")
	public String[] methods() {
		return new String[] {
			"getInfo",
			"getTanks",
			"getCoordinates",
		};
	}

	@Override
	@Optional.Method(modid = "OpenComputers")
	public Object[] invoke(String method, Context context, Arguments args) throws Exception {
		switch(method) {
			case ("getInfo"):
				return getInfo(context, args);
			case ("getTanks"):
				return getTanks(context, args);
			case ("getCoordinates"):
				return getCoordinates(context, args);
		}
		throw new NoSuchMethodException();
  }
  
	@Override
	public void onChunkUnload() {
		super.onChunkUnload();
		this.moduleFluidPorts.destroy();
	}
}
