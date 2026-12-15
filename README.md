# Roselogues (NeoForge 1.21.1)

A client-server Minecraft NeoForge 1.21.1 mod that brings characters to life with contextual dialogue, typewriter text rendering, custom HEX colors, spatial 3D note-block voice audio, character personalities, and multi-turn ally conversations.

## Features in 1.4.0
* **Tickless & Zero-Allocation Performance**: 100% tickless server architecture using async schedulers with singleplayer pause awareness, cached configuration values, O(1) active dialogue filtering, and pooled render coordinates for high FPS/TPS stability.
* **Exploration, Gear & Crafting Triggers**: Characters react to entering new biomes (with anti-spam history across the last 4 visited biomes), equipping armor/gear (plus sequential ally compliments after the speaker finishes), crafting items, and using an anvil.
* **Balanced Pacing & Ranged Combat**: Tuned global and per-trigger cooldowns and probabilities for natural, non-repetitive chatter, plus long-range `sniper_hit` reactions starting from **16+ blocks**.
* **Character Personalities**: Choose between `DEFAULT`, `OPTIMIST`, `CYNIC`, `CAUTIOUS`, and `RECKLESS` profiles that dynamically shape solo lines, event replies, and every turn of multiplayer banter with live in-game synchronization.
* **Coherent Multi-Turn Ally Banter & Solo Idle**: Topic-locked multi-turn conversations between nearby allies without topic repeats or overlapping speech queues, plus quiet solo thoughts when exploring alone.
* **Per-Speaker Speech Queues & 3D Audio**: Independent per-player queues with priority interrupts for critical emergencies (`low_hp`, `totem_used`, `ally_death`), 3D spatial note-block voices for nearby players, and instant audio/subtitle mute on death.
* **Custom ID Reactions**: Configure custom dialogue lines for specific biomes, equipped gear, crafted/repaired items, mined ores, killed mobs, or attackers (`modid:id|Phrase`) with hover tooltips in the NeoForge config screen.
* **Built-In Config GUI**: Native NeoForge 1.21.1 in-game configuration screen (`Mods -> Roselogues -> Config`) with live hot-reload and no extra GUI mod dependencies required.
* **Underwater & Scuba Gear**: Characters cannot speak underwater by default unless wearing a `scuba_gear:scuba_helmet` (configurable via `allowUnderwaterSpeechWithoutScuba`).
* **Optional RoseGold Lore Pack**: Built-in modpack lore lines disabled by default in common config (`enable_rosegold_lore`).

## License
MIT License - Created by redis444.