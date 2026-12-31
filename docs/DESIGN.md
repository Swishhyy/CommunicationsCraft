# CommunicationsCraft design

## Goal

Players build a real network: a base block, a mast, antennas and modules. Radio and music are the fun part; remote control, maps and alerts give the towers a purpose beyond that, including in single player.

Not goals: a mailbox, or depending on any other mod.

## Towers

| Part | Role |
|---|---|
| Base block | Cables, power, status page, buffer. All audio gear and integrations connect here. |
| Mast | Stacked as high as you like. Carries signal, no separate cable inside it. |
| Modules | Mounted on the mast. Antennas go on top. |
| Decoration | Dyeable metal framing (16 colors), catwalks, guy wires, warning lights, station sign. Cosmetic only. |

- Wireless covers only the hop through the air. Everything else is wired.
- A broken mast block disables everything above it.
- One module of each type per tower, except range boosters.
- Module height = mast blocks between the base and the module. Natural terrain does not count.
- Status page: name, frequency, height, range, power, modules, and the exact fault ("No antenna", "Mast broken at Y=87", "Low power").
- Boot sequence (about 8 s, longer for tall towers): base screen, lights up the mast one by one, modules, beacon, static. Lights die top down on power loss. It replays only after the buffer has run empty.

### Range

Starting values for the AE2 module, linear in between, all configurable. Other modules get their own table.

| Module height | Radius |
|---|---|
| 50 | 500 |
| 100 | 1,500 |
| 175 | 4,000 |
| 240 | 8,000 |

## Power

- The base accepts NeoForge energy (FE), so other mods' power works as is.
- Coal Generator (coal or charcoal): enough for a starter tower of FM plus one module. Placeholder: 40 FE/t.
- Base buffer: about a minute (placeholder: 50,000 FE).
- No Create compat for now.

## Radio and audio

- Walkie-talkies for private and team talk; microphone block for going on air. Both need Simple Voice Chat.
- Stations rotate a playlist on their own. A DJ can cut in and hand back.
- Music, towers and control work without Simple Voice Chat.
- Formats: MP3, OGG, WAV. Server owners drop files into `config/communicationscraft/music/`.
- Ads and jingles: record on a tape recorder, slot into a station, pick how often it plays. 30 s cap, configurable.
- A visible on-air indicator shows when a mic is picking up nearby players.

### Uploads

`/radio upload <path>` sends a file from the player's computer, if the server allows it.

- Off by default; ops, whitelist or everyone.
- Client-side command with a confirm screen showing the file path. The server can never request a file, and a clickable chat message cannot upload one silently.
- The server checks size, length, per-player and total storage, and file headers; it generates the stored file name. The client's decoder rejects anything that is not real audio.
- Admin commands to list and delete uploads.

## Modules and devices

- Signal: FM (short, clear), AM (long, noisy), relay dish, directional dish, amplifier, walkie repeater, satellite uplink (cross-dimension).
- Control and info: remote control (wireless redstone), sensor alerts, weather warnings, GPS with auto-mapping inside coverage, SOS and death beacon, item and pet tracker, siren, emergency broadcast, listener count.
- Radar: handheld sweep, or a multiblock screen (place screens side by side) showing a live map. The same screens show coverage and tower status. Loaded chunks only; sneaking or jamming hides you.
- Tower hardware: lightning rod, wind turbine, backup battery, floodlight.
- Items and blocks: speakers, tape recorder, pagers, phones with voicemail, signal finder, encrypted channel keys, vehicle radio, redstone tuning, coverage map.
- Jammer: on by default, configurable.
- World: abandoned towers with a looping broadcast that leads to loot.

## Integrations (all optional)

| Mod | Adds |
|---|---|
| Simple Voice Chat | Live voice, walkies, recording |
| Applied Energistics 2 | Long-range wireless terminal. Later: linking two ME networks with a channel limit. |
| CC: Tweaked | Stations and towers as Lua peripherals |
| JourneyMap, then Xaero's | Towers, coverage, radar and waypoints on the map |

Each lives in its own package and loads only when its mod is present.

## Performance rules

- Masts are plain blocks with no ticking. Revalidate a tower only when one of its blocks changes.
- One saved registry of towers per dimension. Coverage is a distance check, about once a second per player.
- Never stream music. Clients fetch a track once, cache it by hash, and play in sync from the server's start time. Only live voice is streamed.
- Boot animation runs on the client from a start time.
- Radar sends data only to players looking at it, a few times a second.
- One grayscale framing texture, tinted in code.

## Releases

1. Base, mast, FM antenna, coal generator, status page, boot sequence, framing, walkies, FM station with server-folder music.
2. Uploads, tape recorder and ads, speakers, remote control, alerts.
3. GPS mapping, radar, AE2, CC: Tweaked, JourneyMap.
4. AM, phones, jammer, abandoned towers and the rest.

## Risks to prototype first

1. Audio playback without Simple Voice Chat: decode an MP3 on the client, positioned and in sync for two players. Check the decoder's license against MIT.
2. Unloaded towers. A distant base stops running when its chunk unloads. Proposed: an on-air base force-loads its chunk, with a per-player limit. Generators must sit in that chunk.

## Open

- Should high ground give a small range bonus?
- Camera module: parked, costly to build and run.
