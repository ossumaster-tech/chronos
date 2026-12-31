package com.chronos;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Chronos implements ClientModInitializer {
	public static final String MOD_ID = "chronos";
	static final Logger LOG = LoggerFactory.getLogger(MOD_ID);
	private boolean menuWasDown;

	@Override
	public void onInitializeClient() {
		Config.load();
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.level != null && mc.player != null) Render3DUtil.draw(mc);
		});
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "hud"), (graphics, delta) -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.level != null && mc.player != null) Hud.draw(mc, graphics);
		});
	}

	private void tick(Minecraft mc) {
		boolean down = InputConstants.isKeyDown(mc.getWindow(), InputConstants.KEY_RSHIFT);
		if (down && !menuWasDown && mc.player != null && mc.gui.screen() == null) mc.gui.setScreen(new ClickGui());
		menuWasDown = down;

		for (Module m : Module.ALL) {
			boolean pressed = m.key != -1 && InputConstants.isKeyDown(mc.getWindow(), m.key);
			if (pressed && !m.keyWasDown && mc.player != null && mc.gui.screen() == null) {
				m.enabled = !m.enabled;
				Config.save();
			}
			m.keyWasDown = pressed;
		}

		if (mc.level == null || mc.player == null) return;
		Scanner.tick(mc);
		Actions.tick(mc);
		Combat.tick(mc);
	}
}
