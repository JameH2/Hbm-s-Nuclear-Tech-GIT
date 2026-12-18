package com.hbm.tileentity.network;

import java.util.Set;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTank;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toclient.AuxParticlePacketNT;
import com.hbm.tileentity.TileEntityProxyCombo;
import com.hbm.tileentity.TilePort;
import com.hbm.tileentity.TilePort.PortDef;
import com.hbm.tileentity.machine.storage.TileEntityBarrel;
import com.hbm.uninos.NodeNet;
import com.hbm.util.fauxpointtwelve.DirPos;

import api.hbm.energymk2.IEnergyReceiverMK2.ConnectionPriority;
import api.hbm.fluidmk2.FluidNetMK2;
import api.hbm.fluidmk2.IFluidProviderMK2;
import api.hbm.fluidmk2.IFluidReceiverMK2;
import api.hbm.fluidmk2.IFluidUserMK2;
import cpw.mods.fml.common.network.NetworkRegistry.TargetPoint;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MathHelper;
import net.minecraftforge.common.util.ForgeDirection;

public class TileEntityFluidRegulatorValve extends TileEntityPipeBaseNT
		implements IFluidReceiverMK2, IFluidProviderMK2 {

	private static final int[] LEVELS = { 1, 10, 20, 30, 40, 50, 60, 70, 80, 90, 99 };
	private static final int ALL_DIRS_MASK = 0b111111;

	public int levelIndex = 5;
	public int lastLevelIndex = 5;

	// Client-side synced data for HUD overlay
	public int clientTankMax = 0;

	private final TilePort regulatorPort = new TilePort().setupOwner(this);
	private int portExcludedDirs = -1;
	private TileEntityBarrel target;

	public int getTargetPercentage() {
		return LEVELS[MathHelper.clamp_int(levelIndex, 0, LEVELS.length - 1)];
	}

	public long getTargetAmount(int capacity) {
		return (long) capacity * getTargetPercentage() / 100L;
	}

	@Override
	public boolean shouldCreateNode() {
		return false;
	}

	public void cycleThreshold(boolean backwards) {
		int nextIndex = MathHelper.clamp_int(levelIndex + (backwards ? -1 : 1), 0, LEVELS.length - 1);
		if (nextIndex == levelIndex) return;
		levelIndex = nextIndex;
		this.markDirty();
		this.networkPackNT(25);
	}

	// ===== Tank Discovery & Port Management =====

	private TileEntityBarrel getAdjacentBarrel(ForgeDirection dir) {
		int nx = xCoord + dir.offsetX, ny = yCoord + dir.offsetY, nz = zCoord + dir.offsetZ;
		if (!worldObj.blockExists(nx, ny, nz)) return null;
		TileEntity tile = worldObj.getTileEntity(nx, ny, nz);
		if (tile == null || tile.isInvalid()) return null;
		if (tile instanceof TileEntityProxyCombo) tile = ((TileEntityProxyCombo) tile).getTile();
		if (!(tile instanceof TileEntityBarrel)) return null;

		TileEntityBarrel barrel = (TileEntityBarrel) tile;
		if (barrel.isInvalid() || !barrel.isLoaded()) return null;

		ForgeDirection opposite = dir.getOpposite();
		for (PortDef port : barrel.getPorts()) {
			for (DirPos con : port.portConnections) {
				if (con.compare(xCoord, yCoord, zCoord) && con.getDir() == opposite) return barrel;
			}
		}
		return null;
	}

	private boolean isTargetActive() {
		return target != null && !target.isInvalid() && target.isLoaded()
				&& target.tank.getMaxFill() > 0
				&& this.type != Fluids.NONE && target.tank.getTankType() == this.type;
	}

	private boolean isValidTarget(FluidType type, int pressure) {
		return !isInvalid() && isTargetActive()
				&& type == this.type && target.tank.getPressure() == pressure;
	}

	@Override
	public void updateEntity() {
		super.updateEntity();
		if (worldObj.isRemote) {
			if (lastLevelIndex != levelIndex) {
				worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
				lastLevelIndex = levelIndex;
			}
			return;
		}

		TileEntityBarrel found = null;
		int excludedMask = 0;

		if (this.type != Fluids.NONE) {
			for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
				TileEntityBarrel barrel = getAdjacentBarrel(dir);
				if (barrel == null || barrel.tank.getTankType() != this.type) continue;
				if (found == null) {
					found = barrel;
				} else if (found != barrel) {
					target = null;
					this.explode();
					return;
				}
				excludedMask |= (1 << dir.ordinal());
			}
		}

		target = found;
		updateRegulatorPort(excludedMask);
		this.networkPackNT(25);
	}

	private void updateRegulatorPort(int excludedMask) {
		if (this.type == Fluids.NONE || excludedMask == ALL_DIRS_MASK) {
			portExcludedDirs = ALL_DIRS_MASK;
			regulatorPort.setupType(Fluids.NONE.getNetworkProvider());
			regulatorPort.update(worldObj);
			return;
		}

		if (portExcludedDirs != excludedMask) {
			ForgeDirection[] dirs = new ForgeDirection[6 - Integer.bitCount(excludedMask)];
			int i = 0;
			for (ForgeDirection dir : ForgeDirection.VALID_DIRECTIONS) {
				if ((excludedMask & (1 << dir.ordinal())) == 0) dirs[i++] = dir;
			}
			portExcludedDirs = excludedMask;
			regulatorPort.setupPort(PortDef.make(xCoord, yCoord, zCoord, dirs));
		}

		regulatorPort.setupType(this.type.getNetworkProvider());
		regulatorPort.update(worldObj);
		regulatorPort.checkSubscribe(worldObj);
		regulatorPort.checkProvide(worldObj);
	}

	private void explode() {
		worldObj.playSoundEffect(xCoord + 0.5, yCoord + 0.5, zCoord + 0.5, "hbm:block.fart_reverb", 1.0F, 1.0F);

		NBTTagCompound data = new NBTTagCompound();
		data.setString("type", "vanillaExt");
		data.setString("mode", "largeexplode");
		data.setFloat("size", 4.0F);
		data.setByte("count", (byte) 4);
		PacketDispatcher.wrapper.sendToAllAround(
			new AuxParticlePacketNT(data, xCoord + 0.5, yCoord + 0.5, zCoord + 0.5),
			new TargetPoint(worldObj.provider.dimensionId, xCoord + 0.5, yCoord + 0.5, zCoord + 0.5, 100)
		);

		worldObj.func_147480_a(xCoord, yCoord, zCoord, true);
	}

	@Override
	public void invalidate() {
		target = null;
		super.invalidate();
		if (destroyPortsOnInvalidate) regulatorPort.disableIfPresent(worldObj);
	}

	@Override
	public void onChunkUnload() {
		target = null;
		super.onChunkUnload();
		regulatorPort.disableIfPresent(worldObj);
	}

	// ===== Same-Network Aliasing Guard =====

	private boolean isEarlierCoord(TileEntityFluidRegulatorValve other) {
		if (other.xCoord != this.xCoord) return other.xCoord < this.xCoord;
		if (other.yCoord != this.yCoord) return other.yCoord < this.yCoord;
		return other.zCoord < this.zCoord;
	}

	private boolean canTransferInActiveNet(TileEntityBarrel barrel, FluidType type, int pressure, boolean receiving) {
		NodeNet<?, ?, ?> raw = regulatorPort.getNetwork();
		if (!(raw instanceof FluidNetMK2)) return false;
		FluidNetMK2 net = (FluidNetMK2) raw;
		Set<? extends IFluidUserMK2> entries = receiving ? net.receiverEntries : net.providerEntries;
		if (!entries.contains(this)) return false;

		int myTarget = getTargetPercentage();
		for (IFluidUserMK2 other : entries) {
			if (other == this || NodeNet.isBadLink(other)) continue;
			if (other == barrel) return false;
			if (!(other instanceof TileEntityFluidRegulatorValve)) continue;

			TileEntityFluidRegulatorValve valve = (TileEntityFluidRegulatorValve) other;
			if (valve.target != barrel || valve.regulatorPort.getNetwork() != net || !valve.isValidTarget(type, pressure)) continue;

			int otherTarget = valve.getTargetPercentage();
			boolean otherWins = receiving ? otherTarget > myTarget : otherTarget < myTarget;
			if (otherWins || (otherTarget == myTarget && isEarlierCoord(valve))) return false;
		}
		return true;
	}

	// ===== IFluidReceiverMK2 / IFluidProviderMK2 =====

	@Override
	public long getDemand(FluidType type, int pressure) {
		if (!isValidTarget(type, pressure)) return 0;
		long needed = getTargetAmount(target.tank.getMaxFill()) - target.tank.getFill();
		if (needed <= 0 || !canTransferInActiveNet(target, type, pressure, true)) return 0;
		return Math.min(needed, Math.min(target.getDemand(type, pressure), target.getReceiverSpeed(type, pressure)));
	}

	@Override
	public long transferFluid(FluidType type, int pressure, long amount) {
		long toAccept = Math.min(amount, getDemand(type, pressure));
		if (toAccept <= 0) return amount;
		long accepted = toAccept - target.transferFluid(type, pressure, toAccept);
		if (accepted > 0) target.markDirty();
		return amount - accepted;
	}

	@Override
	public long getFluidAvailable(FluidType type, int pressure) {
		if (!isValidTarget(type, pressure)) return 0;
		long excess = target.tank.getFill() - getTargetAmount(target.tank.getMaxFill());
		if (excess <= 0 || !canTransferInActiveNet(target, type, pressure, false)) return 0;
		return Math.min(excess, Math.min(target.getFluidAvailable(type, pressure), target.getProviderSpeed(type, pressure)));
	}

	@Override
	public void useUpFluid(FluidType type, int pressure, long amount) {
		long toRemove = Math.min(amount, getFluidAvailable(type, pressure));
		if (toRemove <= 0) return;
		target.useUpFluid(type, pressure, toRemove);
		target.markDirty();
	}

	private int[] getTankPressureRange() {
		if (!isTargetActive()) return DEFAULT_PRESSURE_RANGE;
		int pressure = target.tank.getPressure();
		return new int[] { pressure, pressure };
	}

	@Override public int[] getReceivingPressureRange(FluidType type) { return getTankPressureRange(); }
	@Override public int[] getProvidingPressureRange(FluidType type) { return getTankPressureRange(); }
	@Override public ConnectionPriority getFluidPriority() { return isTargetActive() ? target.getFluidPriority() : ConnectionPriority.NORMAL; }
	@Override public FluidTank[] getAllTanks() { return isTargetActive() ? new FluidTank[] { target.tank } : new FluidTank[0]; }

	// ===== Network Sync & NBT =====

	@Override
	public void serialize(ByteBuf buf) {
		super.serialize(buf);
		buf.writeByte(this.levelIndex);
		buf.writeInt(this.type.getID());
		buf.writeInt(isTargetActive() ? target.tank.getMaxFill() : 0);
	}

	@Override
	public void deserialize(ByteBuf buf) {
		super.deserialize(buf);
		this.levelIndex = MathHelper.clamp_int(buf.readByte(), 0, LEVELS.length - 1);
		this.type = Fluids.fromID(buf.readInt());
		this.clientTankMax = buf.readInt();
	}

	@Override
	public void writeToNBT(NBTTagCompound nbt) {
		super.writeToNBT(nbt);
		nbt.setInteger("level", levelIndex);
	}

	@Override
	public void readFromNBT(NBTTagCompound nbt) {
		super.readFromNBT(nbt);
		if (nbt.hasKey("level")) levelIndex = MathHelper.clamp_int(nbt.getInteger("level"), 0, LEVELS.length - 1);
	}
}
