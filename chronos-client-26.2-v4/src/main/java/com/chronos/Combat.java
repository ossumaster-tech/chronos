package com.chronos;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.EntityHitResult;

final class Combat {
	private static int clicks, resetTicks, lastHurt;
	private static boolean reachChanged;

	static void tick(Minecraft mc) {
		if (mc.gameMode == null || mc.player.isSpectator()) return;
		if (Module.TOTEM.enabled) totem(mc);
		movement(mc);
		if (Module.ARMOR.enabled) armor(mc);
		if (mc.gui.screen() != null || mc.player.isUsingItem()) return;
		boolean holding = mc.options.keyAttack.isDown();
		if (Module.AIM.enabled && holding) aim(mc);
		if (Module.CLICKER.enabled && holding && mc.hitResult instanceof EntityHitResult click) {
			// 20 ticks a second: add the CPS each tick, click every time it passes 20
			clicks += Module.CLICKER.s("CPS").i();
			if (clicks >= 20) {
				clicks -= 20;
				attack(mc, click.getEntity());
			}
			return;
		}
		if (mc.player.getAttackStrengthScale(0) < 1) return;

		if (Module.KILL_AURA.enabled) {
			Entity best = null;
			double bestDist = Module.REACH.enabled ? Module.REACH.s("Blocks").value : 3;
			for (Entity e : mc.level.entitiesForRendering()) {
				if (!isTarget(mc, e)) continue;
				double d = mc.player.getEyePosition().distanceTo(e.getBoundingBox().getCenter());
				if (d <= bestDist) {
					best = e;
					bestDist = d;
				}
			}
			if (best != null && critReady(mc)) attack(mc, best);
		} else if (Module.TRIGGER.enabled
				&& mc.hitResult instanceof EntityHitResult hit && isTarget(mc, hit.getEntity()) && critReady(mc)) {
			attack(mc, hit.getEntity());
		}
	}

	private static boolean isTarget(Minecraft mc, Entity e) {
		if (e == mc.player || !(e instanceof LivingEntity living) || !living.isAlive()) return false;
		if (!mc.player.hasLineOfSight(e)) return false;
		if (e instanceof Player p) return Module.KILL_AURA.is("Players") && !p.isSpectator() && !p.isCreative();
		return e instanceof Enemy;
	}

	private static void attack(Minecraft mc, Entity e) {
		boolean breakShield = Module.WEAPON.enabled && e instanceof LivingEntity l && l.isBlocking();
		if (breakShield || Module.WEAPON.enabled) {
			for (int i = 0; i < 9; i++) {
				if (!mc.player.getInventory().getItem(i).is(breakShield ? ItemTags.AXES : ItemTags.SWORDS)) continue;
				mc.player.getInventory().setSelectedSlot(i);
				break;
			}
		}
		mc.gameMode.attack(mc.player, e);
		if (Module.SPRINT_RESET.enabled) resetTicks = 2;
		mc.player.swing(InteractionHand.MAIN_HAND);
	}

	/** With Jump Crits on, hold the hit until you're falling. */
	private static boolean critReady(Minecraft mc) {
		if (!Module.CRITS.enabled || mc.player.isInWater() || mc.player.onClimbable()) return true;
		if (mc.player.onGround()) {
			mc.player.jumpFromGround();
			return false;
		}
		if (mc.player.getDeltaMovement().y >= 0) return false;
		mc.player.setSprinting(false); // sprinting cancels crits
		return true;
	}

	private static void armor(Minecraft mc) {
		if (mc.player.containerMenu != mc.player.inventoryMenu || mc.gui.screen() != null) return;
		for (int i = 0; i < 36; i++) {
			var equip = mc.player.getInventory().getItem(i).get(DataComponents.EQUIPPABLE);
			if (equip == null || equip.slot().getType() != EquipmentSlot.Type.HUMANOID_ARMOR
					|| !mc.player.getItemBySlot(equip.slot()).isEmpty()) continue;
			mc.gameMode.handleContainerInput(0, i < 9 ? i + 36 : i, 0, ContainerInput.QUICK_MOVE, mc.player);
			return;
		}
	}

	private static void movement(Minecraft mc) {
		if (resetTicks > 0) {
			resetTicks--;
			mc.player.setSprinting(false);
		} else if (Module.SPRINT.enabled && mc.options.keyUp.isDown() && !mc.player.isShiftKeyDown()
				&& !mc.player.horizontalCollision && mc.player.getFoodData().getFoodLevel() > 6) {
			mc.player.setSprinting(true);
		}

		// scale the push on the first tick of being hurt
		if (Module.VELOCITY.enabled && mc.player.hurtTime > 0 && mc.player.hurtTime > lastHurt) {
			double keep = Module.VELOCITY.s("Keep percent").value / 100;
			Vec3 v = mc.player.getDeltaMovement();
			mc.player.setDeltaMovement(v.x * keep, v.y, v.z * keep);
		}
		lastHurt = mc.player.hurtTime;

		var reach = mc.player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);
		if (reach != null) {
			double wanted = Module.REACH.enabled ? Module.REACH.s("Blocks").value : 3;
			// only touch it when Reach is on, or to undo our own change
			if (Module.REACH.enabled || reachChanged) reach.setBaseValue(wanted);
			reachChanged = Module.REACH.enabled;
		}
	}

	private static void aim(Minecraft mc) {
		Vec3 eye = mc.player.getEyePosition();
		Vec3 look = mc.player.getViewVector(1);
		Entity best = null;
		double bestDot = 0.85; // about a 30 degree cone
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!isTarget(mc, e)) continue;
			Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
			double dot = to.normalize().dot(look);
			if (to.length() <= 4.5 && dot > bestDot) {
				best = e;
				bestDot = dot;
			}
		}
		if (best == null) return;
		Vec3 to = best.getBoundingBox().getCenter().subtract(eye);
		float yaw = (float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90;
		float pitch = (float) -Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z)));
		float step = (float) Module.AIM.s("Strength").value;
		mc.player.setYRot(mc.player.getYRot() + Mth.wrapDegrees(yaw - mc.player.getYRot()) * step);
		mc.player.setXRot(mc.player.getXRot() + (pitch - mc.player.getXRot()) * step);
	}

	private static void totem(Minecraft mc) {
		// container 0 is the player's own inventory; don't click while another one is open
		if (mc.player.containerMenu != mc.player.inventoryMenu) return;
		if (mc.player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) return;
		for (int i = 0; i < 36; i++) {
			if (!mc.player.getInventory().getItem(i).is(Items.TOTEM_OF_UNDYING)) continue;
			int slot = i < 9 ? i + 36 : i;
			// SWAP with button 40 = swap that slot with the offhand
			mc.gameMode.handleContainerInput(0, slot, 40, ContainerInput.SWAP, mc.player);
			return;
		}
	}
}
