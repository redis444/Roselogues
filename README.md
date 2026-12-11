# Roselogues

**Bring your Minecraft character to life with dynamic, contextual dialogues and 3D note-block voices!**

**Roselogues** adds an immersive client-server narrative layer to Minecraft Forge **1.20.1**. Your character reacts in real time to combat, survival hazards, weather, exploration, and modded survival mechanics with typewriter-style Action Bar subtitles and positional 3D note-block voices that nearby players can hear in multiplayer.

---

## Key Features

* **36 Context-Aware Triggers:** From taking damage, sniper shots, and Totem of Undying saves to fishing, opening dungeon loot chests, entering dimensions, and getting stuck in cobwebs.
* **Typewriter Action Bar & 3D Note-Block Voices:** Smooth per-character text animation with customizable typing speed, pitch, volume, and 6 distinct note-block voice instruments (`harp`, `flute`, `guitar`, `xylophone`, `banjo`, `bass`, or `auto` by player UUID).
* **Full Multiplayer Support & Voice Sync:** Nearby players within a configurable radius (`16` blocks by default) hear your 3D voice from your exact coordinates and see your lines localized in **their own** chosen language. Your custom voice instrument and pitch are automatically synced with friends.
* **100% In-Game Customizable (Configured Support):** Edit, add, or remove any dialogue line (`phrases_en` & `phrases_ru`), tweak individual trigger chances (`0.0` - `1.0`), adjust per-trigger cooldowns, and toggle singleplayer or multiplayer modes right inside the game without restarting.
* **Smart Anti-Spam & Underwater Immersion:** Separate global combat and peaceful cooldowns, priority overrides for critical moments (low HP, Totem triggers), and automatic dialogue suppression while underwater.
* **Built-In Bilingual Support:** Ships with complete **English** and **Russian** dialogue sets out of the box, auto-detected from your Minecraft language or forced via config.
* **Performance-First Architecture:** Zero-allocation cooldown tracking, cached reflection, and throttled environment checks ensure zero impact on server TPS or client FPS.

---

## All 36 Dialogue Triggers

* **Survival & Needs:** `hand` (drinking water by hand), `hunger`, `eat`, `eat_bad` (raw, rotten, or poisonous food), `drink`, `thirst`
* **Damage & Hazards:** `hurt`, `fall`, `fire`, `drown`, `explosion`, `magic`, `low_hp`, `totem_used`, `totem_last`
* **Combat & Gear:** `attack`, `sniper_hit` (25+ blocks ranged hit), `victory` (clearing nearby hostiles), `boss_kill`, `item_broken`
* **Environment & Effects:** `darkness`, `warden_darkness`, `poison`, `freeze`, `warm_up`, `heat`, `cool_down`, `stuck`
* **World & Exploration:** `weather_rain`, `weather_thunder`, `fishing`, `loot_chest`, `rare_ore` (diamonds & ancient debris), `tame`, `dimension_nether`, `dimension_end`

---

## Mod Integrations & Compatibility

* **Configured** *(by MrCrayfish)*: Full graphical in-game editing for all phrases, chances, cooldowns, and voice settings.
* **Catalogue** *(by MrCrayfish)*: Native mod icon and metadata support.
* **Cold Sweat** *(by Mikul)*: Reacts dynamically to body core freezing, overheating, warming up, and cooling down.
* **Thirst Was Reclaimed** *(by mlus)*: Reacts to low thirst, drinking from canteens or bottles, and crouching with empty hands to drink water directly from water sources.
* **Inventory Totem** *(by Serilum)*: Fully compatible with Totem of Undying triggers activated directly from the player's inventory.

---

## Configuration

All settings are split cleanly into two files inside your `config/` folder and can be edited live via **Configured**:
* `roselogues-common.toml`: Hear radius, global combat/peaceful anti-spam timers, per-trigger chances (`[trigger_chances]`), and per-trigger cooldowns in milliseconds (`[trigger_cooldowns]`).
* `roselogues-client.toml`: Enable or disable in Singleplayer or Multiplayer, language mode (`auto` / `en` / `ru`), voice instrument, pitch, volume, typing speed, and full editable phrase lists (`[phrases_en]` & `[phrases_ru]`).

---

## Part of an Upcoming Story Modpack

> *Originally crafted as the signature dialogue engine for an upcoming narrative-driven modpack launching **December 20, 2026**. Stay tuned!*

---

## Installation & License

1. Install **Minecraft Forge 1.20.1** (`47.4.0+`).
2. Drop `roselogues-1.0.0.jar` into your `mods/` folder (required on both client and server for multiplayer).
3. Created by **1accpermonth**. Licensed under the **MIT License**.
