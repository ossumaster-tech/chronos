package com.chronos;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Panels, search, settings and HUD dragging in one screen. */
final class ClickGui extends Screen {
	private static final int W = 140, H = 14;
	private static final int GLASS = 0xC80D1018, CYAN = 0xFF00E5FF, VIOLET = 0xFF8B5CF6;
	private static final int[] PX = {8, 156, 304, 452};
	private static final int[] PY = {28, 28, 28, 28};
	private static final boolean[] CLOSED = new boolean[4];

	private record Row(int x, int y, Module.Cat cat, Module module, Module.Setting setting) {
		boolean hit(double mx, double my) { return mx >= x && mx < x + W && my >= y && my < y + H; }
	}

	private final List<Row> rows = new ArrayList<>();
	private String query = "";
	private boolean editingHud;
	private Module binding;
	private Row sliding;
	private Module.Cat moving;
	private Hud.Widget widget;
	private int grabX, grabY;

	ClickGui() {
		super(Component.literal("Chronos"));
	}

	@Override
	protected void init() {
		EditBox search = new EditBox(font, 8, 6, 160, 16, Component.literal("Search"));
		search.setResponder(s -> query = s.toLowerCase(Locale.ROOT));
		addRenderableWidget(search);
	}

	private void layout() {
		rows.clear();
		for (Module.Cat c : Module.Cat.values()) {
			int i = c.ordinal(), y = PY[i];
			rows.add(new Row(PX[i], y, c, null, null));
			y += H;
			if (CLOSED[i] && query.isEmpty()) continue;
			for (Module m : Module.ALL) {
				if (m.cat != c || !m.name.toLowerCase(Locale.ROOT).contains(query)) continue;
				rows.add(new Row(PX[i], y, c, m, null));
				y += H;
				if (!m.expanded) continue;
				for (Module.Setting s : m.settings) {
					rows.add(new Row(PX[i], y, c, m, s));
					y += H;
				}
			}
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		g.fill(0, 0, width, height, 0x60000000);
		drag(mx, my);
		super.extractRenderState(g, mx, my, delta);
		g.fill(width - 90, 6, width - 6, 22, editingHud ? VIOLET : GLASS);
		g.text(font, editingHud ? "Done" : "Edit HUD", width - 82, 10, 0xFFFFFFFF, true);
		if (editingHud) {
			for (Hud.Widget w : Hud.Widget.values()) {
				g.fill(w.x, w.y, w.x + w.w, w.y + w.h, 0x808B5CF6);
				g.text(font, w.name(), w.x + 4, w.y + 4, 0xFFFFFFFF, true);
			}
			return;
		}
		layout();
		String hint = null;
		for (Row r : rows) {
			int x = r.x(), y = r.y();
			boolean over = r.hit(mx, my);
			g.fill(x, y, x + W, y + H, over ? 0xE01C2233 : GLASS);
			if (r.module() == null) {
				g.fill(x, y, x + W, y + 1, CYAN);
				g.fill(x, y + H - 1, x + W, y + H, VIOLET);
				g.text(font, r.cat().title, x + 5, y + 3, CYAN, true);
			} else if (r.setting() == null) {
				Module m = r.module();
				if (m.enabled) g.fill(x, y, x + 2, y + H, CYAN);
				g.text(font, m.name, x + 7, y + 3, m.enabled ? 0xFFFFFFFF : 0xFF8A90A0, true);
				if (!m.settings.isEmpty()) g.text(font, m.expanded ? "-" : "+", x + W - 10, y + 3, VIOLET, true);
				if (over) hint = m.description + (m.key == -1 ? "  (middle-click to bind)" : "  [" + keyName(m.key) + "]");
			} else {
				Module.Setting s = r.setting();
				String label = s.name;
				if (s.type == Module.Type.SLIDER) {
					int fill = (int) ((s.value - s.min) / (s.max - s.min) * W);
					g.fill(x, y + H - 2, x + fill, y + H, VIOLET);
					label += ": " + (s.max <= 5 ? String.format(Locale.ROOT, "%.1f", s.value) : String.valueOf(s.i()));
				} else if (s.type == Module.Type.COLOR) {
					g.fill(x + W - 22, y + 3, x + W - 6, y + 11, s.color());
					g.fill(x + (int) (s.value * (W - 2)), y + H - 2, x + (int) (s.value * (W - 2)) + 2, y + H, s.color());
				} else {
					g.fill(x + W - 14, y + 3, x + W - 6, y + 11, s.on() ? CYAN : 0xFF333A4A);
				}
				g.text(font, label, x + 12, y + 3, 0xFFC5C9D6, true);
			}
		}
		if (binding != null) hint = "Press a key for " + binding.name + " (Delete unbinds, Esc cancels)";
		if (hint != null) g.text(font, hint, 8, height - 12, 0xFFFFFFFF, true);
	}

	private void drag(int mx, int my) {
		if (sliding != null) {
			Module.Setting s = sliding.setting();
			double t = Math.clamp((mx - sliding.x()) / (double) (W - 1), 0, 1);
			s.value = s.min + t * (s.max - s.min);
			if (s.max > 5) s.value = Math.round(s.value);
		}
		if (moving != null) {
			PX[moving.ordinal()] = Math.clamp(mx - grabX, 0, Math.max(0, width - W));
			PY[moving.ordinal()] = Math.clamp(my - grabY, 0, Math.max(0, height - H));
		}
		if (widget != null) {
			widget.x = Math.clamp(mx - grabX, 0, Math.max(0, width - widget.w));
			widget.y = Math.clamp(my - grabY, 0, Math.max(0, height - widget.h));
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x(), my = event.y();
		int button = event.button();
		if (button == 0 && mx >= width - 90 && my >= 6 && my < 22) {
			editingHud = !editingHud;
			return true;
		}
		if (editingHud) {
			for (Hud.Widget w : Hud.Widget.values())
				if (mx >= w.x && mx < w.x + w.w && my >= w.y && my < w.y + w.h) {
					widget = w;
					grabX = (int) mx - w.x;
					grabY = (int) my - w.y;
					return true;
				}
			return true;
		}
		layout();
		for (Row r : rows.reversed()) {
			if (!r.hit(mx, my)) continue;
			if (r.module() == null) {
				int i = r.cat().ordinal();
				if (button == 1) CLOSED[i] = !CLOSED[i];
				else {
					moving = r.cat();
					grabX = (int) mx - PX[i];
					grabY = (int) my - PY[i];
				}
			} else if (r.setting() == null) {
				if (button == 0) r.module().enabled = !r.module().enabled;
				else if (button == 1) r.module().expanded = !r.module().expanded;
				else if (button == 2) binding = r.module();
			} else if (r.setting().type == Module.Type.TOGGLE) {
				r.setting().value = r.setting().on() ? 0 : 1;
			} else {
				sliding = r;
			}
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		sliding = null;
		moving = null;
		widget = null;
		return super.mouseReleased(event);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (binding == null) return super.keyPressed(event);
		int key = event.key();
		if (key == InputConstants.KEY_DELETE) binding.key = -1;
		else if (key != InputConstants.KEY_ESCAPE && key != InputConstants.KEY_RSHIFT) {
			binding.key = key;
			binding.keyWasDown = true;
		}
		binding = null;
		return true;
	}

	private static String keyName(int key) {
		return InputConstants.Type.KEYSYM.getOrCreate(key).getDisplayName().getString();
	}

	@Override
	public void removed() {
		Config.save();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
