package com.hbm.util;

import java.util.ArrayList;
import java.util.List;

import com.hbm.render.util.RenderOverhead;
import com.hbm.tileentity.network.TileEntityPipeBaseNT;
import com.hbm.util.fauxpointtwelve.BlockPos;
import com.hbm.wiaj.WorldInAJar;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.MovingObjectPosition.MovingObjectType;
import net.minecraft.world.World;

/**
 * Client-side companion to NetworkPlacer: builds a WorldInAJar preview of the
 * line that would be placed, anchored to the player's aim (mc.objectMouseOver).
 */
public class NetworkPlacerClient {
	private static World previewWorld;
	private static Block previewBlock;
	private static NBTTagCompound previewSelection;
	private static int previewTargetX, previewTargetY, previewTargetZ, previewTargetSide;
	private static long previewTick;

	public static void preview(ItemStack stack, EntityPlayer player) {

		World world = player.worldObj;

		if(!NetworkPlacer.hasPending(stack)) {
			clear();
			return;
		}

		Minecraft mc = Minecraft.getMinecraft();
		MovingObjectPosition mop = mc.objectMouseOver;

		if(mop == null || mop.typeOfHit != MovingObjectType.BLOCK) {
			clear();
			return;
		}

		int side = mop.sideHit;

		NBTTagCompound nbt = stack.stackTagCompound;
		if(nbt.hasKey("nw_dim") && nbt.getInteger("nw_dim") != world.provider.dimensionId) {
			clear();
			return;
		}

		Block block = NetworkPlacer.blockOf(stack);
		long tick = world.getTotalWorldTime();
		// Include the selection, aim and world. Periodically refresh for obstacles
		// placed/removed while aiming at the same block.
		boolean sameTarget = previewWorld == world && previewBlock == block
				&& mop.blockX == previewTargetX && mop.blockY == previewTargetY && mop.blockZ == previewTargetZ && side == previewTargetSide
				&& nbt.equals(previewSelection);
		if(sameTarget && tick >= previewTick && tick - previewTick < 10) return;
		previewWorld = world;
		previewBlock = block;
		previewSelection = (NBTTagCompound) nbt.copy();
		previewTargetX = mop.blockX;
		previewTargetY = mop.blockY;
		previewTargetZ = mop.blockZ;
		previewTargetSide = side;
		previewTick = tick;

		int sx = nbt.getInteger("nw_x");
		int sy = nbt.getInteger("nw_y");
		int sz = nbt.getInteger("nw_z");
		int meta = nbt.getInteger("nw_meta");
		int fluid = nbt.getInteger("nw_itemFluid") > 0 ? nbt.getInteger("nw_itemFluid") : nbt.getInteger("nw_fluid");
		if(fluid <= 0) {
			TileEntity endTe = world.getTileEntity(mop.blockX, mop.blockY, mop.blockZ);
			if(endTe instanceof TileEntityPipeBaseNT) fluid = ((TileEntityPipeBaseNT) endTe).getType().getID();
		}

		BlockPos end = NetworkPlacer.placePos(world, block, mop.blockX, mop.blockY, mop.blockZ, side);
		List<BlockPos> path = NetworkPlacer.calcRoute(world, sx, sy, sz, end.getX(), end.getY(), end.getZ());

		if(path == null) {
			// Clear only the rendered ghost, keeping the cache entry so an unreachable
			// target doesn't re-run a full A* search every client tick.
			RenderOverhead.clearActionPreview();
			return;
		}

		int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
		int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;

		for(BlockPos pos : path) {
			minX = Math.min(minX, pos.getX());
			minY = Math.min(minY, pos.getY());
			minZ = Math.min(minZ, pos.getZ());
			maxX = Math.max(maxX, pos.getX());
			maxY = Math.max(maxY, pos.getY());
			maxZ = Math.max(maxZ, pos.getZ());
		}

		minX--;
		minY--;
		minZ--;

		WorldInAJar wiaj = new WorldInAJar(maxX - minX + 2, maxY - minY + 2, maxZ - minZ + 2);
		List<TileEntity> nodes = new ArrayList<>();
		int sSide = nbt.getInteger("nw_side");

		for(BlockPos pos : path) {
			TileEntity te = null;

			int lx = pos.getX() - minX;
			int ly = pos.getY() - minY;
			int lz = pos.getZ() - minZ;
			int placed = NetworkPlacer.placedMeta(world, player, block, meta, pos.getX(), pos.getY(), pos.getZ(), sSide);
			wiaj.setBlock(lx, ly, lz, block, placed);

			try {
				te = block.createTileEntity(null, placed);
				if(te != null) {
					if(te instanceof TileEntityPipeBaseNT && fluid > 0) {
						NBTTagCompound tileData = new NBTTagCompound();
						te.writeToNBT(tileData);
						tileData.setInteger("type", fluid);
						te.readFromNBT(tileData);
					}
					te.xCoord = pos.getX();
					te.yCoord = pos.getY();
					te.zCoord = pos.getZ();
					te.blockMetadata = placed;
					te.blockType = block;
					wiaj.setTileEntity(lx, ly, lz, te);
				}
			} catch(Exception ex) { }

			nodes.add(te);
		}

		for(TileEntity te : nodes) if(te != null) te.setWorldObj(world);

		NetworkPlacer.skipOccupiedEnds(world, path);
		boolean success = !path.isEmpty() && path.size() <= NetworkPlacer.count(player, stack);
		if(success) {
			for(BlockPos pos : path) {
				if(!player.canPlayerEdit(pos.getX(), pos.getY(), pos.getZ(), sSide, stack)
						|| !world.blockExists(pos.getX(), pos.getY(), pos.getZ())
						|| !world.getBlock(pos.getX(), pos.getY(), pos.getZ()).isReplaceable(world, pos.getX(), pos.getY(), pos.getZ())
						|| !world.canPlaceEntityOnSide(block, pos.getX(), pos.getY(), pos.getZ(), false, sSide, null, stack)) {
					success = false;
					break;
				}
			}
		}

		RenderOverhead.setActionPreview(wiaj, minX, minY, minZ, success);
	}

	public static void clear() {
		previewWorld = null;
		previewBlock = null;
		previewSelection = null;
		RenderOverhead.clearActionPreview();
	}
}
