package com.chronos;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

final class Config {
	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("chronos.json");
	}

	static void save() {
		JsonObject root = new JsonObject();
		for (Module m : Module.ALL) {
			JsonObject o = new JsonObject();
			o.addProperty("enabled", m.enabled);
			o.addProperty("key", m.key);
			for (Module.Setting s : m.settings) o.addProperty("s:" + s.name, s.value);
			root.add(m.name, o);
		}
		for (Hud.Widget w : Hud.Widget.values()) {
			JsonArray a = new JsonArray();
			a.add(w.x);
			a.add(w.y);
			root.add("hud:" + w.name(), a);
		}
		try {
			Files.writeString(file(), new GsonBuilder().setPrettyPrinting().create().toJson(root));
		} catch (Exception e) {
			Chronos.LOG.warn("Could not save config", e);
		}
	}

	static void load() {
		if (!Files.exists(file())) return;
		try {
			JsonObject root = JsonParser.parseString(Files.readString(file())).getAsJsonObject();
			for (Module m : Module.ALL) {
				JsonObject o = root.getAsJsonObject(m.name);
				if (o == null) continue;
				// these act on their own, so they never start switched on
				m.enabled = o.get("enabled").getAsBoolean() && m != Module.RTP && m != Module.FREECAM;
				m.key = o.get("key").getAsInt();
				for (Module.Setting s : m.settings)
					if (o.has("s:" + s.name)) s.value = Math.clamp(o.get("s:" + s.name).getAsDouble(), s.min, s.max);
			}
			for (Hud.Widget w : Hud.Widget.values()) {
				JsonArray a = root.getAsJsonArray("hud:" + w.name());
				if (a == null) continue;
				w.x = a.get(0).getAsInt();
				w.y = a.get(1).getAsInt();
			}
		} catch (Exception e) {
			Chronos.LOG.warn("Could not load config", e);
		}
	}
}
