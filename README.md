# PlayerEmotesBridge

PlayerEmotesBridge lets players see each other's [PlayerEmotes](#client-compatibility) animations on a **Paper** server. Install the plugin on the server and use the original mod on the client. The server needs no mod loader or extra network port.

Players can join a dance already in progress, invite someone to a partner emote, or watch from nearby. When a player comes into view mid-animation, the bridge sends the elapsed time so the viewer picks up at the current point.

## Administration & Configuration

`/peb` is an alias for `/playeremotesbridge` (`playeremotesbridge.admin` required).

| Command | Action |
| --- | --- |
| `/peb status` | Show the protocol version, clients that completed the handshake, and players currently emoting. |
| `/peb reload` | Reload the configuration and send updated rules to connected clients. |

### Permissions

| Permission | Default | Grants |
| --- | --- | --- |
| `playeremotes.use` | Everyone | Play emotes. Required for syncing and partner emotes. |
| `playeremotes.sync` | Everyone | Join another player's solo emote. |
| `playeremotes.partner` | Everyone | Start or accept a partner emote. |
| `playeremotes.restricted` | Operators | Use emotes on the restricted list. |
| `playeremotesbridge.admin` | Operators | Run `/peb` commands. |

### Configuration

| Setting | Default | Effect |
| --- | --- | --- |
| `enabled` | `true` | Enable multiplayer emotes. |
| `cooldownTicks` | `4` | Set the cooldown between emotes in ticks (0–1200). The server allows two ticks of network jitter. |
| `syncEmotes` | `true` | Allow `/emotesync`. Turning this off still lets viewers see other players' emotes. |
| `partnerEmotes` | `true` | Allow two-player emotes. |
| `partnerRequestSeconds` | `60` | Reserve an invitation for one player for 5–600 seconds. After it expires, anyone eligible can join. |
| `disabledEmotes` | `[]` | Block matching emotes for everyone, including operators. |
| `restrictedEmotes` | `[]` | Require `playeremotes.restricted` for matching emotes. |

## Client compatibility

The bridge uses PlayerEmotes **protocol 5** over the Minecraft plugin channels `playeremotes:c2s` and `playeremotes:s2c`. Fabric and NeoForge builds of PlayerEmotes use these channel names. The separate Forge channel `playeremotes:main` is unsupported.

## Build

Requires **JDK 25**.

```bash
# Linux / macOS
./gradlew build

# Windows (PowerShell)
.\gradlew.bat build
```
