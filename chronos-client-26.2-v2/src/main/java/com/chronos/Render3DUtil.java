package com.chronos;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class Render3DUtil {
	private static final int LIMIT = 800;
	private static int drawn;
	private static Vec3 from;

	private static void box(AABB b, int color) {
		if (drawn++ < LIMIT) Gizmos.cuboid(b, GizmoStyle.stroke(color)).setAlwaysOnTop();
	}

	private static void tracer(AABB b, int color) {
		Gizmos.line(from, b.getCenter(), color).setAlwaysOnTop();
	}

	static void draw(Minecraft mc) {
		Actions.aimCamera(mc);
		drawn = 0;
		Entity cam = mc.getCameraEntity() == null ? mc.player : mc.getCameraEntity();
		from = cam.getEyePosition().add(cam.getViewVector(1));

		for (Scanner.Base b : Scanner.bases) {
			int color = b.status().equals("Intact") ? 0xFF55FF77 : b.status().equals("Partial") ? 0xFFFFDD55 : 0xFFFF5566;
			box(b.box(), color);
			if (Module.BASES.is("Tracers")) tracer(b.box(), color);
			Gizmos.billboardText(b.type() + " [" + b.status().toUpperCase(java.util.Locale.ROOT) + "]",
				b.box().getCenter().add(0, b.box().getYsize() / 2 + 2, 0), TextGizmo.Style.forColorAndCentered(color)).setAlwaysOnTop();
		}
		for (Scanner.Chunk c : Scanner.CHUNKS.values()) {
			if (Module.STORAGE.enabled)
				for (Scanner.Found f : c.storage) {
					if (!Module.STORAGE.is(f.group())) continue;
					String name = switch (f.group()) {
						case "Chests" -> "Chest color";
						case "Shulkers" -> "Shulker color";
						case "Ender chests" -> "Ender color";
						case "Hoppers" -> "Hopper color";
						default -> "Furnace color";
					};
					int color = Module.STORAGE.s(name).color();
					box(new AABB(f.pos()), color);
					if (Module.STORAGE.is("Tracers") && drawn < LIMIT) tracer(new AABB(f.pos()), color);
				}
			if (Module.BLOCKS.enabled)
				for (Scanner.Found f : c.blocks) {
					if (!Module.BLOCKS.is(f.group())) continue;
					int color = switch (f.group()) {
						case "Spawners" -> 0xFF00E5FF;
						case "Diamonds" -> 0xFF55CCFF;
						case "Debris" -> 0xFFFF8844;
						case "Redstone" -> 0xFFFF3344;
						case "Beacons" -> 0xFFFFFFAA;
						default -> 0xFF8B5CF6;
					};
					box(new AABB(f.pos()), color);
					if (Module.BLOCKS.is("Tracers") && drawn < LIMIT) tracer(new AABB(f.pos()), color);
				}
			if (Module.DIFF.enabled)
				for (Scanner.Change ch : c.changes)
					if (Module.DIFF.is(ch.placed() ? "Placed" : "Broken")) box(new AABB(ch.pos()), ch.placed() ? 0xFF00E5FF : 0xFFFF3344);
			if (Module.GEOMETRY.enabled) {
				for (Scanner.Found f : c.tunnels) box(new AABB(f.pos()), 0xFF8B5CF6);
				for (Scanner.Found f : c.lights) box(new AABB(f.pos()), 0xFFFFEE55);
			}
			if (Module.TRAILS.enabled) {
				boolean visited = c.flowing > 0;
				if (visited ? Module.TRAILS.is("Visited") : Module.TRAILS.is("New") && c.sources > 0) {
					double y = mc.player.getBlockY() - 1;
					box(new AABB(c.cx << 4, y, c.cz << 4, (c.cx << 4) + 16, y + 0.1, (c.cz << 4) + 16), visited ? 0xFF33DD66 : 0xFFDD3344);
				}
			}
		}
		if (Module.ENTITIES.enabled) {
			int color = Module.ENTITIES.s("Color").color();
			for (Entity e : mc.level.entitiesForRendering()) {
				String id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
				String group = id.endsWith("chest_minecart") || id.endsWith("hopper_minecart") || id.endsWith("chest_boat")
					|| id.endsWith("chest_raft") ? "Carts/boats" : id.equals("villager") ? "Villagers"
					: id.endsWith("item_frame") || id.equals("armor_stand") ? "Frames/stands" : null;
				if (group == null || !Module.ENTITIES.is(group)) continue;
				box(e.getBoundingBox(), color);
				if (Module.ENTITIES.is("Tracers")) tracer(e.getBoundingBox(), color);
			}
		}
		for (Player p : Actions.nearby(mc, Module.NAMETAGS.enabled ? 512 : Module.RADAR.s("Radius").value)) {
			boolean close = mc.player.distanceTo(p) <= Module.RADAR.s("Radius").value;
			if (Module.RADAR.enabled && close) {
				int color = Module.RADAR.s("Color").color();
				if (Module.RADAR.is("Boxes")) box(p.getBoundingBox(), color);
				if (Module.RADAR.is("Tracers")) tracer(p.getBoundingBox(), color);
			}
			// our own label, so sneaking doesn't dim it
			if (Module.NAMETAGS.enabled)
				Gizmos.billboardText(p.getName().getString(), p.position().add(0, p.getBbHeight() + 0.6, 0),
					TextGizmo.Style.whiteAndCentered()).setAlwaysOnTop();
		}
	}
}
