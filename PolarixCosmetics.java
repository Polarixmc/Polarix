package gg.arkogtag.polarix;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Local cosmetic preferences; this does not publish cosmetics to other players. */
public final class PolarixCosmetics {
    private static String cape = "POLAR";
    private static boolean capeEnabled = true;
    private static String cosmetic = "NONE";

    private PolarixCosmetics() {}

    public static synchronized void load() {
        Path file = configPath();
        if (!Files.isRegularFile(file)) return;
        try {
            JsonObject json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            cape = valid(json.has("cape") ? json.get("cape").getAsString() : "", "POLAR", "WAVE", "CLASSIC");
            capeEnabled = !json.has("capeEnabled") || json.get("capeEnabled").getAsBoolean();
            cosmetic = valid(json.has("cosmetic") ? json.get("cosmetic").getAsString() : "", "NONE", "ICE HALO", "AURORA", "FROST");
        } catch (Exception ignored) {
            // Invalid optional preferences must never prevent startup.
        }
    }

    public static synchronized String cape() { return cape; }
    public static synchronized boolean capeEnabled() { return capeEnabled; }
    public static synchronized String cosmetic() { return cosmetic; }

    public static synchronized void setCape(String value) {
        cape = valid(value, "POLAR", "POLAR", "WAVE", "CLASSIC");
        save();
    }

    public static synchronized void setCapeEnabled(boolean value) {
        capeEnabled = value;
        save();
    }

    public static synchronized void setCosmetic(String value) {
        cosmetic = valid(value, "NONE", "NONE", "ICE HALO", "AURORA", "FROST");
        save();
    }

    private static String valid(String value, String fallback, String... allowed) {
        for (String candidate : allowed) if (candidate.equals(value)) return candidate;
        return fallback;
    }

    private static Path configPath() {
        return Minecraft.getInstance().gameDirectory.toPath()
                .resolve("config").resolve("polarix-cosmetics.json");
    }

    private static void save() {
        try {
            Path file = configPath();
            Files.createDirectories(file.getParent());
            JsonObject json = new JsonObject();
            json.addProperty("cape", cape);
            json.addProperty("capeEnabled", capeEnabled);
            json.addProperty("cosmetic", cosmetic);
            Files.writeString(file, json.toString());
        } catch (IOException ignored) {
            // Optional cosmetics must not interrupt gameplay.
        }
    }
}
