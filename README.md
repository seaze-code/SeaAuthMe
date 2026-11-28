<div align="center">

# SeaAuthMe

**Hardened, Security-First Fork of AuthMeReloaded for Paper, Folia (`1.21.11 – 26.3`), Velocity & BungeeCord**

[![Paper & Folia](https://img.shields.io/badge/Paper%20%2F%20Folia-1.21.11%20--%2026.3-10B981?style=for-the-badge)](https://papermc.io/)
[![Velocity](https://img.shields.io/badge/Velocity-3.4%2B-3B82F6?style=for-the-badge)](https://papermc.io/software/velocity)
[![BungeeCord](https://img.shields.io/badge/BungeeCord-1.21%2B-F59E0B?style=for-the-badge)](https://www.spigotmc.org/)
[![License](https://img.shields.io/badge/License-GPLv3-2EA44F?style=for-the-badge)](LICENSE)

*Forked from [`AuthMe/AuthMeReloaded`](https://github.com/AuthMe/AuthMeReloaded) · Hardened & maintained by **sea** as a personal security project.*

</div>

---

> [!WARNING]
> **Personal Project & Testing Notice**
> This is a **personal project** focused on patching open AuthMeReloaded bugs and closing real-world authentication exploits.
> **It has not yet been live-tested on a production Minecraft server.** Test in staging before deploying to production.

> [!IMPORTANT]
> **Supported Platforms Only (Zero Legacy Spigot)**
> - **Paper & Folia**: Strictly **Minecraft `1.21.11 – 26.3`** (older/unsupported versions are refused at startup).
> - **Velocity & BungeeCord**: Standard modern proxy support with hardened pre-login command & tab-complete lockdown.
> - **Spigot (`authme-spigot-legacy`, `authme-spigot-1.21`)**: Removed completely.

---

## Security & Bug Fixes in SeaAuthMe

| Issue / Vulnerability | Root Cause in Upstream | Fix in SeaAuthMe |
| :--- | :--- | :--- |
| **`/server` ForceOP Proxy Bypass** | Unauthenticated players could run `/server <gamemode>` or tab-complete backend servers when `authServers` was empty/misconfigured or via `//server` & `velocity:server` namespace bypasses. | Hard-blocks dangerous proxy commands (`/server`, `/send`, `/glist`, `/btp`, `/lobby`, `/hub`, etc.) unconditionally before login, fails-closed when `authServers` is empty, strips namespaces & repeated slashes, and strips/cancels proxy tab-completion (`PlayerAvailableCommandsEvent` on Velocity & `TabCompleteEvent` on Bungee). |
| **Folia Region Failure (`#3206`)** | Calling `player.teleportAsync()` during join/first-spawn handoff threw `Cannot teleport async when another region handoff is present!` on Folia / Canvas 26.3. | Added region-safe retry backoff via `player.getScheduler().runDelayed(...)` in `AbstractPaperPlatformAdapter`. |
| **Password Recovery Lockout (`#3153`)** | `PasswordRecoveryService` overwrote the user's password in the database *before* sending the recovery email — SMTP failure permanently locked out the account. | Reordered to send email **first** and only mutate the database if delivery succeeds. |
| **Brigadier Permission Leak (`#3152`)** | Paper Brigadier command nodes had no `.requires(...)` predicate, leaking admin subcommands to non-privileged players. | Added per-node `PermissionNode` checks on every Brigadier literal node. |
| **Dialog Captcha Bypass (`#3088`)** | Pre-Join Dialog registration skipped `requireForRegistration` captcha checks. | Skips pre-join register dialog when registration captcha is enabled so in-game captcha is strictly enforced. |
| **Nickname Regex & Control Chars (`#3120`)** | `allowedNicknameCharacters: "."` broke in 6.0 (matching only 1-char names). | Restored `.` -> `.*` compatibility while unconditionally rejecting control characters, null bytes, and `§` formatting codes. |

---

## New Features & Performance Optimizations

- **IP Registration-Limit Whitelist (`#3205`)** — Configure `settings.restrictions.maxRegPerIpWhitelist` with exact IPs or prefix wildcards (`192.168.*`) to exempt trusted networks from `maxRegPerIp` while skipping unnecessary DB queries.
- **Pre-Hash Brute-Force Progressive Rate Limiter** (`LoginRateLimiter`) — Lock-free, memory-bounded per-IP/user cooldown (`1.5s -> 3s -> 6s -> 15s`) that rejects credential-stuffing bursts in **O(1)** before burning CPU on BCrypt/Argon2 hashing.
- **Backend Pre-Login Command Tree Lockdown** (`PaperCommandLockdownListener`) — Strips all non-allowed commands from the client's Brigadier tree (`PlayerCommandSendEvent`) on Paper & Folia until login, then restores them immediately via `player.updateCommands()`.
- **Proxy Pre-Login Command Flood Protection** — Automatically disconnects abusive pre-login command-spamming bots on Velocity & BungeeCord (`>= 8` blocked commands in 5s) before they can stress backend threads.
- **Zero-Allocation Hot-Path `PlayerCache`** — Fast ASCII lowercasing avoids heap allocations on every `PlayerMoveEvent` and packet check for already-lowercase usernames.

---

## Modules Included

| Module | Target Platform |
| :--- | :--- |
| `authme-paper` | Paper `1.21.11 – 26.3` |
| `authme-folia` | Folia / Canvas `1.21.11 – 26.3` |
| `authme-velocity` | Velocity Proxy (`SeaAuthMeVelocity`) |
| `authme-bungee` | BungeeCord / Waterfall Proxy (`SeaAuthMeBungee`) |

---

## Building from Source

```bash
mvn clean package -DskipTests -Dcheckstyle.skip=true
```

---

## Credits & License

- **Original Authors**: `AuthMe-Team` (`sgdc3`, `games647`, `Hex3l`, `krusic22` & contributors) — [`AuthMe/AuthMeReloaded`](https://github.com/AuthMe/AuthMeReloaded)
- **SeaAuthMe Security Patches & Modernization**: `sea` (`seaze-code`)
- **License**: **GNU General Public License v3.0 (GPLv3)** — see [`LICENSE`](LICENSE).
