package dev.unexpected.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Pengaturan mod, disimpan di config/unexpected.json. */
public final class UnexpectedConfig {
    public double eventFrequency = 1.0;
    public double monsterFrequency = 1.0;
    public double monsterRarity = 1.0;
    public double jumpscareIntensity = 1.0;
    public boolean jumpscares = true;
    public boolean dynamicFog = true;
    public boolean customFogColor = true;
    public boolean nightQuests = true;
    public boolean bloodMoon = true;
    public boolean nightmares = true;
    public boolean ambientSounds = true;
    public boolean biomeEvents = true;
    public boolean herobrine = true;
    public boolean particles = true;
    public boolean music = true;
    /** Saklar per event, misalnya "the_knock": false. */
    public Map<String, Boolean> events = new LinkedHashMap<>();

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static UnexpectedConfig load(Path file) throws IOException {
        UnexpectedConfig config = null;
        if (Files.exists(file)) {
            config = GSON.fromJson(Files.readString(file), UnexpectedConfig.class);
        }
        if (config == null) {
            config = new UnexpectedConfig();
        }
        config.sanitize();
        config.save(file);
        return config;
    }

    public void save(Path file) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Files.writeString(file, GSON.toJson(this));
    }

    public boolean isEventEnabled(String id) {
        return !Boolean.FALSE.equals(events.get(id));
    }

    private void sanitize() {
        eventFrequency = clamp(eventFrequency);
        monsterFrequency = clamp(monsterFrequency);
        monsterRarity = clamp(monsterRarity);
        jumpscareIntensity = clamp(jumpscareIntensity);
        if (events == null) {
            events = new LinkedHashMap<>();
        }
    }

    private static double clamp(double value) {
        return Double.isFinite(value) ? Math.max(0.0, Math.min(3.0, value)) : 1.0;
    }
}
