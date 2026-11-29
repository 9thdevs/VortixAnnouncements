package gg.vortix.announcements;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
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

import java.util.*;

public final class VortixAnnouncements extends JavaPlugin implements CommandExecutor, TabCompleter {

    private final MiniMessage mm = MiniMessage.miniMessage();
    private final Set<UUID> mutedPlayers = new HashSet<>();
    private final List<List<String>> announcementQueue = new ArrayList<>();
    private final Random random = new Random();

    private BukkitTask task;
    private int currentIndex = 0;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadAnnouncements();
        startTask();

        var cmd = getCommand("vortixannouncements");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }
        getLogger().info("VortixAnnouncements enabled!");
    }

    @Override
    public void onDisable() {
        if (task != null) {
            task.cancel();
        }
    }

    private void loadAnnouncements() {
        reloadConfig();
        announcementQueue.clear();
        currentIndex = 0;

        ConfigurationSection section = getConfig().getConfigurationSection("announcements");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                List<String> lines = section.getStringList(key);
                if (!lines.isEmpty()) {
                    announcementQueue.add(lines);
                }
            }
        }
    }

    private void startTask() {
        if (task != null) {
            task.cancel();
        }
        long intervalTicks = Math.max(20L, getConfig().getLong("settings.interval-seconds", 300L) * 20L);
        task = Bukkit.getScheduler().runTaskTimer(this, this::broadcastNext, intervalTicks, intervalTicks);
    }

    public void broadcastNext() {
        if (announcementQueue.isEmpty() || Bukkit.getOnlinePlayers().isEmpty()) {
            return;
        }

        List<String> selected;
        if (getConfig().getBoolean("settings.random-order", false)) {
            selected = announcementQueue.get(random.nextInt(announcementQueue.size()));
        } else {
            if (currentIndex >= announcementQueue.size()) {
                currentIndex = 0;
            }
            selected = announcementQueue.get(currentIndex++);
        }

        sendFormattedAnnouncement(selected);
    }

    private void sendFormattedAnnouncement(List<String> bodyLines) {
        String topBar = getConfig().getString("formatting.top-bar", "");
        String header = getConfig().getString("formatting.header", "");
        String bottomBar = getConfig().getString("formatting.bottom-bar", "");

        List<Component> components = new ArrayList<>();
        components.add(Component.empty());
        if (!topBar.isEmpty()) components.add(mm.deserialize(topBar));
        if (!header.isEmpty()) components.add(mm.deserialize(header));
        components.add(Component.empty());
        for (String line : bodyLines) {
            components.add(mm.deserialize(line));
        }
        if (!bottomBar.isEmpty()) components.add(mm.deserialize(bottomBar));
        components.add(Component.empty());

        boolean playSound = getConfig().getBoolean("sound.enabled", true);
        String soundName = getConfig().getString("sound.type", "ENTITY_EXPERIENCE_ORB_PICKUP");
        float volume = (float) getConfig().getDouble("sound.volume", 0.6);
        float pitch = (float) getConfig().getDouble("sound.pitch", 1.2);

        Sound sound = null;
        if (playSound) {
            try {
                sound = Sound.valueOf(soundName.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
            }
        }

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (mutedPlayers.contains(player.getUniqueId())) {
                continue;
            }
            for (Component c : components) {
                player.sendMessage(c);
            }
            if (sound != null) {
                player.playSound(player.getLocation(), sound, volume, pitch);
            }
        }
    }

    private void sendPrefixed(CommandSender sender, String path, String fallback) {
        String prefix = getConfig().getString("formatting.prefix", "<#EF4444><bold>VORTIX</bold> <dark_gray>» <white>");
        String msg = getConfig().getString(path, fallback);
        sender.sendMessage(mm.deserialize(prefix + msg));
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 0) {
            sendPrefixed(sender, "messages.usage", "Usage: /vortixannouncements <reload|broadcast|next|toggle>");
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);

        switch (sub) {
            case "toggle" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(Component.text("Only players can toggle announcements."));
                    return true;
                }
                if (!player.hasPermission("vortixannouncements.toggle")) {
                    sendPrefixed(player, "messages.no-permission", "No permission.");
                    return true;
                }
                UUID uuid = player.getUniqueId();
                if (mutedPlayers.remove(uuid)) {
                    sendPrefixed(player, "messages.toggled-on", "Auto-announcements enabled.");
                } else {
                    mutedPlayers.add(uuid);
                    sendPrefixed(player, "messages.toggled-off", "Auto-announcements disabled.");
                }
            }
            case "reload" -> {
                if (!sender.hasPermission("vortixannouncements.admin")) {
                    sendPrefixed(sender, "messages.no-permission", "No permission.");
                    return true;
                }
                loadAnnouncements();
                startTask();
                sendPrefixed(sender, "messages.reloaded", "Configuration reloaded.");
            }
            case "next" -> {
                if (!sender.hasPermission("vortixannouncements.admin")) {
                    sendPrefixed(sender, "messages.no-permission", "No permission.");
                    return true;
                }
                broadcastNext();
                sendPrefixed(sender, "messages.next-sent", "Sent the next announcement.");
            }
            case "broadcast" -> {
                if (!sender.hasPermission("vortixannouncements.admin")) {
                    sendPrefixed(sender, "messages.no-permission", "No permission.");
                    return true;
                }
                if (args.length < 2) {
                    sendPrefixed(sender, "messages.usage", "Usage: /vortixannouncements broadcast <message>");
                    return true;
                }
                String raw = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                sendFormattedAnnouncement(List.of("  <white>" + raw));
            }
            default -> sendPrefixed(sender, "messages.usage", "Usage: /vortixannouncements <reload|broadcast|next|toggle>");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1) {
            List<String> subs = new ArrayList<>();
            if (sender.hasPermission("vortixannouncements.toggle")) subs.add("toggle");
            if (sender.hasPermission("vortixannouncements.admin")) {
                subs.add("reload");
                subs.add("next");
                subs.add("broadcast");
            }
            return subs.stream()
                    .filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT)))
                    .toList();
        }
        return List.of();
    }
}
