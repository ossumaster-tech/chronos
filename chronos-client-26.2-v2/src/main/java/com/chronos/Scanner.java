package com.chronos;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;

/** Scans a couple of loaded chunks per tick, nearest first. */
final class Scanner {
	record Found(BlockPos pos, String group) {}
	record Base(AABB box, String type, String status) {}
	record Change(BlockPos pos, boolean placed) {}

	static final class Chunk {
		final List<Found> storage = new ArrayList<>(), blocks = new ArrayList<>(), tunnels = new ArrayList<>(), lights = new ArrayList<>();
		final Map<String, Integer> counts = new HashMap<>();
		final List<BlockPos> baseBlocks = new ArrayList<>();
		final List<Change> changes = new ArrayList<>();
		int flowing, sources, cx, cz;
	}

	static final Map<Long, Chunk> CHUNKS = new HashMap<>();
	static List<Base> bases = new ArrayList<>();
	private static final Map<Long, List<BlockState[]>> BASELINE = new LinkedHashMap<>();
	private static final Deque<int[]> queue = new ArrayDeque<>();
	private static final Set<String> alerted = new HashSet<>();
	private static Object level;

	private static String id(BlockState s) {
		return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
	}

	static void tick(Minecraft mc) {
		if (level != mc.level) {
			level = mc.level;
			CHUNKS.clear();
			BASELINE.clear();
			queue.clear();
			alerted.clear();
			bases = new ArrayList<>();
		}
		boolean needed = Module.BASES.enabled || Module.STORAGE.enabled || Module.DIFF.enabled || Module.BLOCKS.enabled
			|| Module.TRAILS.enabled || Module.GEODE.enabled || Module.GEOMETRY.enabled;
		if (!needed) {
			CHUNKS.clear();
			queue.clear();
			bases = new ArrayList<>();
			return;
		}
		if (queue.isEmpty()) {
			classify(mc);
			int r = mc.options.getEffectiveRenderDistance();
			int cx = mc.player.blockPosition().getX() >> 4, cz = mc.player.blockPosition().getZ() >> 4;
			CHUNKS.values().removeIf(c -> Math.abs(c.cx - cx) > r + 1 || Math.abs(c.cz - cz) > r + 1);
			List<int[]> sweep = new ArrayList<>();
			for (int x = cx - r; x <= cx + r; x++)
				for (int z = cz - r; z <= cz + r; z++) sweep.add(new int[] {x, z});
			sweep.sort(Comparator.comparingInt(c -> (c[0] - cx) * (c[0] - cx) + (c[1] - cz) * (c[1] - cz)));
			queue.addAll(sweep);
		}
		for (int i = 0; i < 2 && !queue.isEmpty(); i++) {
			int[] c = queue.poll();
			if (mc.level.hasChunk(c[0], c[1])) scan(mc, mc.level.getChunk(c[0], c[1]), c[0], c[1]);
		}
	}

	private static void scan(Minecraft mc, LevelChunk chunk, int cx, int cz) {
		long key = (long) cx << 32 | cz & 0xFFFFFFFFL;
		Chunk out = new Chunk();
		out.cx = cx;
		out.cz = cz;
		LevelChunkSection[] sections = chunk.getSections();
		List<BlockState[]> base = Module.DIFF.enabled ? BASELINE.get(key) : null;
		boolean record = Module.DIFF.enabled && base == null;
		if (record) base = new ArrayList<>();
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int i = 0; i < sections.length; i++) {
			LevelChunkSection sec = sections[i];
			int by = chunk.getSectionYFromSectionIndex(i) << 4;
			BlockState[] old = base != null && !record ? base.get(i) : null;
			BlockState[] copy = record ? new BlockState[4096] : null;
			for (int y = 0; y < 16; y++)
				for (int z = 0; z < 16; z++)
					for (int x = 0; x < 16; x++) {
						BlockState s = sec.getBlockState(x, y, z);
						int index = y << 8 | z << 4 | x;
						if (copy != null) copy[index] = s;
						int wx = (cx << 4) + x, wy = by + y, wz = (cz << 4) + z;
						// only air <-> solid counts, so crops growing or doors opening are ignored
						if (old != null && old[index].isAir() != s.isAir() && out.changes.size() < 200
								&& old[index].getFluidState().isEmpty() && s.getFluidState().isEmpty())
							out.changes.add(new Change(new BlockPos(wx, wy, wz), !s.isAir()));
						if (s.isAir()) {
							if (Module.GEOMETRY.enabled && wy < 50) geometry(mc, p, wx, wy, wz, out);
							continue;
						}
						if (!s.getFluidState().isEmpty()) {
							if (s.getFluidState().isSource()) out.sources++;
							else out.flowing++;
							continue;
						}
						sort(id(s), wx, wy, wz, out);
					}
			if (copy != null) base.add(copy);
		}
		if (record) {
			BASELINE.put(key, base);
			// keep memory bounded: drop the oldest snapshot
			if (BASELINE.size() > 200) BASELINE.remove(BASELINE.keySet().iterator().next());
		}
		CHUNKS.put(key, out);

		if (Module.DIFF.enabled && !out.changes.isEmpty() && alerted.add("diff" + key))
			Hud.feed("Changes at " + out.changes.get(0).pos().toShortString());
		if (Module.GEODE.enabled && out.counts.getOrDefault("amethyst", 0) >= Module.GEODE.s("Threshold").i()
				&& alerted.add("geode" + key))
			Hud.feed("Grown geode near " + (cx << 4) + ", " + (cz << 4));
	}

	private static void count(Chunk c, String key) {
		c.counts.merge(key, 1, Integer::sum);
	}

	private static void sort(String id, int x, int y, int z, Chunk out) {
		String storage = id.endsWith("shulker_box") ? "Shulkers" : id.equals("ender_chest") ? "Ender chests"
			: id.endsWith("chest") || id.equals("barrel") ? "Chests"
			: id.equals("hopper") || id.equals("dropper") ? "Hoppers"
			: id.endsWith("furnace") || id.equals("smoker") ? "Furnaces" : null;
		if (storage != null) {
			out.storage.add(new Found(new BlockPos(x, y, z), storage));
			count(out, "storage");
		}
		String group = id.endsWith("spawner") ? "Spawners" : id.equals("nether_portal") ? "Portals"
			: id.equals("beacon") ? "Beacons" : id.endsWith("obsidian") ? "Obsidian"
			: id.endsWith("piston") || id.equals("observer") || id.equals("repeater") || id.equals("comparator") ? "Redstone"
			: id.endsWith("diamond_ore") ? "Diamonds" : id.equals("ancient_debris") ? "Debris" : null;
		if (group != null && out.blocks.size() < 500) out.blocks.add(new Found(new BlockPos(x, y, z), group));
		if (id.equals("amethyst_cluster")) count(out, "amethyst");
		if (id.equals("wheat") || id.equals("carrots") || id.equals("potatoes") || id.equals("sugar_cane")
				|| id.equals("nether_wart") || id.equals("farmland")) count(out, "farm");
		if (id.endsWith("piston") || id.equals("observer") || id.equals("repeater") || id.equals("comparator")) count(out, "redstone");
		if (id.equals("dropper") || id.equals("note_block") || id.equals("redstone_lamp")
				|| id.equals("target") || id.endsWith("_button")) count(out, "games");
		if (id.endsWith("_bed")) count(out, "bed");
		if (id.equals("crafting_table") || id.equals("enchanting_table") || id.endsWith("anvil")
				|| id.equals("brewing_stand")) count(out, "work");
		if (id.equals("cobweb") || id.equals("fire")) count(out, "damage");
		if (storage != null || id.endsWith("_bed") || id.equals("crafting_table") || id.equals("observer"))
			out.baseBlocks.add(new BlockPos(x, y, z));
	}

	private static void geometry(Minecraft mc, BlockPos.MutableBlockPos p, int x, int y, int z, Chunk out) {
		if (Module.GEOMETRY.is("Tunnels") && out.tunnels.size() < 100 && (tunnel(mc, p, x, y, z, 1, 0) || tunnel(mc, p, x, y, z, 0, 1)))
			out.tunnels.add(new Found(new BlockPos(x, y, z), "tunnel"));
		// sample every other block: bright air with no light source within 5 blocks
		if (!Module.GEOMETRY.is("Light") || (x & 1) != 0 || (z & 1) != 0 || out.lights.size() >= 20) return;
		if (mc.level.getBrightness(LightLayer.BLOCK, p.set(x, y, z)) < 10) return;
		for (int dx = -5; dx <= 5; dx++)
			for (int dy = -5; dy <= 5; dy++)
				for (int dz = -5; dz <= 5; dz++)
					if (mc.level.getBlockState(p.set(x + dx, y + dy, z + dz)).getLightEmission() > 0) return;
		out.lights.add(new Found(new BlockPos(x, y, z), "light"));
	}

	// five cells in a row that are 1 wide, 2 high, with solid walls, floor and roof
	private static boolean tunnel(Minecraft mc, BlockPos.MutableBlockPos p, int x, int y, int z, int ax, int az) {
		for (int i = -2; i <= 2; i++) {
			int px = x + ax * i, pz = z + az * i;
			if (!air(mc, p, px, y, pz) || !air(mc, p, px, y + 1, pz)) return false;
			if (air(mc, p, px, y - 1, pz) || air(mc, p, px, y + 2, pz)) return false;
			for (int h = 0; h < 2; h++)
				if (air(mc, p, px + az, y + h, pz + ax) || air(mc, p, px - az, y + h, pz - ax)) return false;
		}
		return true;
	}

	private static boolean air(Minecraft mc, BlockPos.MutableBlockPos p, int x, int y, int z) {
		return mc.level.getBlockState(p.set(x, y, z)).isAir();
	}

	private static void classify(Minecraft mc) {
		List<Base> found = new ArrayList<>();
		if (Module.BASES.enabled)
			for (Chunk c : CHUNKS.values()) {
				int storage = c.counts.getOrDefault("storage", 0), farm = c.counts.getOrDefault("farm", 0);
				int games = c.counts.getOrDefault("games", 0), redstone = c.counts.getOrDefault("redstone", 0);
				int bed = c.counts.getOrDefault("bed", 0), work = c.counts.getOrDefault("work", 0);
				String type = bed > 0 && work > 0 && storage >= 4 ? "Main" : games >= 8 && redstone >= 4 ? "Casino"
					: farm >= 40 ? "Farm" : storage >= 6 ? "Stash" : null;
				if (type == null || c.baseBlocks.isEmpty() || !Module.BASES.is(type)) continue;
				int health = (storage > 0 ? 40 : 0) + (bed > 0 ? 30 : 0) + (work > 0 ? 30 : 0)
					- c.counts.getOrDefault("damage", 0) * 3;
				String status = health >= 70 ? "Intact" : health >= 35 ? "Partial" : "Griefed";
				if (!Module.BASES.is(status)) continue;
				AABB box = new AABB(c.baseBlocks.get(0));
				for (BlockPos b : c.baseBlocks) box = box.minmax(new AABB(b));
				found.add(new Base(box, type, status));
				BlockPos at = c.baseBlocks.get(0);
				if (alerted.add("base" + c.cx + "," + c.cz))
					Hud.alert(type + " [" + status.toUpperCase(Locale.ROOT) + "] at " + at.toShortString());
			}
		bases = found;
	}
}
