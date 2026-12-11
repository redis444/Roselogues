# Roselogues

**Bring your Minecraft character to life with dynamic, contextual dialogues, 2D world subtitles, and 3D note-block voices!**

**Roselogues** adds an immersive client-server narrative layer to Minecraft Forge **1.20.1**. Your character reacts in real time to combat, survival hazards, village raids, weather, exploration, nearby allies, and modded survival mechanics with customizable Action Bar subtitles, floating 2D world subtitles over other players, and positional 3D note-block voices in multiplayer.

---

## Key Features

* **57 Context-Aware Triggers:** From taking damage, long-range sniper shots, village raids, and Totem of Undying saves to fishing, opening dungeon loot chests, entering dimensions, and reacting to nearby allies.
* **Typewriter Subtitles & 3D Note-Block Voices:** Smooth per-character text animation with customizable typing speed, pitch, volume, HEX text color, and 6 distinct note-block voice instruments (`harp`, `flute`, `guitar`, `xylophone`, `banjo`, `bass`, or `auto` by player UUID).
* **Full Multiplayer Support, 2D World Subtitles & Interactive Replies:** Nearby players within a configurable radius (`16` blocks by default) hear your 3D voice from your exact coordinates, see floating 2D dialogue subtitles anchored to your character, and automatically exchange contextual replies (help calls, friendly-fire apologies, raid reactions, item handovers, and casual banter) localized in **each player's own** chosen language.
* **100% In-Game Customizable (Configured Support):** Edit, add, or remove any dialogue line (`phrases_en` & `phrases_ru`), toggle individual triggers (`trigger_enabled`), tweak trigger chances (`0.0` - `1.0`), adjust cooldowns, preview your voice, or randomize your subtitle HEX color right inside the game without restarting.
* **Smart Anti-Spam & Underwater Immersion:** Separate global combat, peaceful, and reply cooldowns, priority overrides for critical moments (low HP, help calls, Totem triggers), and automatic dialogue suppression while underwater or upon death.
* **Built-In Bilingual Support:** Ships with complete **English** and **Russian** dialogue sets out of the box, auto-detected from your Minecraft language or forced via config.
* **Zero-Tick Performance Architecture:** Event-driven triggers, cached reflection, line-of-sight caching, and throttled environment checks ensure virtually zero impact on server TPS or client FPS.

---

## All 57 Dialogue Triggers

* **Survival & Needs:** `hand` (drinking water by hand), `hunger`, `eat`, `eat_bad` (raw, rotten, or poisonous food), `drink`, `thirst`
* **Damage & Hazards:** `hurt`, `fall`, `fire`, `drown`, `explosion`, `magic`, `low_hp`, `totem_used`, `totem_last`
* **Combat & Gear:** `attack`, `sniper_hit` (25+ blocks ranged hit), `victory` (clearing nearby hostiles), `boss_kill`, `item_broken`
* **Environment & Effects:** `darkness`, `warden_darkness`, `poison`, `freeze`, `warm_up`, `heat`, `cool_down`, `stuck`
* **World & Exploration:** `weather_rain`, `weather_thunder`, `fishing`, `loot_chest`, `rare_ore` (diamonds & ancient debris), `tame`, `dimension_nether`, `dimension_end`
* **Village Raids:** `raid_start`, `raid_victory`, `raid_defeat`, `reply_raid_start`, `reply_raid_victory`
* **Multiplayer & Allies:** `ally_death`, `ally_kill`, `idle_chat`, `call_help`, `reply_help`, `friendly_fire_attack`, `friendly_fire_hurt`, `handover_give`, `reply_handover`, `reply_hurt`, `reply_low_hp`, `reply_rare_ore`, `reply_boss_kill`, `reply_totem`, `vial_revive`, `vial_miss`

---

## Mod Integrations & Compatibility

* **Configured** *(by MrCrayfish)*: Full graphical in-game editing for all phrases, triggers, chances, cooldowns, and voice/display settings, plus built-in **Voice Preview** and **Random Color** buttons.
* **Catalogue** *(by MrCrayfish)*: Native mod icon and metadata support.
* **TextAnimator** *(by SnowNee)*: Optional animated text effects (`WAVE`, `SHAKE`, `WIGGLE`, `BOUNCE`, `RAINBOW`, `GLITCH`, `NEON`, `SWING`, `TURBULENCE`) or custom inline tags (`<wave>...</wave>`) in subtitles.
* **Cold Sweat** *(by Mikul)*: Reacts dynamically to body core freezing, overheating, warming up, and cooling down.
* **Thirst Was Reclaimed** *(by mlus)*: Reacts to low thirst, drinking from canteens or bottles, and crouching with empty hands to drink water directly from water sources.
* **Inventory Totem** *(by Serilum)*: Fully compatible with Totem of Undying triggers activated directly from the player's inventory.
* **Hand Over Your Items** *(by Serilum)*: Reacts when handing items directly to an ally (`handover_give` & `reply_handover`).
* **Vial of Revival** *(by Nekomaster1000)*: Reacts when reviving a fallen ally (`vial_revive`) or throwing a revival vial at nobody (`vial_miss`).

---

## Configuration

All settings are split cleanly into two files inside your `config/` folder and can be edited live via **Configured**:
* `roselogues-common.toml`: Hear radius, global combat/peaceful/reply anti-spam timers, ally detection & reply delay settings, custom boss entity IDs, per-trigger toggles (`[trigger_enabled]`), per-trigger chances (`[trigger_chances]`), and per-trigger cooldowns in milliseconds (`[trigger_cooldowns]`).
* `roselogues-client.toml`: Enable or disable in Singleplayer or Multiplayer, language mode (`auto` / `en` / `ru`), voice instrument, pitch, volume, typing speed, subtitle HEX color, TextAnimator effect, 2D world subtitle settings, and full editable phrase lists (`[phrases_en]` & `[phrases_ru]`).

---

## Installation & License

1. Install **Minecraft Forge 1.20.1** (`47.4.0+`).
2. Drop `roselogues-1.2.0.jar` into your `mods/` folder (required on both client and server for multiplayer).
3. Created by **1accpermonth**. Licensed under the **MIT License**.
