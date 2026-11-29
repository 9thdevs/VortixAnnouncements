package gg.vortix.announcements;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class VortixAnnouncements extends JavaPlugin implements CommandExecutor, TabCompleter {

    private final MiniMessage miniMessage = MiniMessage.miniMessage();
    private static final Pattern LEGACY_HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final Pattern LEGACY_CODE_PATTERN = Pattern.compile("&([0-9a-fk-orA-FK-OR])");

    private final Map<String, AnnouncementEntry> announcements = new LinkedHashMap<>();
    private BukkitTask broadcastTask;
    private int currentIndex = 0;
    private final Random random = new Random();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadAnnouncements();
        startScheduler();

        var command = getCommand("vortixannounce");
        if (command != null) {
            command.setExecutor(this);
            command.setTabCompleter(this);
        }

        getLogger().info("VortixAnnouncements enabled with " + announcements.size() + " configured entries.");
    }

    @Override
    public void onDisable() {
        stopScheduler();
    }

    public void loadAnnouncements() {
        announcements.clear();
        ConfigurationSection section = getConfig().getConfigurationSection("announcements");
        if (section == null) {
            return;
        }

        for (String id : section.getKeys(false)) {
            boolean enabled = section.getBoolean(id + ".enabled", true);
            List<String> lines = section.getStringList(id + ".lines");
            if (lines.isEmpty()) {
                String singleLine = section.getString(id + ".message");
                if (singleLine != null && !singleLine.isEmpty()) {
                    lines = List.of(singleLine);
                }
            }
            if (!lines.isEmpty()) {
                announcements.put(id.toLowerCase(Locale.ROOT), new AnnouncementEntry(id, enabled, lines));
            }
        }
        currentIndex = 0;
    }

    public void startScheduler() {
        stopScheduler();
        if (!getConfig().getBoolean("settings.enabled", true)) {
            return;
        }

        long intervalSeconds = Math.max(5L, getConfig().getLong("settings.interval-seconds", 180L));
        long intervalTicks = intervalSeconds * 20L;

        broadcastTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            List<AnnouncementEntry> active = announcements.values().stream()
                    .filter(AnnouncementEntry::enabled)
                    .toList();

            if (active.isEmpty()) {
                return;
            }

            AnnouncementEntry selected;
            if (getConfig().getBoolean("settings.sequential", true)) {
                if (currentIndex >= active.size()) {
                    currentIndex = 0;
                }
                selected = active.get(currentIndex);
                currentIndex++;
            } else {
                selected = active.get(random.nextInt(active.size()));
            }

            broadcastAnnouncement(selected);
        }, intervalTicks, intervalTicks);
    }

    public void stopScheduler() {
        if (broadcastTask != null) {
            broadcastTask.cancel();
            broadcastTask = null;
        }
    }

    public void broadcastAnnouncement(AnnouncementEntry entry) {
        String topBorderRaw = getConfig().getString("formatting.top-border", "");
        String prefixRaw = getConfig().getString("formatting.prefix", "");
        String bottomBorderRaw = getConfig().getString("formatting.bottom-border", "");

        Component prefix = parseText(prefixRaw);

        // Sending standard chat components ensures compatibility with both Java and Bedrock (Geyser/Floodgate) clients
        Bukkit.broadcast(Component.empty());
        if (!topBorderRaw.isEmpty()) {
            Bukkit.broadcast(parseText(topBorderRaw));
        }

        List<String> lines = entry.lines();
        for (int i = 0; i < lines.size(); i++) {
            Component lineComponent = parseText(lines.get(i));
            if (i == 0 && !prefixRaw.isEmpty()) {
                Bukkit.broadcast(Component.text(" ").append(prefix).append(lineComponent));
            } else {
                Bukkit.broadcast(Component.text(" ").append(lineComponent));
            }
        }

        if (!bottomBorderRaw.isEmpty()) {
            Bukkit.broadcast(parseText(bottomBorderRaw));
        }
        Bukkit.broadcast(Component.empty());

        playBroadcastSound();
    }

    private void playBroadcastSound() {
        if (!getConfig().getBoolean("settings.sound.enabled", true)) {
            return;
        }
        String soundName = getConfig().getString("settings.sound.name", "BLOCK_NOTE_BLOCK_PLING");
        float volume = (float) getConfig().getDouble("settings.sound.volume", 1.0);
        float pitch = (float) getConfig().getDouble("settings.sound.pitch", 0.8);

        try {
            Sound sound = Sound.valueOf(soundName.toUpperCase(Locale.ROOT));
            for (Player player : Bukkit.getOnlinePlayers()) {
                player.playSound(player.getLocation(), sound, volume, pitch);
            }
        } catch (IllegalArgumentException ignored) {
            getLogger().warning("Invalid sound configured in config.yml: " + soundName);
        }
    }

    /**
     * Parses both MiniMessage tags and legacy &#RRGGBB / &c codes seamlessly.
     */
    public Component parseText(String input) {
        if (input == null || input.isEmpty()) {
            return Component.empty();
        }
        String converted = convertLegacyToMiniMessage(input);
        return miniMessage.deserialize(converted);
    }

    private String convertLegacyToMiniMessage(String text) {
        Matcher hexMatcher = LEGACY_HEX_PATTERN.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (hexMatcher.find()) {
            hexMatcher.appendReplacement(sb, "<#" + hexMatcher.group(1) + ">");
        }
        hexMatcher.appendTail(sb);
        text = sb.toString();

        Matcher codeMatcher = LEGACY_CODE_PATTERN.matcher(text);
        StringBuilder codeSb = new StringBuilder();
        while (codeMatcher.find()) {
            char code = Character.toLowerCase(codeMatcher.group(1).charAt(0));
            String replacement = switch (code) {
                case '0' -> "<black>";
                case '1' -> "<dark_blue>";
                case '2' -> "<dark_green>";
                case '3' -> "<dark_aqua>";
                case '4' -> "<dark_red>";
                case '5' -> "<dark_purple>";
                case '6' -> "<gold>";
                case '7' -> "<gray>";
                case '8' -> "<dark_gray>";
                case '9' -> "<blue>";
                case 'a' -> "<green>";
                case 'b' -> "<aqua>";
                case 'c' -> "<red>";
                case 'd' -> "<light_purple>";
                case 'e' -> "<yellow>";
                case 'f' -> "<white>";
                case 'k' -> "<obfuscated>";
                case 'l' -> "<bold>";
                case 'm' -> "<strikethrough>";
                case 'n' -> "<underlined>";
                case 'o' -> "<italic>";
                case 'r' -> "<reset>";
                default -> codeMatcher.group(0);
            };
            codeMatcher.appendReplacement(codeSb, replacement);
        }
        codeMatcher.appendTail(codeSb);
        return codeSb.toString();
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("vortixannounce.admin")) {
            sender.sendMessage(parseText("<#FF1E1E><bold>VORTIX</bold></#FF1E1E> <dark_gray>»</dark_gray> <red>You do not have permission to use this command.</red>"));
            return true;
        }

        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                reloadConfig();
                loadAnnouncements();
                startScheduler();
                sender.sendMessage(parseText("<#FF1E1E><bold>VORTIX</bold></#FF1E1E> <dark_gray>»</dark_gray> <green>Configuration reloaded! Loaded <white>" + announcements.size() + "</white> announcements.</green>"));
            }
            case "list" -> {
                if (announcements.isEmpty()) {
                    sender.sendMessage(parseText("<#FF1E1E><bold>VORTIX</bold></#FF1E1E> <dark_gray>»</dark_gray> <gray>No announcements configured in config.yml.</gray>"));
                    return true;
                }
                sender.sendMessage(parseText("<#FF1E1E><bold>⚡ VORTIX ANNOUNCEMENTS</bold></#FF1E1E> <dark_gray>(" + announcements.size() + ")</dark_gray>"));
                for (AnnouncementEntry entry : announcements.values()) {
                    String status = entry.enabled() ? "<green>[ENABLED]</green>" : "<red>[DISABLED]</red>";
                    String preview = entry.lines().isEmpty() ? "" : entry.lines().get(0);
                    sender.sendMessage(parseText(" <dark_gray>•</dark_gray> <#FF4C4C>" + entry.id() + "</#FF4C4C> " + status + " <dark_gray>-</dark_gray> <gray>" + preview + "</gray>"));
                }
            }
            case "broadcast" -> {
                if (args.length < 2) {
                    sender.sendMessage(parseText("<#FF1E1E><bold>VORTIX</bold></#FF1E1E> <dark_gray>»</dark_gray> <gray>Usage: <#FF4C4C>/vortixannounce broadcast <id></#FF4C4C></gray>"));
                    return true;
                }
                String targetId = args[1].toLowerCase(Locale.ROOT);
                AnnouncementEntry entry = announcements.get(targetId);
                if (entry == null) {
                    sender.sendMessage(parseText("<#FF1E1E><bold>VORTIX</bold></#FF1E1E> <dark_gray>»</dark_gray> <red>No announcement found with ID '<white>" + args[1] + "</white>'.</red>"));
                    return true;
                }
                broadcastAnnouncement(entry);
                sender.sendMessage(parseText("<#FF1E1E><bold>VORTIX</bold></#FF1E1E> <dark_gray>»</dark_gray> <green>Broadcasted announcement '<white>" + entry.id() + "</white>'.</green>"));
            }
            default -> sendHelp(sender);
        }

        return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(parseText("<#FF1E1E><bold>⚡ VORTIX ANNOUNCEMENTS</bold></#FF1E1E>"));
        sender.sendMessage(parseText(" <dark_gray>•</dark_gray> <#FF4C4C>/vortixannounce reload</#FF4C4C> <dark_gray>-</dark_gray> <gray>Reload config.yml</gray>"));
        sender.sendMessage(parseText(" <dark_gray>•</dark_gray> <#FF4C4C>/vortixannounce list</#FF4C4C> <dark_gray>-</dark_gray> <gray>List configured announcements</gray>"));
        sender.sendMessage(parseText(" <dark_gray>•</dark_gray> <#FF4C4C>/vortixannounce broadcast <id></#FF4C4C> <dark_gray>-</dark_gray> <gray>Broadcast an announcement by ID</gray>"));
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("vortixannounce.admin")) {
            return Collections.emptyList();
        }
        if (args.length == 1) {
            return List.of("reload", "list", "broadcast").stream()
                    .filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT)))
                    .toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("broadcast")) {
            return announcements.values().stream()
                    .map(AnnouncementEntry::id)
                    .filter(id -> id.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT)))
                    .toList();
        }
        return Collections.emptyList();
    }

    public record AnnouncementEntry(String id, boolean enabled, List<String> lines) {}
}
