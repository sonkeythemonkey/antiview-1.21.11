package net.antiview;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.antiview.core.Sequence;
import net.antiview.core.ViewerCount;
import net.fabricmc.loader.api.FabricLoader;

public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("antiview.json");

    public boolean enabled = true;
    public List<String> serverHosts = new ArrayList<>(List.of("mergemc.net"));
    public Sequence.Settings timing = new Sequence.Settings();
    /** Finds the viewer count; a new key so an older config's pattern is not reused. */
    public String viewerPattern = ViewerCount.DEFAULT;
    /** GUESSES: MergeMC's real wording is unknown. Replace using capture mode. */
    public List<String> messagePatterns = new ArrayList<>(List.of(
            "(?i)^\\W*(?:\\[[^\\]]{1,24}\\]\\s*)?\\.?\\w{3,16} (?:is|started) (?:now )?(?:viewing|spectating|watching) (?:you|your island)\\b",
            "(?i)^\\W*(?:\\[[^\\]]{1,24}\\]\\s*)?you(?:'re| are) (?:now )?(?:being (?:viewed|spectated|watched)|live on (?:merge ?tv|stream))\\b"));
    /** Account names (camera bot, a specific player) watched in the tab list and nearby. */
    public List<String> watcherNames = new ArrayList<>();

    static Config load() {
        if (!Files.exists(FILE)) {
            Config fresh = new Config();
            fresh.save();
            return fresh;
        }
        try {
            Config c = GSON.fromJson(Files.readString(FILE), Config.class);
            if (c == null || c.serverHosts == null || c.timing == null || c.messagePatterns == null
                    || c.watcherNames == null) throw new IllegalStateException("missing or null values");
            return c;
        } catch (IOException | RuntimeException e) {
            AntiView.LOG.error("Bad antiview.json, using defaults (your file is left untouched)", e);
            return new Config();
        }
    }

    void save() {
        try {
            Files.writeString(FILE, GSON.toJson(this));
        } catch (IOException e) {
            AntiView.LOG.error("Could not save antiview.json", e);
        }
    }
}
