# PlayerEmotesBridge

PlayerEmotesBridge lets players see each other's [PlayerEmotes](#client-compatibility) animations on a **Paper** server. Install the plugin on the server and use the original mod on the client. The server needs no mod loader or extra network port.

Players can join a dance already in progress, invite someone to a partner emote, or watch from nearby. When a player comes into view mid-animation, the bridge sends the elapsed time so the viewer picks up at the current point.

## Player controls

Press **B** by default to open the emote wheel. The PlayerEmotes client provides these commands.

| Command | Action |
| --- | --- |
| `/emote wave` | Play a built-in wave. Use Tab to find other emotes. |
| `/emotesync <player>` | Join a nearby player's solo emote at its current position. Either player can stop independently. |
| `/emoteaccept` | Accept a partner invitation or join an open partner emote in front of you. |

**Try a partner emote.** Stand face to face within two blocks of each other and keep the height difference within 0.6 blocks. One player runs `/emote hug`, then the other clicks **Accept** or runs `/emoteaccept`. If either player stops, the emote ends for both.

## Administration

`/peb` is short for `/playeremotesbridge`. Both commands below require `playeremotesbridge.admin`.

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
| `playeremotesbridge.admin` | Operators | View status and reload configuration. |

### Configuration

Edit `plugins/PlayerEmotesBridge/config.yml` and run `/peb reload`. The [default configuration](src/main/resources/config.yml) contains all available settings.

| Setting | Default | Effect |
| --- | --- | --- |
| `enabled` | `true` | Enable multiplayer emotes. |
| `cooldownTicks` | `4` | Set the cooldown between emotes in ticks (0–1200). The server allows two ticks of network jitter. |
| `syncEmotes` | `true` | Allow `/emotesync`. Turning this off still lets viewers see other players' emotes. |
| `partnerEmotes` | `true` | Allow two-player emotes. |
| `partnerRequestSeconds` | `60` | Reserve an invitation for one player for 5–600 seconds. After it expires, anyone eligible can join. |
| `disabledEmotes` | `[]` | Block matching emotes for everyone, including operators. |
| `restrictedEmotes` | `[]` | Require `playeremotes.restricted` for matching emotes. |

Both lists check the emote ID and the animation IDs it uses. A disabled entry takes precedence over a restricted entry.

```yaml
disabledEmotes:
  - 'playeremotes:t_pose'  # Exact ID
  - 'example:*'           # Every emote in the example namespace
restrictedEmotes:
  - 'floss'               # This name in any namespace
```

## Client compatibility

The bridge uses PlayerEmotes **protocol 5** over the Minecraft plugin channels `playeremotes:c2s` and `playeremotes:s2c`. Fabric and NeoForge builds of PlayerEmotes use these channel names. The separate Forge channel `playeremotes:main` is unsupported.

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| `/peb status` shows fewer clients than expected | Check the mod version on each client. If you use a proxy, make sure it forwards both plugin channels. |
| Both clients connect, but only the performer sees the emote | Stand together in the same world and enable **Other Players' Emotes** on the viewer's client. Paper must be tracking the performer for that viewer. |
| Built-in emotes work, but a custom emote is missing | Install the same animation pack on both clients. The bridge sends playback information and does not distribute resource packs. |
| A partner invitation never appears | Check **Partner Emote Requests** on the receiving client, both players' permissions, their distance, and which way they face. |

## Build from source

Use **JDK 25** and the included Gradle wrapper from the project root.

| Platform | Command |
| --- | --- |
| Linux or macOS | `sh ./gradlew build` |
| Windows PowerShell | `.\gradlew.bat build` |

The [build script](build.gradle.kts) compiles against the Paper 26.3 API. The [plugin descriptor](src/main/resources/plugin.yml) declares API version `26.1`. Gradle writes the plugin JAR to `build/libs/`.
