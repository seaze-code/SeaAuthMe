# SeaAuthMe

Personal fork of [AuthMeReloaded](https://github.com/AuthMe/AuthMeReloaded) maintained by **sea**, focused on fixing open security/Folia bugs and dropping legacy Spigot support.

> **Heads up:** This is a personal project and hasn't been battle-tested on a live production server yet. Test it on a local/staging server before putting it on a live network.

## Supported Platforms

Only modern servers and proxies are included — `authme-spigot-legacy` and `authme-spigot-1.21` have been removed.

- **Paper** (`1.21.11` – `26.3` only)
- **Folia / Canvas** (`1.21.11` – `26.3` only)
- **Velocity** (`SeaAuthMeVelocity`)
- **BungeeCord / Waterfall** (`SeaAuthMeBungee`)

## Requirements & Dependencies

### Required
- **Java 21+** (Java 25 supported)
- One of the supported platforms above (no extra plugins required for standard login/register)

### Optional Plugins (Soft-Depends)
- **PacketEvents (`2.14.0+`)** — optional; enables packet-level tab-complete blocking and proxy premium handshake verification
- **LuckPerms** or **Vault** — optional; needed only if you use unlogged/logged-in permission group switching
- **PlaceholderAPI** — optional; exposes AuthMe placeholders

### Bundled Inside the JAR (No Install Needed)
HikariCP `7.1.0`, SQLite `3.54.1.0`, MySQL `9.7.0`, MariaDB `3.5.10`, PostgreSQL `42.7.15`, BouncyCastle `1.87`, GeoIP2 `5.3.0`, GoogleAuth `1.5.0`.

## What's Changed

### Security & Bug Fixes
- **Blocked `/server` pre-login bypass (Velocity & Bungee):** Unauthenticated players can no longer run `/server`, `/send`, `/glist`, `/btp`, `/lobby`, `/hub`, etc., even if `authServers` wasn't configured or if they try `//server` / `velocity:server`. Proxy tab-complete is also stripped/cancelled before login.
- **Folia region handoff crash (`#3206`):** `teleportAsync` now retries cleanly on the player's entity scheduler if another region handoff is already in progress instead of throwing a Region Failure.
- **Password recovery lockout (`#3153`):** `/email recover` now sends the email first and only overwrites the database password if sending actually succeeds.
- **Brigadier permission leak (`#3152`):** Paper Brigadier command nodes check `PermissionNode` via `.requires(...)` so players don't see admin subcommands they can't use.
- **Dialog captcha bypass (`#3088`):** Pre-join register dialog is skipped when registration captcha is enabled.
- **Nickname regex (`#3120`):** `allowedNicknameCharacters: "."` works again for Unicode/Bedrock names while still blocking control characters, null bytes, and `§`.

### Added Features & Optimizations
- **Player Login History (`/loginhistory` / `/lh`):** Players can check their last 10 logins and failed attempts (with masked IPs for stream safety), wipe them with `/lh clear`, and get a chat warning when a login comes from a new IP.
- **Bedrock / Floodgate Auto-Login (`#3112`):** Enable `settings.restrictions.bedrockAutoLogin` (with `bedrockPrefix`) to auto-login registered Bedrock players verified via Floodgate's zero-MSB UUID.
- **ActionBar Login/Register Reminder:** Displays login/register prompts in the player's ActionBar (`settings.restrictions.actionBarReminder`) so reminders stay visible even when chat is busy.
- **IP Registration-Limit Whitelist (`#3205`):** Set `settings.restrictions.maxRegPerIpWhitelist` (exact IPs or `192.168.*` wildcards) to bypass `maxRegPerIp`.
- **Pre-hash login rate limiter:** Progressive cooldown (`1.5s` to `15s`) rejects rapid wrong-password bursts before hitting BCrypt/Argon2.
- **Pre-login command lockdown on Paper/Folia:** Strips non-auth commands from `PlayerCommandSendEvent` until login, then refreshes with `player.updateCommands()`.
- **Proxy pre-login flood kick:** Disconnects unauthenticated connections spamming blocked commands (`>= 8` in 5s) on Velocity/Bungee.
- **Faster `PlayerCache`:** Avoids extra lowercase String allocations on already-lowercase usernames in hot movement/packet listeners.

## Build

```bash
mvn clean package -DskipTests -Dcheckstyle.skip=true
```

Compiled JARs are output under `authme-paper/target`, `authme-folia/target`, `authme-velocity/target`, and `authme-bungee/target`.

## Credits & License

- **Original authors:** AuthMe-Team (`sgdc3`, `games647`, `Hex3l`, `krusic22` and contributors)
- **Fork & patches:** `sea` ([seaze-code](https://github.com/seaze-code))
- **License:** GPLv3 (see [LICENSE](LICENSE))
