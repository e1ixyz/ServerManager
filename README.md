# ServerManager

ServerManager is a Velocity plugin that keeps your backend Minecraft servers asleep until a player needs them. It starts Paper/Spigot servers on-demand, keeps players informed while they boot, and shuts them down again when everything is idle. The goal is to run zero unused processes without forcing players to manage connections manually.

Current backend target: Paper/Spigot `1.21.11` (validated command/whitelist behavior).

## Highlights
- Starts the designated primary backend automatically on the first join and redirects the player with a customizable kick message.
- Honors Velocity forced-host routing: when the proxy points a first-join at a non-primary backend, that server is started instead, with optional per-host MOTD and kick overrides.
- Intercepts `/server <name>` (or GUI menu joins) to launch offline managed servers, keeps the player online, queues the connection, and auto-sends once the ping succeeds.
- Players can set a preferred backend, or `last` for the one they were on last (`/sm preference`, or ServerBridge's `/networksetting joinserver`) so first-join routing goes directly there instead of the default hub.
- Remembers a player’s last managed backend for one minute after leaving or disconnecting; quick rejoins return them there automatically unless a forced-host route overrides it.
- Three-state MOTD (offline/starting/online) driven by MiniMessage templates, including a distinct "starting" banner.
- Graceful per-server shutdowns when a backend empties, plus a safety stop-all when the entire proxy is empty with optional startup grace.
- Admin hold command (`/sm hold`) keeps a backend online for a set window even when it is empty.
- Admin `/sm updateplugins` workflow starts a waiting server, moves everyone there, restarts the target backend, then returns everyone once it is ping-ready again.
- Optional per-server log files so backend stdout/stderr does not spam the Velocity console.
- Optional macOS per-server Terminal windows (`openConsoleWindow`) for live backend logs plus command input forwarding.
- Fully configurable player-facing messages, permissions-friendly management commands, and an optional network whitelist with self-serve onboarding through a Discord bot (players run `/link <code>`).
- Reskinnable `/server` chat menu (replaces Velocity's built-in): a clickable server list with per-server online counts, live version tags, and a hover tooltip of who's connected.
- Built-in moderation: `/ban`, `/stealthban`, `/ipban`, `/unban`, `/mute`, `/unmute`, `/warn`, `/kick`, plus `/banlist` and `/mutelist`. Banned players are blocked at login so they cannot start backends.
- In-game `/sm whitelist` tooling to view/add/remove entries from both the network whitelist and any managed vanilla `whitelist.json`.
- Optional daily auto-restart time for servers held indefinitely, with 1-minute and 5-second warnings broadcast in-game.
- Proxy shutdown now blocks all new managed starts, preventing hold auto-restart races during shutdown.
- Whitelist console sync commands are deferred until a backend is ping-ready, preventing startup-phase console errors.
- Optional compatibility mode for companion plugins such as `ServerBridge`, exposing explicit readiness, delivery, and post-connect action APIs.

## Requirements
- Java 17+ for the Velocity proxy runtime
- Java 21+ in backend launch scripts for Paper/Spigot 1.21.11
- Velocity 3.4.0 (or newer 3.4.x build)
- Maven (for building from source)
- Paper/Spigot 1.21.11 servers that can be launched via command line within their working directory

## Building
1. Compile and package:
   ```bash
   mvn clean package
   ```
   Maven pulls dependencies from the PaperMC public repository. If you need to pin a custom API build, install it manually with:
   ```bash
   mvn install:install-file \
     -Dfile=/path/to/velocity-api.jar \
     -DgroupId=com.velocitypowered \
     -DartifactId=velocity-api \
     -Dversion=3.4.0 \
     -Dpackaging=jar
   ```
2. The shaded plugin JAR will be created at `target/servermanager-0.1.0.jar`.

## Installation
1. Copy the shaded JAR into your Velocity `plugins/` directory.
2. Start Velocity once; the plugin writes the default configuration to `plugins/servermanager/config.yml`.
3. Edit the configuration (see below) with your backend details.
4. Restart Velocity and verify the plugin logs: `ServerManager initialized. Primary: <server>`.

## Configuration
Default file snippets (generated on first run) are shown below. All MiniMessage strings support the standard placeholder set:
- `<server>` resolves to the backend name.
- `<waiting>` resolves to the temporary waiting backend used by `/sm updateplugins`.
- `<player>` resolves to the player username (where applicable).
- `<state>` is available for status messages.
- `<duration>` is used by hold notifications to display the remaining pin time.
- `<reason>` is available for moderation and workflow failure messages.

```yaml
kickMessage: "Server Starting"
startupGraceSeconds: 15
stopGraceSeconds: 60
reconnectWindowSeconds: 60

motd:
  offline:  "<gray>Your Network</gray> <gray>- <white><server></white></gray>"
  offline2: "<red><bold>Server Offline - Join to Start</bold></red>"
  starting: "<yellow><bold>Server Starting</bold></yellow> <white><server></white>"
  starting2: "<gray>Please wait...</gray>"
  online:   "<gray>Your Network</gray> <gray>- <white><server></white></gray>"
  online2:  "<green><bold>Server Online</bold></green>"

messages:
  noPermission:   "<red>You don't have permission.</red>"
  usage:          "<gray>Usage:</gray> <white>/sm <green>start</green>|<green>stop</green>|<green>status</green>|<green>hold</green>|<green>updateplugins</green> ...</white>"
  helpHeader:     "<gray>ServerManager commands:</gray>"
  holdUsage:      "<gray>Usage:</gray> <white>/sm hold <green><server></green> <green><duration|forever|clear></green></white>"
  updatePluginsUsage: "<gray>Usage:</gray> <white>/sm updateplugins <green><server></green> <green><waiting></green></white>"
  updatePluginsBusy: "<yellow>Another plugin update workflow is already running.</yellow>"
  updatePluginsPreparing: "<yellow>Starting <white><waiting></white> before restarting <white><server></white>...</yellow>"
  updatePluginsMoving: "<yellow><white><waiting></white> is ready. Moving all players before restarting <white><server></white>...</yellow>"
  updatePluginsRestarting: "<yellow>Restarting <white><server></white> now...</yellow>"
  updatePluginsReturning: "<green><white><server></white> is back online. Sending players there now...</green>"
  updatePluginsComplete: "<green>Plugin update flow complete. Players were returned to <white><server></white>.</green>"
  updatePluginsFailed: "<red>Plugin update flow failed: <reason></red>"
  updatePluginsSameServer: "<red><white><server></white> and <white><waiting></white> must be different servers.</red>"
  updatePluginsPlayerWaiting: "<yellow>Plugin updates are in progress. Sending you to <white><waiting></white>...</yellow>"
  updatePluginsPlayerReturning: "<green>Plugin updates finished. Sending you to <white><server></white>...</green>"
  holdSet:        "<green><white><server></white> will stay online for the next <duration>.</green>"
  holdStatus:     "<gray><white><server></white> hold remaining: <duration>.</gray>"
  holdCleared:    "<yellow>Hold cleared for <white><server></white>.</yellow>"
  holdNotActive:  "<gray><white><server></white> is not currently held.</gray>"
  holdInvalidDuration: "<red>Unknown duration '<duration>'.</red>"
  holdStatusSuffix: "<gray>(hold: <duration>)</gray>"
  startingQueued: "<yellow>Starting <white><server></white>… You'll be sent automatically.</yellow>"
  startFailed:    "<red>Failed to start <white><server></white>. Try again.</red>"
  readySending:   "<green><white><server></white> is ready. Sending you now…</green>"
  timeout:        "<red><white><server></white> didn't come up in time.</red>"
  unknownServer:  "<red>Unknown server <white><server></white>.</red>"
  started:        "<green>Started <white><server></white>.</green>"
  alreadyRunning: "<yellow><white><server></white> is already running.</yellow>"
  stopped:        "<yellow>Stopped <white><server></white>.</yellow>"
  stopKick:       "<red><white><server></white> is stopping. Please rejoin later.</red>"
  alreadyStopped: "<gray><white><server></white> is not running.</gray>"
  statusHeader:   "<gray>Managed servers:</gray>"
  statusLine:     "<white><server></white>: <state>"
  stateOnline:    "<green>online</green>"
  stateOffline:   "<red>offline</red>"
  bannedMessage:  "<red>You are banned.</red><newline><gray>Reason: <reason></gray><newline><gray>Expires: <expiry></gray>"
  mutedMessage:   "<red>You are muted.</red><newline><gray>Reason: <reason></gray><newline><gray>Expires: <expiry></gray>"
  warnMessage:    "<yellow>You have been warned: <reason></yellow>"
  stealthBanKickMessages:
    - "Internal Exception: java.net.SocketException: Connection reset"
    - "Disconnected"
    - "Failed to connect to server"
    - "Invalid Session (Try restarting your game)"
    - "Failed to verify username!"
    - "Connection lost"
    - "Timed out"

servers:
  lobby:
    startOnJoin: true
    workingDir: "../lobby"
    startCommand: "./start.sh"
    stopCommand: "stop"
    logToFile: true
    logFile: "logs/proxy-managed-lobby.log"
    vanillaWhitelistBypassesNetwork: true
    mirrorNetworkWhitelist: true
    autoRestartHoldTime: "05:00"
    openConsoleWindow: false

  survival:
    startOnJoin: false
    workingDir: "../survival"
    startCommand: "./start.sh"
    stopCommand: "stop"
    logToFile: true
    logFile: "logs/proxy-managed-survival.log"
    vanillaWhitelistBypassesNetwork: false
    mirrorNetworkWhitelist: false
    autoRestartHoldTime: ""
    openConsoleWindow: false

whitelist:
  enabled: false
  bind: "127.0.0.1"                 # localhost-only; put a reverse proxy (e.g. cloudflared) in front
  port: 8081
  baseUrl: "http://127.0.0.1:8081"
  kickMessage: "You are not whitelisted. Join our Discord ( <url> ) and run /link <code>"
  codeLength: 6
  codeTtlSeconds: 900
  dataFile: "network-whitelist.yml"
  allowVanillaBypass: true
  pageTitle: "Network Access"
  pageSubtitle: "Enter the code shown in-game to whitelist your account."
  successMessage: "Success! You are now whitelisted. You may rejoin the server."
  failureMessage: "Invalid or expired code. Rejoin in-game to get a new one."
  buttonText: "Verify & Whitelist"
  maxAttempts: 10                   # redemption attempts allowed per client IP per window
  windowSeconds: 300                # sliding rate-limit window
  rateLimitedMessage: "Too many attempts. Please wait a few minutes and try again."

# Whitelist redemption is handled by a Discord bot. The bot token is read from the
# SM_DISCORD_TOKEN environment variable ONLY (never from this file).
discord:
  enabled: false
  guildId: ""       # Discord guild (server) id where slash commands register
  invite: ""        # invite URL shown in the kick message as <url>
  linkSuccess: "Linked! You are now whitelisted — rejoin the Minecraft server."
  linkFailure: "That code is invalid or expired. Rejoin Minecraft to get a fresh code."

# Reskinnable /server chat menu (replaces Velocity's built-in /server). MiniMessage.
serverMenu:
  enabled: true
  header: "<gray>Network servers:</gray>"
  footer: ""
  entry: "<white><server></white> <state>"
  version: "<dark_gray>(<white><version></white>)</dark_gray>"
  stateOnline: "<green>online</green>"
  stateOffline: "<red>offline</red>"
  showOffline: true
  tooltipHeader: "<gray>Players:</gray>"
  tooltipPlayer: "<white><player></white>"
  tooltipEmpty: "<gray>empty</gray>"
  tooltipMore: "<gray>+<count> more</gray>"
  tooltipMaxPlayers: 10
  dialog: false          # true opens /server as a ChatMenu screen (needs ChatMenu 2.5+ on every backend)
  title: "Servers"       # the screen's title
  descriptions:          # optional; also sets the order on the screen
    hub: "the lobby"

# Servers players can cycle through with /networksetting joinserver, besides "last". Empty means all of them.
# If the chosen server isn't up, the player waits on the primary server while it starts.
joinChoices: []

moderation:
  enabled: true
  dataFile: "moderation.yml"
autoIpBan:
  enabled: false
  dryRun: false
  banMinutes: 60
  reasonPrefix: "Auto-ban"
  trustedIps: []
  trustedCidrs: []
  thresholds:
    connections: { limit: 10, windowSeconds: 10 }
    pings:       { limit: 15, windowSeconds: 10 }
    badUsernames: { limit: 5,  windowSeconds: 60 }

forcedHosts: {}

compatibility:
  serverBridge:
    enabled: false
  crafty:
    enabled: false
```

Key points:
- Exactly one server must have `startOnJoin: true`. That backend becomes the "primary" server shown in the MOTD.
- `workingDir` is where the start command runs. Relative paths resolve from the Velocity root directory.
- `startCommand` executes inside `workingDir`. Include `nogui` if you do not want the vanilla GUI.
- `stopCommand` is written to the server stdin during graceful shutdown (`stop` for Paper).
- If `logToFile` is true, stdout/stderr is redirected to `logFile`. Paths are resolved relative to `workingDir` when not absolute.
- `openConsoleWindow: true` (macOS only) opens a dedicated Terminal window for that backend while it is running; typed lines are forwarded to backend stdin. Requires `logToFile: true`.
- Each server entry may set `vanillaWhitelistBypassesNetwork` to grant players on that backend's `whitelist.json` access to the network whitelist automatically, and `mirrorNetworkWhitelist` to push every accepted player back into that backend's vanilla whitelist (including via `/whitelist add` while it is online). When omitted, the primary server keeps the legacy behavior (bypass + mirror) and other servers remain opt-in.
- Live vanilla whitelist console updates are now held until the backend responds to ping; file updates always happen immediately so offline servers still apply changes on next boot.
- `startupGraceSeconds` is added once to the proxy-empty stop timer if a server just started to avoid killing a fresh boot.
- `reconnectWindowSeconds` controls how long a player who leaves or disconnects will be sent back to their last managed backend on rejoin. Set it to `0` to disable the feature.
- Network whitelist (`whitelist:` block) is optional. When enabled, joining players are checked against `network-whitelist.yml`. Non-whitelisted players are kicked with a one-time code and redeem it by running `/link <code>` (or `/whitelist <code>`) with the network's Discord bot; the code is bound to their authenticated UUID, so there is no username to typo. Enable the bot with the `discord:` block and supply its token via the `SM_DISCORD_TOKEN` environment variable.
- The HTTP-era whitelist fields (`bind`, `port`, `baseUrl`, `pageTitle`, `pageSubtitle`, `successMessage`, `failureMessage`, `buttonText`, `maxAttempts`, `windowSeconds`, `rateLimitedMessage`) are **legacy and ignored** since redemption moved to Discord; they remain in the generated config only for backward compatibility.
- `allowVanillaBypass: true` remains the default for the primary backend when the per-server flag is not set. Set it to `false` if you want even the primary server to ignore its vanilla whitelist entirely.
- `moderation:` controls the proxy-level moderation registry used by the standalone `/ban`, `/stealthban`, `/ipban`, `/mute`, `/warn`, and list commands. When enabled (default) bans are enforced at login, before any backend starts.
- `autoIpBan:` enables lightweight rate-based IP bans for ping/login spam; set `dryRun: true` to log-only first and add trusted IPs for your proxy/CDN.
- `compatibility.serverBridge.enabled: true` turns on the explicit companion-plugin API used by `ServerBridge`. Leave it `false` if you want `ServerManager` to behave as a standalone start-on-demand plugin only.
- `compatibility.crafty.enabled: true` hands **backend process lifecycle** to an external manager (Crafty Controller). `ServerManager` then never starts/stops/restarts backends and decides whether a server is "online" by **pinging** it instead of by a process handle it owns. Whitelist, the Discord link bot, bans/moderation, MOTD, and forced-host routing keep working. See **Crafty Compatibility** below for the full keep/lose list. Default `false`, which preserves all existing behavior.

## ServerBridge Compatibility

When `compatibility.serverBridge.enabled` is enabled, `ServerManager` exposes an in-process API for external plugins running on the same Velocity proxy.

Current compatibility surface:

- `resolveManagedServerWorkingDirectories()`
- `getManagedServerState(server)`
- `getManagedServerStates()`
- `ensureServerReady(server)`
- `connectPlayerWhenReady(player, server)`
- `connectPlayerWhenReady(player, server, afterConnect)`
- `queuePlayerActionAfterConnect(playerUuid, server, action)`
- `registerLifecycleListener(...)`
- `unregisterLifecycleListener(...)`

This is what lets `ServerBridge` handle a remote EssentialsX `/home` on an offline SMP:

1. `ServerBridge` resolves which managed backend owns the home.
2. It calls `connectPlayerWhenReady(...)`.
3. `ServerManager` starts the backend if it is offline, waits until the ping succeeds, and sends the player there.
4. After delivery, `ServerManager` runs the queued post-connect action so `ServerBridge` can execute the normal backend EssentialsX command.

If compatibility mode is disabled, the core `/server <name>` startup and auto-send behavior still works exactly as before. Companion plugins just do not get the stronger explicit lifecycle hooks.

## Crafty Compatibility

`compatibility.crafty.enabled: true` lets an external panel — **Crafty Controller** — own the backend
JVM processes while `ServerManager` keeps doing access control and routing. Without this, the two
conflict: `ServerManager` decides "running" from a process handle it owns, so a Crafty-started
backend looks offline on every join, and `ServerManager` would kick the player and spawn a second
JVM on the same world. In Crafty mode `ServerManager` stops touching process lifecycle entirely and
trusts its existing ping heartbeat to know what is up.

**Enable it:**

```yaml
compatibility:
  crafty:
    enabled: true
```

**Kept, unchanged** (none of these depend on owning the process):

- Network code-whitelist and the Discord `/link` bot.
- Per-connect whitelist gating (vanilla bypass, mirror-network-whitelist).
- Bans / mutes / warns and stealth-ban kicks.
- Auto-IP-ban flood protection.
- Dynamic MOTD (online/offline) — now driven purely by ping.
- Forced-host routing, join preferences, recent-reconnect routing, primary/landing routing.
- The `ServerBridge` compatibility API (cross-server `/home`, teleport) — it connects without starting.
- `/sm status` (reports online/offline by ping), `/sm preference`, `/sm reload`, whitelist + moderation commands.

**Lost / moves to Crafty** (these require `ServerManager` to own the process):

1. On-demand auto-start when a player joins an offline backend — keep backends running under Crafty.
   A player connecting to an offline backend is told it is **offline** (not "starting"), since
   `ServerManager` no longer starts it; they're still auto-connected if it comes online.
2. On-demand idle auto-stop of empty backends.
3. Daily auto-restart via `autoRestartHoldTime` and the whole hold system — use Crafty's scheduler.
4. `ServerManager`'s backend console — `logToFile` capture, log files, the macOS Terminal window, and
   the stdin command-spool. Console and command-send move to Crafty's console.
5. `/sm start`, `/sm stop`, `/sm hold`, `/sm updateplugins` for backends — refused in Crafty mode
   (start/stop/restart happen in the Crafty panel), and **hidden from `/sm help` and tab-complete**
   while Crafty mode is on.
6. Graceful stop-all on proxy shutdown — Crafty keeps backends up independently of the proxy.

`startOnJoin` still designates the primary/landing server for routing in Crafty mode; it just no
longer triggers a process start.

## Network Whitelist Flow
1. Player joins Velocity.
2. If their UUID or username exists in `network-whitelist.yml`, or (optionally) in the primary backend's `whitelist.json`, they proceed normally.
3. Otherwise the plugin:
   - Issues a short numeric code **bound to that player's authenticated UUID** and stores it in-memory.
   - Disconnects the player with the configured `kickMessage`, replacing `<url>` (the Discord invite) and `<code>`.
   - Keeps backend servers off until the player is verified (avoiding accidental auto-starts).
4. The player opens the network's Discord (invite shown as `<url>` in the kick message) and runs
   `/link <code>` (alias `/whitelist <code>`) with the ServerManager bot.
5. The bot redeems the code against the exact UUID it was issued to — because it's tied to their UUID,
   there's no username to typo — records their `discordId`, writes the entry to `network-whitelist.yml`,
   and replies (ephemerally) telling them to reconnect.

Notes:
- The bot registers its `/link` and `/whitelist` slash commands per-guild (`discord.guildId`) and always
  replies ephemerally. It starts only when `discord.enabled: true`, `guildId` is set, and the
  `SM_DISCORD_TOKEN` environment variable holds a valid bot token; otherwise it logs why and stays off.
- Codes expire after `codeTtlSeconds` and are one-time. A wrong code isn't consumed, so retries work.
- `network-whitelist.yml` is written atomically and can be edited manually while Velocity is offline if needed.
- Operational note: if `whitelist.enabled: true` but the Discord bot isn't wired up (`discord.enabled: false`
  or a blank `invite`/token), non-whitelisted players have no way to redeem — there is no web fallback.

## Forced-Host Overrides
- Each hostname under `forcedHosts` maps to a managed server name. When a player joins through that host (including their very first proxy join), they go to that backend instead of the primary start-on-join server. If it's asleep, they wait on the primary server and are sent on when it's up. Only when the primary isn't up either are they kicked and asked to rejoin.
- When the server has `hidden: true`, its hostname works like any other for everybody who isn't on its whitelist, and the server list shows the primary server's state.
- Optional `motd` blocks mirror the top-level MOTD structure; any missing field falls back to the global text.
- `kickMessage` lets you display host-specific messaging for that kick.
- Hostnames are matched case-insensitively and may include ports (which are stripped). Leave the section empty to rely on the global defaults.
- MOTD overrides (and the `{server}` placeholder) require the status ping to reach Velocity with the same hostname. If you front Velocity with a proxy/DDoS shield such as TCPShield or Cloudflare Spectrum, register each forced-host subdomain so the ping is not rewritten to the root domain; otherwise the MOTD falls back to the primary server.

Example:

```yaml
forcedHosts:
  creative.example.com:
    server: creative
    motd:
      online: "<gray>Creative Realm</gray> <green>[Online]</green>"
    kickMessage: "Creative is waking up—please reconnect in a moment."
```

## Proxy MOTD States
The Velocity ping uses the primary server status by default, or the forced-host override target when a hostname is configured. All MOTD strings may reference `<server>` (or `{server}`) to display the managed server name currently being tracked.
- **Offline**: primary backend process is not running.
- **Starting**: process has been launched but has not yet responded to a ping.
- **Online**: ping succeeded recently (player connections will succeed immediately).

You can style each pair of lines independently. If `starting` or `starting2` is blank, the plugin falls back to the online/offline text in that slot.

## Lifecycle and Auto-Start Flow
1. Player joins an empty proxy.
   - Plugin starts the primary server and sends the player a kick containing `kickMessage`.
   - When the proxy becomes empty again, a stop-all timer is scheduled with `stopGraceSeconds + startupGraceSeconds`.
   - If the player disconnected from a managed backend within the last minute, that backend is preferred as their initial target instead of the primary server, unless a forced-host target is present.
2. Player uses `/server <target>` (or a GUI menu) where `<target>` is offline but listed in `servers`.
   - Plugin launches the backend, denies the immediate connect, and sends `messages.startingQueued`.
   - A scheduler polls the backend with pings; on success it sends `messages.readySending` and auto-connects the player.
   - If the backend fails to come up within 90 seconds, the player sees `messages.timeout` and the backend is stopped if nobody reached it.
3. When a backend becomes empty, the plugin schedules a stop after `stopGraceSeconds`. Any player activity on that server cancels the timer.
4. When the proxy has zero players, a stop-all is scheduled (with a one-off grace bump if a server just started). Any new player cancels it.
5. During proxy shutdown, ServerManager marks itself as shutting down before teardown and refuses any new backend starts (including hold auto-start/auto-restart attempts).

## Commands
Root command aliases: `/servermanager`, `/sm`

| Subcommand | Permission checks*                         | Description |
|------------|--------------------------------------------|-------------|
| `status`   | `servermanager.command.status` (wildcards supported) | Lists each managed server with an online/offline tag and marks the primary. |
| `start`    | `servermanager.command.start`               | Boots the named managed server if it is offline. |
| `stop`     | `servermanager.command.stop`                | Sends the graceful stop command to the backend. |
| `help`     | `servermanager.command.help`                | Prints the command overview along with `hold` syntax. |
| `hold`     | `servermanager.command.hold`                | Keeps the backend running for the requested duration (accepts `30m`, `2h`, `1h30m`, or `forever`). Starts the server automatically if it is offline. |
| `updateplugins` | `servermanager.command.updateplugins`  | Starts a waiting backend, moves all online players there, restarts the target backend, and returns everyone once the target is ready again. |
| `reload`   | `servermanager.command.reload`              | Reloads configuration, restarts the Discord bot, syncs whitelist data, and keeps running managed servers online (stopping only those removed from config). |
| `whitelist`| `servermanager.command.whitelist`           | Views/adds/removes entries from the network whitelist and any managed vanilla `whitelist.json`, and toggles vanilla whitelist enforcement per server. |
| `preference` (`pref`, `joinpref`) | None (available to all players) | Sets/clears/shows each player's preferred first-join backend, with optional immediate connect via `join`. |

Durations default to minutes when no unit is supplied. Use `forever` for an indefinite hold. Run `/sm hold <server>` to check the remaining time or `/sm hold <server> clear` to release it early. When a server is held forever and `autoRestartHoldTime` is set (HH:mm), it will automatically restart at that daily time with in-game warnings at 1 minute and 5 seconds.

`/sm updateplugins <server> <waiting>` is intended for coordinated plugin updates. ServerManager ensures `<waiting>` is online first, moves all connected players across the proxy to it, restarts `<server>`, then moves all connected players back once `<server>` answers ping again.

\* Any of `servermanager.command.*`, `servermanager.*`, or legacy `startonjoin.*` nodes also satisfy the checks. Console sources bypass permission checks automatically.

`/sm reload` refreshes the plugin runtime and whitelist services without interrupting running managed servers. Only servers removed from the configuration are stopped during the reload.

### Server menu (`/server`)
When `serverMenu.enabled: true`, ServerManager unregisters Velocity's built-in `/server` and takes it over:
- `/server` (no argument) shows the config-driven clickable network menu — each entry hovers to reveal connected players (capped at `serverMenu.tooltipMaxPlayers`) and a live version tag, and clicks to join.
- `/server <name>` connects the player through the normal `createConnectionRequest` path, so start-on-join, whitelist gating, and queueing still apply.
Managed servers are listed in config order, then any other Velocity server. All strings are MiniMessage; set `serverMenu.enabled: false` to keep Velocity's default `/server`.

### Whitelist management (`/sm whitelist`)
- `network list` shows the first 20 entries in `network-whitelist.yml` (with a count of any remaining). Use `network add <player|uuid> [name]` to add an online player or explicit UUID, and `network remove <player|uuid>` to revoke access. Adding a player mirrors them into every server that sets `mirrorNetworkWhitelist: true`.
- `vanilla <server> list` dumps the current contents of that backend's `whitelist.json`. `vanilla <server> add <player|uuid> [name]` accepts either a UUID/online player or just a username (UUID preferred). Removals accept UUIDs or names as well, and active backends also receive a live `/whitelist add|remove ...` command when a name is available (or `/whitelist reload` for UUID-only updates). Use `vanilla <server> on|off|status` to enable/disable or query the backend's vanilla whitelist (writes `server.properties` and sends `/whitelist on|off` when online).
- UUID arguments may omit dashes. When only a UUID is supplied the plugin tries to reuse the last known username from the network whitelist, ban list, or live player list.

### Moderation commands (standalone)
- `/ban <player> [duration] [reason]` — bans by UUID; duration accepts `1d`, `2h30m`, or `forever` (default permanent). Kicks immediately.
- `/stealthban <player> [duration] [reason]` — bans by UUID but kicks with a randomized generic Minecraft disconnect message.
- `/ipban <player|ip> [duration] [reason]` — bans by IP; if a player is online their current IP is used. Kicks immediately when online.
- `/unban <player|ip>` — removes UUID/IP bans.
- `/mute <player> [duration] [reason]` and `/unmute <player>` — mutes block chat and surface a clear muted message with expiry.
- `/warn <player> [reason]` — notifies the player (not persisted).
- `/kick <player> [reason]` — disconnects an online player from the network (not persisted). Needs `servermanager.moderation.kick` or `servermanager.moderation.ban`.
- `/banlist`, `/mutelist` — paginated list view (10 entries per page) with clickable detail output. Players get a menu instead when ChatMenu 2.11+ is on the proxy and their server.
- `/staff [player]` — one menu for staff, also drawn by ChatMenu: who's online, search by part of a name, reports, bans, mutes, history and tools. A player's page leads to punishing them, their record, where and how long they've played, who else joined from the same connection, and their inventory. Open to anyone with `reportsystem.reports` or one of the `servermanager.moderation` permissions. Buttons for things they may not do are left out.

Every ban, mute, kick, warning, unban and unmute is added to `moderation-history.jsonl`, next to the ban list. The staff menu reads it.
Permissions: `servermanager.moderation.ban`, `.stealthban`, `.ipban`, `.unban`, `.mute`, `.unmute`, `.warn`, `.view` (lists). Console bypasses checks. Bans are enforced at login, before any backend starts.

## Logging
- Velocity logs key lifecycle actions: process starts, stop scheduling, cancellations, timeouts, and migration messages.
- When `logToFile` is enabled, backend stdout/stderr is piped to the configured file and not echoed to the proxy console.

## External Console Windows (macOS)
- Set `openConsoleWindow: true` on a server to open a dedicated Terminal window when that backend starts.
- The window shows a live tail of the configured `logFile` and accepts input; each entered line is forwarded to backend stdin.
- Windows are closed automatically when ServerManager observes the backend stop/exit.
- `openConsoleWindow` requires `logToFile: true`.
- This feature is macOS Terminal only. On other OSes, ServerManager logs a warning and skips opening windows.

## Troubleshooting
- **Config refuses to load**: Ensure `servers:` contains at least one entry and exactly one has `startOnJoin: true`.
- **MOTD always offline**: Confirm the primary backend is registered with Velocity and reachable; successful pings are required before the MOTD flips to "online".
- **Player stuck waiting**: Check backend logs for boot errors. If the process starts but never replies to pings, the auto-connect poller will eventually time out.
- **Backends never stop**: Confirm `stopGraceSeconds` is set, that players actually disconnect, no admin hold is active, and that the stop command is correct. A background sweep now re-schedules stops for empty-but-running backends, so persistent stragglers will log a warning in the Velocity console (especially when `logToFile` is disabled).
- **Held server restarted while proxy was shutting down**: Update to the latest build. Shutdown now blocks new starts and cancels hold restart scheduling during teardown.
- **Console window opens but cannot send commands**: Ensure `openConsoleWindow: true` and `logToFile: true` are both set for that server, then restart Velocity with the latest plugin build.

## Development Notes
- `ServerManagerPlugin` handles lifecycle wiring, configuration migration, and command registration.
- `ServerProcessManager` and `ManagedServer` encapsulate per-server process control.
- `PlayerEvents` orchestrates player flow, MOTD updates, start queues, and shutdown scheduling.
- The project targets Java 17. SnakeYAML is shaded and relocated into `dev.e1ixyz.servermanager.lib.snakeyaml`; MiniMessage/Adventure are `provided` by Velocity at runtime (do not shade them). Keep that baseline when contributing.
- JDA (`net.dv8tion:JDA`) powers the Discord bot and is shaded **un-minimized** (`minimizeJar=false`) because JDA loads classes reflectively; the build also sets `-proc:none` so the Velocity annotation processor never runs against the hand-written manifest. Expect a noticeably larger shaded jar as a result.
