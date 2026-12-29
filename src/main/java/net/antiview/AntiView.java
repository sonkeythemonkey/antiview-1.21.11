package net.antiview;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import net.antiview.core.Sequence;
import net.antiview.core.ViewerCount;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AntiView implements ClientModInitializer, Sequence.Host {
    public static final Logger LOG = LoggerFactory.getLogger("AntiView");
    private static AntiView instance;

    private Config config;
    private Sequence sequence;
    private final List<Pattern> patterns = new ArrayList<>();
    private final Set<String> spectating = new HashSet<>();
    private final Set<String> visible = new HashSet<>();
    private final Map<String, String> captured = new HashMap<>();
    private boolean capture, wasDead;
    private String lastSidebar = "";
    private Pattern spectatorPattern;
    private long primedAt;

    @Override
    public void onInitializeClient() {
        instance = this;
        config = Config.load();
        sequence = new Sequence(this, config.timing);
        compile();
    }

    public static AntiView get() { return instance; }

    private static long now() { return System.currentTimeMillis(); }

    private void compile() {
        patterns.clear();
        try {
            spectatorPattern = Pattern.compile(config.viewerPattern);
        } catch (PatternSyntaxException | NullPointerException e) {
            LOG.error("Invalid viewerPattern, using the default", e);
            spectatorPattern = Pattern.compile(ViewerCount.DEFAULT);
        }
        for (String p : config.messagePatterns) {
            try {
                patterns.add(Pattern.compile(p));
            } catch (PatternSyntaxException | NullPointerException e) {
                LOG.error("Ignoring invalid pattern: {}", p, e);
            }
        }
    }

    private boolean onTargetServer() {
        if (config.serverHosts.isEmpty()) return true;
        ServerData server = Minecraft.getInstance().getCurrentServer();
        if (server == null) return false;
        String host = server.ip.toLowerCase(Locale.ROOT).split(":")[0];
        return config.serverHosts.stream().map(h -> h.toLowerCase(Locale.ROOT))
                .anyMatch(h -> host.equals(h) || host.endsWith("." + h));
    }

    @Override
    public boolean send(String command) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null || !onTargetServer()) return false;
        connection.sendCommand(command);
        return true;
    }

    @Override
    public void notify(String message) {
        LOG.info(message);
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) client.player.displayClientMessage(Component.literal("[AntiView] " + message), false);
    }

    /** System chat, action bar, title, subtitle and boss bar text. Player chat is deliberately not read. */
    public void onText(String source, String text) {
        if (capture) LOG.info("[capture] {}: {}", source, text);
        if (!config.enabled || !onTargetServer()) return;
        sequence.serverMessage(text);
        if (!source.equals("system") && ViewerCount.read(text, spectatorPattern) > 0) {
            sequence.signal(source + " spectator count", now());
            return;
        }
        String plain = text.replaceAll("\u00a7.", "");
        for (Pattern p : patterns) {
            if (p.matcher(plain).find()) {
                sequence.signal(source + " message", now());
                return;
            }
        }
    }

    public void onJoin() {
        primedAt = now() + 5000; // what is already there on join is a baseline, not a new viewer
        spectating.clear();
        visible.clear();
        captured.clear();
        onWorldSwitch();
    }

    public void onWorldSwitch() {
        if (capture) LOG.info("[capture] world switch -> {}",
                Minecraft.getInstance().level == null ? "?" : Minecraft.getInstance().level.dimension());
        if (!wasDead) sequence.worldSwitched(now()); // a death respawn is not a world switch
        wasDead = false;
    }

    public void onTick() {
        Minecraft client = Minecraft.getInstance();
        ClientPacketListener connection = client.getConnection();
        boolean ready = client.player != null && client.level != null && !client.player.isDeadOrDying();
        if (client.player != null) wasDead = client.player.isDeadOrDying();
        sequence.tick(now(), ready);
        if (!ready || connection == null || !config.enabled || !onTargetServer()) return;
        int viewers = spectatorCount(client.level.getScoreboard());
        sequence.spectators(viewers, now());
        boolean primed = now() >= primedAt;
        Set<String> watched = new HashSet<>();
        for (String n : config.watcherNames) watched.add(String.valueOf(n).toLowerCase(Locale.ROOT));
        if (watched.isEmpty() && !capture) return;

        for (PlayerInfo info : connection.getOnlinePlayers()) {
            String name = info.getProfile().name().toLowerCase(Locale.ROOT);
            if (capture) {
                String mode = String.valueOf(info.getGameMode());
                if (!mode.equals(captured.put(name, mode))) LOG.info("[capture] tab: {} {}", name, mode);
            }
            if (!watched.contains(name)) continue;
            if (info.getGameMode() != GameType.SPECTATOR) spectating.remove(name);
            else if (spectating.add(name) && primed) sequence.signal(name + " entered spectator", now());
        }

        Set<String> present = new HashSet<>();
        for (Player other : client.level.players()) {
            if (other == client.player) continue;
            String name = other.getGameProfile().name().toLowerCase(Locale.ROOT);
            present.add(name);
            if (visible.add(name)) {
                if (capture) LOG.info("[capture] entity appeared: {}", name);
                if (primed && watched.contains(name)) sequence.signal(name + " appeared nearby", now());
            }
        }
        visible.retainAll(present);
    }

    /** Reads the count from the sidebar; 0 when there is no such line. */
    private int spectatorCount(Scoreboard board) {
        Objective sidebar = board.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (sidebar == null) return 0;
        StringBuilder all = new StringBuilder();
        int count = 0;
        for (PlayerScoreEntry entry : board.listPlayerScores(sidebar)) {
            if (entry.isHidden()) continue;
            String line = PlayerTeam.formatNameForTeam(board.getPlayersTeam(entry.owner()), entry.ownerName())
                    .getString() + " "
                    + entry.formatValue(sidebar.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT)).getString();
            all.append(line).append(" | ");
            count = Math.max(count, ViewerCount.read(line, spectatorPattern));
        }
        if (capture && !all.toString().equals(lastSidebar)) {
            lastSidebar = all.toString();
            LOG.info("[capture] sidebar: {}", lastSidebar);
        }
        return count;
    }

    /** @return true if this was an AntiView command and must not reach the server */
    public boolean onCommand(String command) {
        String[] a = command.trim().split("\\s+");
        if (!a[0].equalsIgnoreCase("antiview")) return false;
        String sub = a.length > 1 ? a[1].toLowerCase(Locale.ROOT) : "status";
        String arg = a.length > 2 ? a[2] : "";
        switch (sub) {
            case "on", "off" -> {
                config.enabled = sub.equals("on");
                if (!config.enabled) sequence.cancel();
                config.save();
                notify("AntiView " + sub);
            }
            case "status" -> notify("enabled=" + config.enabled + ", state=" + sequence.state()
                    + ", targetServer=" + onTargetServer() + ", watching=" + config.watcherNames);
            case "test" -> sequence.start("manual test", now());
            case "capture" -> {
                capture = arg.equalsIgnoreCase("on");
                captured.clear();
                visible.clear();
                notify("capture " + (capture ? "on, writing to logs/latest.log" : "off"));
            }
            case "watch", "unwatch" -> {
                config.watcherNames.removeIf(arg::equalsIgnoreCase);
                if (sub.equals("watch") && !arg.isEmpty()) config.watcherNames.add(arg);
                config.save();
                notify("watching " + config.watcherNames);
            }
            case "reload" -> {
                config = Config.load();
                sequence.settings(config.timing);
                compile();
                notify("config reloaded");
            }
            default -> notify("/antiview on|off|status|test|capture on|off|watch <name>|unwatch <name>|reload");
        }
        return true;
    }
}
