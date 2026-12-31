package com.chronos;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class Actions {
	static ArmorStand camera;
	private static final Set<UUID> inside = new HashSet<>();
	private static final Map<String, Long> heard = new HashMap<>();
	private static int rtpTimer, previousSlot = -1;
	private static boolean listening;

	private static final SoundEventListener SOUNDS = (sound, events, range) -> {
		Module m = Module.SOUNDS;
		if (!m.enabled) return;
		String id = sound.getIdentifier().getPath();
		String group = id.contains("chest") || id.contains("barrel") || id.contains("shulker") ? "Storage"
			: id.contains("piston") ? "Pistons" : id.contains("amethyst") ? "Amethyst"
			: id.contains("portal") || id.contains("furnace") ? "Portal/furnace" : null;
		if (group == null || !m.is(group)) return;
		String line = group + " sound at " + (int) sound.getX() + " " + (int) sound.getY() + " " + (int) sound.getZ();
		long now = System.currentTimeMillis();
		if (now - heard.getOrDefault(line, 0L) < 10_000) return;
		heard.put(line, now);
		Hud.feed(line);
	};

	static void chime(Minecraft mc) {
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.0F));
	}

	static List<Player> nearby(Minecraft mc, double radius) {
		List<Player> list = new ArrayList<>();
		for (Entity e : mc.level.entitiesForRendering())
			if (e instanceof Player p && p != mc.player && mc.player.distanceTo(p) <= radius) list.add(p);
		list.sort(Comparator.comparingDouble(mc.player::distanceToSqr));
		return list;
	}

	static void tick(Minecraft mc) {
		if (!listening) {
			mc.getSoundManager().addListener(SOUNDS);
			listening = true;
		}
		radar(mc);
		logout(mc);
		tool(mc);
		freecam(mc);
		rtp(mc);
	}

	private static void radar(Minecraft mc) {
		Set<UUID> now = new HashSet<>();
		for (Player p : nearby(mc, Module.RADAR.s("Radius").value)) {
			now.add(p.getUUID());
			if (Module.LOGGER.enabled && !inside.contains(p.getUUID())) {
				String text = p.getName().getString() + " entered at " + p.blockPosition().toShortString();
				Chronos.LOG.info(text);
				Hud.alert(text);
				chime(mc);
			}
		}
		inside.clear();
		inside.addAll(now);
	}

	private static void logout(Minecraft mc) {
		Module m = Module.LOGOUT;
		if (!m.enabled || mc.player.isCreative() || mc.player.isSpectator()) return;
		String why = null;
		if (mc.player.getHealth() > 0 && mc.player.getHealth() <= m.s("Hearts").i() * 2) why = "low health";
		else if (m.is("On player") && !nearby(mc, m.s("Player range").value).isEmpty()) why = "player nearby";
		if (why == null) return;
		m.enabled = false; // so you can rejoin without being kicked again
		Config.save();
		mc.player.connection.getConnection().disconnect(Component.literal("Chronos Auto-Logout: " + why));
	}

	private static void tool(Minecraft mc) {
		var inv = mc.player.getInventory();
		boolean mining = Module.TOOL.enabled && mc.gui.screen() == null && mc.options.keyAttack.isDown()
			&& mc.hitResult instanceof BlockHitResult;
		if (!mining) {
			if (previousSlot >= 0) inv.setSelectedSlot(previousSlot);
			previousSlot = -1;
			return;
		}
		BlockState state = mc.level.getBlockState(((BlockHitResult) mc.hitResult).getBlockPos());
		if (state.isAir()) return;
		int best = inv.getSelectedSlot();
		for (int i = 0; i < 9; i++)
			if (inv.getItem(i).getDestroySpeed(state) > inv.getItem(best).getDestroySpeed(state)) best = i;
		if (best == inv.getSelectedSlot()) return;
		if (previousSlot < 0) previousSlot = inv.getSelectedSlot();
		inv.setSelectedSlot(best);
	}

	private static void freecam(Minecraft mc) {
		Module m = Module.FREECAM;
		if (camera != null && (camera.level() != mc.level || mc.player.hurtTime > 0)) m.enabled = false;
		if (!m.enabled) {
			if (camera != null) mc.setCameraEntity(mc.player);
			camera = null;
			return;
		}
		if (camera == null) {
			camera = new ArmorStand(mc.level, mc.player.getX(), mc.player.getY(), mc.player.getZ());
			mc.setCameraEntity(camera);
		}
		camera.setOldPosAndRot();
		if (mc.gui.screen() != null) return;
		double f = (mc.options.keyUp.isDown() ? 1 : 0) - (mc.options.keyDown.isDown() ? 1 : 0);
		double s = (mc.options.keyLeft.isDown() ? 1 : 0) - (mc.options.keyRight.isDown() ? 1 : 0);
		double up = (mc.options.keyJump.isDown() ? 1 : 0) - (mc.options.keyShift.isDown() ? 1 : 0);
		double yaw = Math.toRadians(mc.player.getYRot());
		camera.setPos(camera.position().add(new Vec3(s * Math.cos(yaw) - f * Math.sin(yaw), up,
			f * Math.cos(yaw) + s * Math.sin(yaw)).scale(m.s("Speed").value)));
	}

	static void aimCamera(Minecraft mc) {
		if (camera == null) return;
		camera.setYRot(mc.player.getYRot());
		camera.setXRot(mc.player.getXRot());
		camera.yRotO = mc.player.getYRot();
		camera.xRotO = mc.player.getXRot();
		camera.setYHeadRot(mc.player.getYRot());
		camera.yHeadRotO = mc.player.getYRot();
	}

	private static void rtp(Minecraft mc) {
		Module m = Module.RTP;
		if (!m.enabled) {
			rtpTimer = 0;
			return;
		}
		if (rtpTimer == 0 || rtpTimer > m.s("Cooldown s").i() * 20) {
			if (rtpTimer > 0 && golden(mc)) {
				m.enabled = false;
				Hud.alert("Golden Zone: " + mc.player.blockPosition().toShortString());
				chime(mc);
				return;
			}
			mc.player.connection.sendCommand("rtp");
			rtpTimer = 0;
		}
		rtpTimer++;
	}

	private static boolean golden(Minecraft mc) {
		Module m = Module.RTP;
		double x = Math.abs(mc.player.getX()), z = Math.abs(mc.player.getZ());
		BlockPos pos = mc.player.blockPosition();
		if (Math.max(x, z) >= m.s("Zone limit").value) return false;
		if (m.is("Spawn buffer") && Math.max(x, z) < m.s("Buffer size").value) return false;
		if (m.is("Skip highways") && Math.min(x, z) < 500) return false;
		return !m.is("Skip oceans") || !mc.level.getBiome(pos).is(BiomeTags.IS_OCEAN);
	}
}
