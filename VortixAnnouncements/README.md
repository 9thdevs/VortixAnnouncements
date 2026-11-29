# VortixAnnouncements

A lightweight, dependency-free Paper plugin for **VORTIX** supporting automatic scheduled announcements, **MiniMessage** & **HEX** formatting, per-announcement toggles, and full compatibility with both **Java** and **Bedrock** (Geyser/Floodgate) clients.

## Features
- **Configurable Intervals:** Set broadcast frequency and sequential or random rotation in `config.yml`.
- **MiniMessage & HEX Support:** Supports `<gradient:#FF1E1E:#8B0000>`, `<#FF1E1E>`, and legacy `&#FF1E1E` / `&c` codes.
- **Per-Announcement Toggles:** Enable or disable individual announcements by ID without deleting them.
- **Java & Bedrock Compatible:** Uses Paper's native Adventure `Component` chat pipeline so messages render cleanly on both Java and Bedrock clients.
- **Zero External Dependencies & Zero Telemetry:** Pure Paper API with no external network requests.

## Commands & Permissions
All commands require the permission **`vortixannounce.admin`** (default: `op`).

| Command | Description |
| :--- | :--- |
| `/vortixannounce reload` | Reloads `config.yml` and restarts the broadcast scheduler. |
| `/vortixannounce list` | Lists all configured announcement IDs and their enabled/disabled status. |
| `/vortixannounce broadcast <id>` | Manually broadcasts a specific announcement immediately. |

## Building the JAR
1. Open the `VortixAnnouncements` folder in **IntelliJ IDEA** as a Maven project.
2. Run `mvn clean package` (or double-click **Lifecycle -> package** in the Maven tool window).
3. The compiled plugin JAR will be generated at `target/VortixAnnouncements-1.0.0.jar`.
