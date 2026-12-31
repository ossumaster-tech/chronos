package com.chronos;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Player;

final class Hud {
	enum Widget {
		WATERMARK(6, 6), MODULES(6, 40), RADAR(6, 130), FEED(150, 6);
		int x, y, w = 60, h = 20;
		Widget(int x, int y) { this.x = x; this.y = y; }
	}

	private record Toast(String text, long born) {}

	private static final Deque<String> FEED = new ArrayDeque<>();
	private static final List<Toast> TOASTS = new ArrayList<>();

	static void feed(String s) {
		FEED.addFirst(s);
		if (FEED.size() > 7) FEED.removeLast();
	}

	static void alert(String s) {
		feed(s);
		TOASTS.add(new Toast(s, System.currentTimeMillis()));
		if (TOASTS.size() > 4) TOASTS.remove(0);
	}

	static void draw(Minecraft mc, GuiGraphicsExtractor g) {
		card(mc, g, Widget.WATERMARK, List.of("CHRONOS", "XYZ " + mc.player.blockPosition().toShortString()));
		List<String> active = new ArrayList<>();
		for (Module m : Module.ALL) if (m.enabled) active.add(m.name);
		card(mc, g, Widget.MODULES, active);
		List<String> radar = new ArrayList<>();
		if (Module.RADAR.enabled)
			for (Player p : Actions.nearby(mc, Module.RADAR.s("Radius").value))
				radar.add(p.getName().getString() + "  " + p.blockPosition().toShortString() + "  " + (int) mc.player.distanceTo(p) + "m");
		card(mc, g, Widget.RADAR, radar);
		card(mc, g, Widget.FEED, new ArrayList<>(FEED));

		long now = System.currentTimeMillis();
		TOASTS.removeIf(t -> now - t.born() > 4000);
		int y = mc.getWindow().getGuiScaledHeight() - 24;
		for (Toast t : TOASTS) {
			long age = now - t.born();
			int w = mc.font.width(t.text()) + 16;
			// slide in over 250 ms, slide out over the last 250 ms
			double shown = Math.min(1, Math.min(age, 4000 - age) / 250.0);
			int x = mc.getWindow().getGuiScaledWidth() - (int) ((w + 4) * shown);
			g.fill(x, y, x + w, y + 18, 0xE00D1018);
			g.fill(x, y, x + 2, y + 18, 0xFF00E5FF);
			g.text(mc.font, t.text(), x + 8, y + 5, 0xFFFFFFFF, true);
			y -= 21;
		}
	}

	private static void card(Minecraft mc, GuiGraphicsExtractor g, Widget at, List<String> lines) {
		if (lines.isEmpty()) return;
		at.w = lines.stream().mapToInt(mc.font::width).max().orElse(0) + 12;
		at.h = lines.size() * 10 + 6;
		g.fill(at.x, at.y, at.x + at.w, at.y + at.h, 0xB00D1018);
		g.fill(at.x, at.y, at.x + at.w, at.y + 1, 0xFF8B5CF6);
		int y = at.y + 4;
		for (String s : lines) {
			g.text(mc.font, s, at.x + 6, y, y == at.y + 4 ? 0xFF00E5FF : 0xFFE6E6F0, true);
			y += 10;
		}
	}
}
