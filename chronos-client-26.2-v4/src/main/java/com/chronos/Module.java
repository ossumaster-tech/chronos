package com.chronos;

import java.util.ArrayList;
import java.util.List;

final class Module {
	enum Cat { HUNTING("Base Hunting"), AWARENESS("Awareness"), UTILITY("Utility"), COMBAT("Combat"); final String title; Cat(String t) { title = t; } }
	enum Type { TOGGLE, SLIDER, COLOR }

	static final class Setting {
		final String name;
		final Type type;
		final double min, max;
		double value; // toggle: 0/1, color: hue 0..1

		Setting(String name, Type type, double min, double max, double value) {
			this.name = name; this.type = type; this.min = min; this.max = max; this.value = value;
		}

		boolean on() { return value > 0.5; }
		int i() { return (int) Math.round(value); }
		int color() { return 0xFF000000 | java.awt.Color.HSBtoRGB((float) value, 0.85F, 1F); }
	}

	static final List<Module> ALL = new ArrayList<>();

	final String name, description;
	final Cat cat;
	final List<Setting> settings = new ArrayList<>();
	boolean enabled, expanded, keyWasDown;
	int key = -1;

	private Module(Cat cat, String name, String description) {
		this.cat = cat; this.name = name; this.description = description;
		ALL.add(this);
	}

	private Module toggle(String n, boolean v) { settings.add(new Setting(n, Type.TOGGLE, 0, 1, v ? 1 : 0)); return this; }
	private Module slider(String n, double min, double max, double v) { settings.add(new Setting(n, Type.SLIDER, min, max, v)); return this; }
	private Module color(String n, double hue) { settings.add(new Setting(n, Type.COLOR, 0, 1, hue)); return this; }

	Setting s(String n) {
		for (Setting s : settings) if (s.name.equals(n)) return s;
		throw new IllegalArgumentException(name + " has no setting " + n);
	}

	boolean is(String n) { return s(n).on(); }

	static final Module RTP = new Module(Cat.HUNTING, "Auto-RTP", "Runs /rtp until you land in the Golden Zone")
		.slider("Cooldown s", 5, 120, 15).slider("Zone limit", 5000, 100000, 50000)
		.toggle("Spawn buffer", true).slider("Buffer size", 500, 10000, 2000)
		.toggle("Skip highways", false).toggle("Skip oceans", true);
	static final Module BASES = new Module(Cat.HUNTING, "Base Classifier", "Stashes, farms, casinos and main bases")
		.toggle("Stash", true).toggle("Farm", true).toggle("Casino", true).toggle("Main", true)
		.toggle("Intact", true).toggle("Partial", true).toggle("Griefed", true).toggle("Tracers", false);
	static final Module STORAGE = new Module(Cat.HUNTING, "Storage ESP", "Boxes on containers")
		.toggle("Chests", true).color("Chest color", 0.11).toggle("Shulkers", true).color("Shulker color", 0.83)
		.toggle("Ender chests", true).color("Ender color", 0.73).toggle("Hoppers", true).color("Hopper color", 0.55)
		.toggle("Furnaces", true).color("Furnace color", 0.0).toggle("Tracers", false);
	static final Module ENTITIES = new Module(Cat.HUNTING, "Entity ESP", "Minecarts, boats, villagers, frames")
		.toggle("Carts/boats", true).toggle("Villagers", true).toggle("Frames/stands", true)
		.toggle("Tracers", false).color("Color", 0.6);
	static final Module DIFF = new Module(Cat.HUNTING, "Time Machine", "Blocks placed or dug since first seen")
		.toggle("Placed", true).toggle("Broken", true);
	static final Module SOUNDS = new Module(Cat.HUNTING, "Sound Sniffer", "Logs where telltale sounds play")
		.toggle("Storage", true).toggle("Pistons", true).toggle("Amethyst", true).toggle("Portal/furnace", true);
	static final Module TRAILS = new Module(Cat.HUNTING, "Chunk Trails", "Liquid-flow guess: red new, green visited")
		.toggle("New", true).toggle("Visited", true);
	static final Module GEODE = new Module(Cat.HUNTING, "Geode Detector", "Dense grown amethyst")
		.slider("Threshold", 3, 60, 12);
	static final Module GEOMETRY = new Module(Cat.HUNTING, "Tunnel & Light", "1x2 tunnels and unexplained light")
		.toggle("Tunnels", true).toggle("Light", true);

	static final Module BLOCKS = new Module(Cat.HUNTING, "Block ESP", "Chosen blocks through walls")
		.toggle("Spawners", true).toggle("Portals", true).toggle("Beacons", true).toggle("Obsidian", false)
		.toggle("Redstone", false).toggle("Diamonds", false).toggle("Debris", false).toggle("Tracers", false);

	static final Module KILL_AURA = new Module(Cat.COMBAT, "KillAura", "Attacks targets in reach").toggle("Players", false);
	static final Module TRIGGER = new Module(Cat.COMBAT, "TriggerBot", "Attacks what you aim at");
	static final Module AIM = new Module(Cat.COMBAT, "Aim Assist", "Eases aim while attack is held").slider("Strength", 0.05, 0.6, 0.25);
	static final Module CLICKER = new Module(Cat.COMBAT, "Auto Clicker", "Repeats hits while attack is held").slider("CPS", 6, 14, 10);
	static final Module REACH = new Module(Cat.COMBAT, "Reach", "Longer entity reach, server may reject").slider("Blocks", 3, 4.5, 3.5);
	static final Module VELOCITY = new Module(Cat.COMBAT, "Velocity", "Cuts knockback").slider("Keep percent", 0, 100, 75);
	static final Module SPRINT = new Module(Cat.COMBAT, "Sprint", "Sprint when walking forward");
	static final Module SPRINT_RESET = new Module(Cat.COMBAT, "Sprint Reset", "Re-sprint after hits");
	static final Module CRITS = new Module(Cat.COMBAT, "Jump Crits", "Jump, then hit while falling");
	static final Module WEAPON = new Module(Cat.COMBAT, "Auto Weapon", "Sword before hitting, axe for shields");
	static final Module ARMOR = new Module(Cat.COMBAT, "Auto Armor", "Fills empty armor slots");
	static final Module TOTEM = new Module(Cat.COMBAT, "AutoTotem", "Keeps a totem in your offhand");

	static final Module RADAR = new Module(Cat.AWARENESS, "Player Radar", "Players in range")
		.slider("Radius", 16, 128, 64).toggle("Boxes", true).toggle("Tracers", false).color("Color", 0.95);
	static final Module NAMETAGS = new Module(Cat.AWARENESS, "Nametags", "Full-bright names through walls");
	static final Module LOGGER = new Module(Cat.AWARENESS, "Radar Logger", "Chime and log when someone arrives (uses radar radius)");
	static final Module LOGOUT = new Module(Cat.AWARENESS, "Auto-Logout", "Disconnects on low health or nearby player")
		.slider("Hearts", 1, 10, 4).toggle("On player", false).slider("Player range", 4, 128, 24);

	static final Module TOOL = new Module(Cat.UTILITY, "Auto-Tool", "Fastest hotbar tool while mining");
	static final Module FREECAM = new Module(Cat.UTILITY, "Freecam", "Client-only camera. Stand still first")
		.slider("Speed", 0.2, 3, 1);
}
