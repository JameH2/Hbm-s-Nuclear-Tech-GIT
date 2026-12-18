package com.hbm.util;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import com.hbm.util.fauxpointtwelve.BlockPos;

/**
 * A* over the block grid using the 6 face-adjacent moves, meant for laying lines of blocks (pipes, cables, ...).
 * Every step costs {@code stepCost}, every change of direction additionally costs {@code turnCost},
 * so among routes of similar length the one with fewer bends wins instead of a staircase.
 * <p>
 * The search is limited to the start/end bounding box grown by {@code padding} on every side,
 * and gives up after expanding {@code maxNodes} blocks, so an unreachable target costs a bounded amount of work.
 * Each block is visited at most once, with the heading it was reached by; this keeps the search ~5x smaller than
 * tracking every heading separately, at the price of occasionally one more bend than strictly necessary.
 * <p>
 * Results are deterministic, so a client-side preview computed from the same world state matches what the server builds.
 * Internally everything is kept in primitive arrays: one search allocates no objects per visited block.
 */
public class GridPathfinder {

	@FunctionalInterface
	public interface Passable {
		boolean test(int x, int y, int z);
	}

	// same order as ForgeDirection, so d ^ 1 is the opposite direction
	private static final int[] DX = {0, 0, 0, 0, -1, 1};
	private static final int[] DY = {-1, 1, 0, 0, 0, 0};
	private static final int[] DZ = {0, 0, -1, 1, 0, 0};
	// horizontal moves first, then up, then down (breaks f/g ties in favor of level runs and going over rather than under)
	private static final int[] DIRS = {2, 3, 4, 5, 1, 0};
	private static final int NO_DIR = 6;

	/**
	 * @return every position from start to end (both inclusive), or null if no route exists within the search limits.
	 *         The start and end themselves are never tested with {@code passable}.
	 */
	public static List<BlockPos> findPath(BlockPos start, BlockPos end, int padding, int maxNodes, int stepCost, int turnCost, Passable passable) {
		return new Search(start, end, padding, stepCost, turnCost, passable).run(maxNodes);
	}

	private static class Search {
		private static final int MISSING = -2;
		private static final int BLOCKED = -1;

		final int sx, sy, sz, ex, ey, ez;
		final int minX, minY, minZ, maxX, maxY, maxZ;
		final long sizeY, sizeZ;
		final int stepCost, turnCost;
		final Passable passable;

		// nodes, one per reached passable block, indexed by id
		int[] nx = new int[256], ny = new int[256], nz = new int[256];
		int[] ng = new int[256], ndir = new int[256], nparent = new int[256];
		boolean[] nclosed = new boolean[256];
		int nodes;

		// open-addressing map: block index + 1 (0 = empty slot) -> node id or BLOCKED
		long[] mapKeys = new long[1024];
		int[] mapVals = new int[1024];
		int mapShift = 64 - 10;
		int mapSize;

		// binary min-heap of (f, then higher g, then lower id); stale entries are skipped on poll
		long[] heapKey = new long[256];
		int[] heapId = new int[256];
		int heapSize;

		Search(BlockPos start, BlockPos end, int padding, int stepCost, int turnCost, Passable passable) {
			sx = start.getX(); sy = start.getY(); sz = start.getZ();
			ex = end.getX(); ey = end.getY(); ez = end.getZ();
			minX = Math.min(sx, ex) - padding; maxX = Math.max(sx, ex) + padding;
			minY = Math.min(sy, ey) - padding; maxY = Math.max(sy, ey) + padding;
			minZ = Math.min(sz, ez) - padding; maxZ = Math.max(sz, ez) + padding;
			sizeY = maxY - minY + 1;
			sizeZ = maxZ - minZ + 1;
			this.stepCost = stepCost;
			this.turnCost = turnCost;
			this.passable = passable;
		}

		List<BlockPos> run(int maxNodes) {
			int startId = newNode(sx, sy, sz);
			mapPut(cell(sx, sy, sz), startId);
			relax(startId, 0, NO_DIR, -1);
			int expanded = 0;

			while(heapSize > 0) {
				long key = heapKey[0];
				int n = heapId[0];
				heapPop();
				if(nclosed[n] || ~(int) key != ng[n]) continue; // stale entry
				nclosed[n] = true;

				if(nx[n] == ex && ny[n] == ey && nz[n] == ez) return build(n);
				if(++expanded > maxNodes) return null;

				int dir = ndir[n];

				for(int d : DIRS) {
					if(dir != NO_DIR && d == (dir ^ 1)) continue; // never worth turning straight back

					int x = nx[n] + DX[d], y = ny[n] + DY[d], z = nz[n] + DZ[d];
					if(x < minX || x > maxX || y < minY || y > maxY || z < minZ || z > maxZ) continue;

					int m = nodeAt(x, y, z);
					if(m == BLOCKED || nclosed[m]) continue;

					int g = ng[n] + stepCost + (dir != NO_DIR && dir != d ? turnCost : 0);
					if(g < ng[m]) relax(m, g, d, n);
				}
			}

			return null;
		}

		void relax(int n, int g, int dir, int parent) {
			ng[n] = g;
			ndir[n] = dir;
			nparent[n] = parent;
			heapPush(((long) (g + heuristic(n)) << 32) | (~g & 0xFFFFFFFFL), n);
		}

		/** Manhattan distance plus the turns that are unavoidable from the current heading. */
		int heuristic(int n) {
			int dx = ex - nx[n], dy = ey - ny[n], dz = ez - nz[n];
			int axes = (dx != 0 ? 1 : 0) + (dy != 0 ? 1 : 0) + (dz != 0 ? 1 : 0);
			int turns = 0;

			if(axes > 0) {
				int dir = ndir[n];
				boolean headingUseful = dir == NO_DIR || DX[dir] * dx > 0 || DY[dir] * dy > 0 || DZ[dir] * dz > 0;
				turns = headingUseful ? axes - 1 : axes;
			}

			return (Math.abs(dx) + Math.abs(dy) + Math.abs(dz)) * stepCost + turns * turnCost;
		}

		/** The node for this block, created on first sight, or BLOCKED if it isn't passable. */
		int nodeAt(int x, int y, int z) {
			long cell = cell(x, y, z);
			int id = mapGet(cell);
			if(id != MISSING) return id;

			boolean free = (x == ex && y == ey && z == ez) || passable.test(x, y, z);
			id = free ? newNode(x, y, z) : BLOCKED;
			mapPut(cell, id);
			return id;
		}

		long cell(int x, int y, int z) {
			return ((x - minX) * sizeY + (y - minY)) * sizeZ + (z - minZ);
		}

		int newNode(int x, int y, int z) {
			if(nodes == nx.length) {
				int size = nodes * 2;
				nx = Arrays.copyOf(nx, size); ny = Arrays.copyOf(ny, size); nz = Arrays.copyOf(nz, size);
				ng = Arrays.copyOf(ng, size); ndir = Arrays.copyOf(ndir, size); nparent = Arrays.copyOf(nparent, size);
				nclosed = Arrays.copyOf(nclosed, size);
			}
			nx[nodes] = x; ny[nodes] = y; nz[nodes] = z;
			ng[nodes] = Integer.MAX_VALUE;
			return nodes++;
		}

		List<BlockPos> build(int n) {
			List<BlockPos> path = new ArrayList<>();
			for(; n != -1; n = nparent[n]) path.add(new BlockPos(nx[n], ny[n], nz[n]));
			Collections.reverse(path);
			return path;
		}

		/* ---- block index -> node map ---- */

		int slot(long key) {
			return (int) ((key * 0x9E3779B97F4A7C15L) >>> mapShift);
		}

		int mapGet(long cell) {
			long key = cell + 1;
			int mask = mapKeys.length - 1;
			for(int i = slot(key); ; i = (i + 1) & mask) {
				if(mapKeys[i] == key) return mapVals[i];
				if(mapKeys[i] == 0) return MISSING;
			}
		}

		void mapPut(long cell, int val) {
			if(++mapSize * 2 > mapKeys.length) mapGrow();
			insert(cell + 1, val);
		}

		void insert(long key, int val) {
			int mask = mapKeys.length - 1;
			int i = slot(key);
			while(mapKeys[i] != 0) i = (i + 1) & mask;
			mapKeys[i] = key;
			mapVals[i] = val;
		}

		void mapGrow() {
			long[] keys = mapKeys;
			int[] vals = mapVals;
			mapKeys = new long[keys.length * 2];
			mapVals = new int[keys.length * 2];
			mapShift--;
			for(int i = 0; i < keys.length; i++) if(keys[i] != 0) insert(keys[i], vals[i]);
		}

		/* ---- open set heap ---- */

		boolean less(int i, int j) {
			return heapKey[i] < heapKey[j] || (heapKey[i] == heapKey[j] && heapId[i] < heapId[j]);
		}

		void swap(int i, int j) {
			long k = heapKey[i]; heapKey[i] = heapKey[j]; heapKey[j] = k;
			int id = heapId[i]; heapId[i] = heapId[j]; heapId[j] = id;
		}

		void heapPush(long key, int id) {
			if(heapSize == heapKey.length) {
				heapKey = Arrays.copyOf(heapKey, heapSize * 2);
				heapId = Arrays.copyOf(heapId, heapSize * 2);
			}
			int i = heapSize++;
			heapKey[i] = key;
			heapId[i] = id;
			while(i > 0) {
				int parent = (i - 1) >> 1;
				if(!less(i, parent)) break;
				swap(i, parent);
				i = parent;
			}
		}

		void heapPop() {
			heapSize--;
			heapKey[0] = heapKey[heapSize];
			heapId[0] = heapId[heapSize];
			int i = 0;
			while(true) {
				int l = 2 * i + 1, r = l + 1, best = i;
				if(l < heapSize && less(l, best)) best = l;
				if(r < heapSize && less(r, best)) best = r;
				if(best == i) break;
				swap(i, best);
				i = best;
			}
		}
	}
}
