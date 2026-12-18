package com.hbm.wiaj;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import gnu.trove.map.hash.TLongObjectHashMap;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.util.ForgeDirection;

/**
 * A hastily put together implementation of IBlockAccess in order to render things using ISBRH...
 * It can handle blocks, and not a whole lot else.
 * @author hbm
 */
public class WorldInAJar implements IBlockAccess {
	
	@FunctionalInterface
	public interface BlockConsumer {
		void accept(int x, int y, int z, Block block);
	}

	private static final class Cell {
		Block block;
		short meta;
		TileEntity tile;

		boolean isEmpty() {
			return block == null && meta == 0 && tile == null;
		}
	}

	private static final int MAX_COORD = 0x1FFFFF; // 21 bits per axis

	public int sizeX;
	public int sizeY;
	public int sizeZ;
	
	public int lightlevel = 15;

	private final TLongObjectHashMap<Cell> cells = new TLongObjectHashMap<>();
	private int blockCount;

	public WorldInAJar(int x, int y, int z) {
		this.sizeX = x;
		this.sizeY = y;
		this.sizeZ = z;
	}
	
	public void nuke() {
		this.cells.clear();
		this.blockCount = 0;
	}

	public boolean hasBlocks() {
		return blockCount > 0;
	}

	public void forEachBlock(BlockConsumer consumer) {
		if(blockCount == 0) return;

		cells.forEachEntry((key, cell) -> {
			if(cell.block != null) {
				consumer.accept((int) ((key >>> 42) & MAX_COORD), (int) ((key >>> 21) & MAX_COORD), (int) (key & MAX_COORD), cell.block);
			}
			return true;
		});
	}

	private boolean inBounds(int x, int y, int z) {
		return x >= 0 && x < sizeX && y >= 0 && y < sizeY && z >= 0 && z < sizeZ && (x | y | z) <= MAX_COORD;
	}

	private static long packKey(int x, int y, int z) {
		return ((long) x << 42) | ((long) y << 21) | (long) z;
	}

	@Override
	public Block getBlock(int x, int y, int z) {
		if(blockCount == 0 || !inBounds(x, y, z)) return Blocks.air;

		Cell cell = cells.get(packKey(x, y, z));
		return cell != null && cell.block != null ? cell.block : Blocks.air;
	}
	
	public void setBlock(int x, int y, int z, Block b, int meta) {
		if(!inBounds(x, y, z)) return;
		if(b == Blocks.air) b = null;
		short m = (short) meta;
		long key = packKey(x, y, z);

		Cell cell = cells.get(key);
		if(cell == null) {
			if(b == null && m == 0) return;
			cell = new Cell();
			cells.put(key, cell);
		}

		if(cell.block == null && b != null) blockCount++;
		else if(cell.block != null && b == null) blockCount--;
		cell.block = b;
		cell.meta = m;
		if(cell.isEmpty()) cells.remove(key);
	}

	@Override
	public int getBlockMetadata(int x, int y, int z) {
		if(cells.isEmpty() || !inBounds(x, y, z)) return 0;

		Cell cell = cells.get(packKey(x, y, z));
		return cell != null ? cell.meta : 0;
	}

	//shaky, we may kick tile entities entirely and rely on outside-the-world tile actors for rendering
	//might still come in handy for manipulating things using dummy tiles, like cable connections
	@Override
	public TileEntity getTileEntity(int x, int y, int z) {
		if(cells.isEmpty() || !inBounds(x, y, z)) return null;

		Cell cell = cells.get(packKey(x, y, z));
		return cell != null ? cell.tile : null;
	}
	
	public void setTileEntity(int x, int y, int z, TileEntity tile) {
		if(!inBounds(x, y, z)) return;
		long key = packKey(x, y, z);

		Cell cell = cells.get(key);
		if(cell == null) {
			if(tile == null) return;
			cell = new Cell();
			cells.put(key, cell);
		}

		cell.tile = tile;
		if(cell.isEmpty()) cells.remove(key);
	}

	//always render fullbright, if the situation requires it we could add a very rudimentary system that
	//darkens blocks if there is a solid one above
	@Override
	@SideOnly(Side.CLIENT)
	public int getLightBrightnessForSkyBlocks(int x, int y, int z, int blockBrightness) {
		return lightlevel;
	}

	//redstone could theoretically be implemented, but we will wait for now
	@Override
	public int isBlockProvidingPowerTo(int x, int y, int z, int dir) {
		return 0;
	}

	@Override
	public boolean isAirBlock(int x, int y, int z) {
		Block b = this.getBlock(x, y, z);
		return b == Blocks.air || b.isAir(this, x, y, z);
	}

	//biomes don't matter to us, if the situation requires it we could implement a primitive biome mask
	@Override
	@SideOnly(Side.CLIENT)
	public BiomeGenBase getBiomeGenForCoords(int x, int z) {
		return BiomeGenBase.plains;
	}

	@Override
	@SideOnly(Side.CLIENT)
	public int getHeight() {
		return this.sizeY;
	}

	@Override
	public boolean extendedLevelsInChunkCache() {
		return false;
	}

	@Override
	public boolean isSideSolid(int x, int y, int z, ForgeDirection side, boolean _default) {
		Block b = getBlock(x, y, z);
		return b != Blocks.air && b.isSideSolid(this, x, y, z, side);
	}
}
