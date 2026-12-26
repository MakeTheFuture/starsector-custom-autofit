# Custom Autofit (v1.4.7) for Starsector 0.98.5a-RC10

![Custom Autofit banner](https://raw.githubusercontent.com/MakeTheFuture/starsector-custom-autofit/main/assets/forum_banner.png)

<p align="center"><b>We can fit it. In one click.</b></p>

Vanilla Autofit guesses. **Custom Autofit** lets you see the whole fit before you commit. Click **Custom Autofit...** right on the Refit screen, next to vanilla **Autofit... [V]**, pick a preset, tick your hullmods, and watch a live picture of your ship update with every planned weapon in place. One click on **Apply** fits hullmods, fighters, weapons, weapon groups, vents and capacitors, and vanilla Autofit stays exactly as it was.

**Author:** MakeTheFuture | **License:** MIT | **Compatible with:** Starsector 0.98.5a-RC10 | **Optional:** LunaLib, Version Checker

## Screenshots
![Custom Autofit window with Live Build Preview](https://raw.githubusercontent.com/MakeTheFuture/starsector-custom-autofit/main/assets/screenshots/eagle-modal.png)

![Eagle - Refit screen after Apply (30 vents, ITU)](https://raw.githubusercontent.com/MakeTheFuture/starsector-custom-autofit/main/assets/screenshots/eagle-refit.png)
![Eagle - Refit screen after Apply (Safety Overrides, Armored Weapon Mounts)](https://raw.githubusercontent.com/MakeTheFuture/starsector-custom-autofit/main/assets/screenshots/eagle-refit-safety-overrides.png)
![LunaLib settings (F3)](https://raw.githubusercontent.com/MakeTheFuture/starsector-custom-autofit/main/assets/screenshots/lunalib-settings.png)

## Features
- **Direct Refit Button on Every Platform:** Finds the Refit screen at runtime, without relying on the game's internal class names, so it works the same on Windows, Linux and macOS. If you turn the button off in LunaLib (`F3`), you can open Custom Autofit from `Hullmods & Fit...` inside vanilla Autofit instead.
- **Live Graphical Ship Preview:** Renders your ship hull sprite and every planned weapon at its real mount position and angle inside the right-hand preview pane (scroll to zoom, drag to pan, right-click to reset), updating instantly as you switch presets or inventory toggles.
- **9 Presets (3 Core + 6 Specialized):** Balanced, Sustain, Burst, Brawler, Sniper / Kite, Missile Boat, PD Escort, Glass Cannon, and Scrapper (0 cr). See [The 9 Presets](#the-9-presets) for what each one does.
- **Mirrored Weapon Symmetry:** Identical weapons are placed on matching port/starboard mounts and a leftover single weapon goes on the centerline, the way a player would fit it by hand (e.g. Heavy Autocannon in the middle with a Heavy Mortar on each side).
- **Smart Weapon Group Assignment:** Automatically organizes fitted weapons into clean tactical groups (Kinetic/Shield, HE/Energy Strike, Missiles, and Point Defense). Autofire is ON for every non-missile group and missile groups stay manual. Turn it off in LunaLib (**Smart Weapon Groups by Default**) to keep your own groups.
- **Preset-Aware Fighters + Carrier-Only Wing Toggle:** Carrier wings follow your active preset (e.g. PD Escort picks Interceptors/Support; Burst/Missile Boat picks Bombers; Balanced picks an escort + strike mix), plus a context-sensitive `Fighters: Auto | Bombers | Fighters | Interceptors` row that appears only on carriers.
- **Officer Skill Awareness:** Inspects the assigned officer's combat skills and marks recommended presets with a gold `*` + hover explanation and a 1-line note in the Live Build Preview.
- **Saved Fit Memory:** Automatically remembers your last-used preset, fighter role, and selected hullmods for each ship type, stored safely in your save. Turn it off in LunaLib (**Remember Fits per Ship Type**) to always start fresh from your Default Preset.
- **Full Unlocked Hullmod Picker:** Browse all unlocked vanilla & modded hullmods with icons, OP costs, tags, wider descriptions, compatibility filtering, and a compact vanilla-style tag filter bar (All / Selected / Defenses / Engines / Logistics / Weapons / Special / Requires Dock / modded tags, with counts).
- **LunaLib (`F3`) Settings:** 6 simple global defaults.
- **Pixel-aligned Refit Button + Hotkey:** `Custom Autofit... [B]` sits right next to vanilla Autofit on the Refit screen and also opens with the B key. It lines up cleanly at 100%, 125% and 150% UI scaling.
- **Open Source:** Full Java source bundled in `src/` under the MIT License (`LICENSE`).

## Download & Install
1. Download the latest `CustomAutofit-<version>-0.98.5a-RC10.zip` from the [GitHub Releases page](https://github.com/MakeTheFuture/starsector-custom-autofit/releases/latest).
2. Extract it so you end up with `Starsector/mods/CustomAutofit/mod_info.json`.
3. Enable **Custom Autofit** in the Starsector launcher's Mods tab, then start (or reload) your save.
4. Optional: install LunaLib to change settings in-game with `F3`.

## How to use

1. Open the **Refit** screen for a ship in your fleet.
2. Click **Custom Autofit... [B]** next to vanilla **Autofit... [V]**, or press `B`.
3. Pick a preset, tick any hullmods you want, and choose which stock to use (Cargo, Storage, Market or Black Mkt). Tick **Strip First** to strip the current fit before refitting.
4. Check the **Live Build Preview** on the right: the ship picture, planned hullmods, weapons, fighters, vents and capacitors, OP and cost. Nothing on your ship changes until you press Apply.
5. Press **Apply** to fit the ship, **Save Selections Only** to keep your choices for this ship type without fitting it, or **Cancel** to leave it as it was.

## Custom Autofit Window Guide

The Custom Autofit window has your choices on the left and the **Live Build Preview** on the right. Nothing on your ship changes until you press Apply.

### Hullmod list

Just above the **Unlocked Hullmods** list, a status line reads `Selected: X (Y OP) | Logistics: A/B | Compatible: C/D`.

- **Selected:** how many hullmods you have ticked, and how many Ordnance Points (OP) they cost together.
- **Logistics:** how many of the hullmods you have ticked are logistics hullmods, out of 2. A ship can carry at most 2 logistics hullmods, counting any that are already fitted and stay on the ship. If you tick more than will fit, the extra ones show up in the preview as red `x` lines.
- **Compatible:** how many hullmods in the list can be fitted to this ship, out of all the unlocked hullmods the list can show.
- **Clear Selected:** unticks every hullmod you picked, so you can start your selection again. Built-in hullmods and S-mods are not affected.
- **Show Incompatible:** off by default, so the list only shows hullmods this ship can take. Tick it to also see the hullmods that do not fit this ship, marked `[Incompatible]`. Hover over one to see why it cannot be fitted. The counts on the tag filter buttons update to match.

Hullmods that are built into the hull or made into S-mods are shown in the list as `[Built-In / S-Mod]`. They are always kept, and hovering over one tells you they are preserved automatically.

### Live Build Preview

The preview on the right updates as you change presets, hullmods and stock choices. From top to bottom it shows:

- **Ordnance Points:** how many OP the planned fit uses out of the ship's total, how many are left free, and how the used OP split between hullmods, weapons, fighters, and vents and capacitors.
- **Flux & Mobility:** the planned vents and capacitors, and the ship's flux capacity. Below that, the ship's flux dissipation per second is compared with the flux its weapons produce per second, followed by a rating:
  - `Flux-Neutral` in green: the ship can vent flux at least as fast as its weapons produce it.
  - `Slightly Over-Fluxed` in yellow: the ship vents a little slower than its weapons produce flux, but still at least 80% as fast.
  - `Over-Fluxed` in red: the ship vents less than 80% of the flux its weapons produce, so it will build up flux quickly in a fight.
- **Estimated Cost:** the total credits the fit will spend. When something is bought, the total is followed by a split, for example `(Market: 4,500 cr  |  Black Mkt: 2,000 cr)`, so you can see how much comes from the market and how much from the black market. A fit that costs nothing shows `Total Cost: 0 cr`. With the **Scrapper (0 cr)** preset, a green note reads `Scrapper: Market & Black Market buying disabled.`, because Scrapper only uses what you already have.
- **Planned Hullmods:** each hullmod in the planned fit, with its OP cost and a tag:
  - `[Kept]` in gray: already on the ship and staying there. With **Strip First** ticked, this is a hullmod that cannot be removed where you are right now, such as a dock-only hullmod away from port.
  - `[Selected]` in green: a hullmod you ticked yourself.
  - `[Auto]` in the bright highlight colour: a hullmod Custom Autofit added for you, either a recommended hullmod or one that suits your preset.
  - If no hullmods are planned, the list reads `None (built-in / S-mods preserved).`.
- **Red `x` lines:** under the planned hullmods, each hullmod you ticked that could not be fitted is listed in red with the reason, for example `x Integrated Targeting Unit - Insufficient OP (needs 15 OP, 6 left)`. Other reasons include `Logistics cap (2/2)`, `Conflicts with Safety Overrides`, `Requires shields`, `Phase ships only` and `Incompatible with hull`.
- **Planned Weapons** and **Planned Fighters:** each weapon or fighter wing, with how many, its size, its OP cost, and a tag showing where it comes from:
  - `[Kept]` in gray: already fitted on the ship and staying there.
  - `[Cargo]` or `[Storage]` in green: taken from your fleet cargo or from storage, at no cost.
  - `[Market N cr]` or `[Black Mkt N cr]` in yellow: bought from the market or the black market, with the credits it costs.

### Buttons at the bottom

- **Apply:** its label tells you the cost before you click. When the fit costs nothing, it reads `Apply Custom Autofit (0 cr)` in green. When the fit buys weapons or fighters from a market or the black market, it reads `Apply & Buy (N cr)` in yellow, with the credits it will spend.
- **Save Selections Only:** remembers your choices for this ship type without fitting the ship.
- **Cancel (Esc):** closes the window and leaves the ship exactly as it was. Pressing `Esc` does the same.

Built-in hullmods and S-mods are always kept, even when **Strip First** is ticked, and Custom Autofit never spends Story Points on its own.

## The 9 Presets

Each preset tells Custom Autofit what kind of fight the ship is meant for. It changes which weapons get picked, which hullmods get recommended, which fighter wings a carrier gets, and how leftover **ordnance points (OP)** are spent. OP is the ship's fitting budget: weapons, hullmods, fighters, vents and capacitors all cost OP.

Two flux stats come up a lot below. **Flux** is the heat a ship builds up from firing its weapons and keeping its shields up; if it fills, the ship overloads and is briefly helpless. **Vents** raise how fast the ship sheds flux, which suits long fights. **Capacitors** raise how much flux the ship can hold before overloading, which suits short, heavy bursts. A ship is **flux-neutral** when it clears flux at least as fast as its weapons and shields build it, so it can keep firing without overloading.

Every preset also has a short summary and a hover tooltip inside the Custom Autofit window.

### Core presets

These three suit most ships.

| Preset | What the ship plays like | Pick it when |
|---|---|---|
| **Balanced** | The all-rounder. Mixes weapons that keep dealing damage over time with weapons that hit hard in short bursts. On most warships, leftover OP is split about 60/40 between vents and capacitors; phase ships and pure carriers lean toward capacitors (about 65/35) instead. Carriers get a mix of escort and strike wings. | You're not sure what the ship should do, or it needs to handle a bit of everything. |
| **Sustain** | Built for long fights. Puts leftover OP into vents first so the ship can keep firing without overloading, favors weapons that deal steady damage without burning much flux, and keeps the weapons at a similar range so they all fire together. | The ship is a **line warship**, a front-line ship that sits in the battle line and trades fire through longer battles. |
| **Burst** | Built to hit hard and pull out. Fills capacitors first so the ship can soak up a big spike of flux, and strongly favors weapons and strike missiles that do a lot of damage in a short window. Carriers get bomber wings. | The ship is a strike ship, flanker or phase hunter that wins by closing in, unloading, and getting away. |

### Specialized presets

These six lean hard into one job.

| Preset | What the ship plays like | Pick it when |
|---|---|---|
| **Brawler** | A close-range fighter. Favors high-damage weapons that reach about 450 to 600, with extra weight on **kinetic shield pressure**: kinetic weapons, which strip enemy shields quickly so the ship can get through to the hull. Leftover OP goes about 70/30 to vents over capacitors so it can keep shooting up close. It never adds an Integrated Targeting Unit on its own, which leaves room for Safety Overrides, armor and mobility hullmods. | The ship wants to get in the enemy's face and stay there. |
| **Sniper / Kite** | A long-range build. Favors beams and railguns that reach about 900 or farther, recommends an Integrated Targeting Unit or Dedicated Targeting Core (even on smaller ships) plus Advanced Optics if unlocked, and puts leftover OP into vents first. To **kite** means staying outside the enemy's weapon range and backing off while you keep firing, so they struggle to shoot back. | The ship should fight from far away and stay out of reach. |
| **Missile Boat** | A missile-volley ship. Fills every missile slot first with the strongest missiles available, then fills the remaining slots with efficient support weapons and point defense. Recommends Expanded Missile Racks and ECCM Package if unlocked, fills capacitors first, and gives carriers bomber wings. | You want missiles to decide the fight. |
| **PD Escort** | A fleet escort that protects bigger ships. **Point defense (PD)** means small, fast weapons that shoot down incoming missiles and fighters. It packs small and medium slots with point defense and flak, leaves large slots for efficient weapons that can still hurt enemy ships, recommends Integrated Point Defense AI if unlocked, and splits leftover OP about 65/35 toward vents so the screen can keep firing. Carriers get interceptor and support wings. | The ship's job is guarding the fleet from missiles and fighters, not winning duels. |
| **Glass Cannon** | Maximum firepower, almost no staying power. Spends as little OP as possible on flux (about 0 to 5%) and takes the highest-damage weapon for every slot, however much flux it burns. Only leftover OP goes into vents and capacitors, split evenly. The ship hits very hard but overloads easily. | You fly the ship yourself, or give it to a reckless officer. It is risky on a cautious AI officer. |
| **Scrapper (0 cr)** | A zero-credit fit. Market and Black Market buying are switched off, so the fit never spends a credit. It builds a Balanced loadout using only what is already in your cargo, in storage, or fitted on the ship. | You're short on credits, or you want to use up the gear you already own. |

## Controls

| Control | What it does |
|---|---|
| `B` | Opens Custom Autofit on the Refit screen |
| `Esc` | Closes the Custom Autofit window without applying, same as **Cancel (Esc)** |
| Scroll wheel over the ship preview | Zooms in or out toward the cursor (up to 5x) |
| Left-drag on the ship preview | Pans the zoomed ship |
| Right-click or double-click on the ship preview | Resets the preview to fit the whole ship |
| `F3` | Opens the LunaLib Mod Settings (if LunaLib is installed) |

## Settings

With LunaLib installed, press `F3` to open the Mod Settings and pick **Custom Autofit**. It has 6 global defaults:

| Setting | Default | What it does |
|---|---|---|
| **Default Preset** | Balanced | The preset selected when you open Custom Autofit on a ship with no saved fit. Choose from Balanced, Sustain, Burst, Brawler, Sniper / Kite, Missile Boat, PD Escort, Glass Cannon or Scrapper (0 cr). |
| **Show Refit Screen Button** | On | Shows the `Custom Autofit...` button beside vanilla `Autofit... [V]` on the Refit screen. Turn it off to open Custom Autofit from `Hullmods & Fit...` inside vanilla Autofit instead. |
| **Auto-Recommend Hullmods** | On | Automatically adds useful hullmods for your ship and chosen preset, such as Integrated Targeting Unit, Expanded Deck Crew, Hardened Subsystems, Expanded Missile Racks, ECCM Package or Integrated Point Defense AI. |
| **Allow Black Market Purchases by Default** | On | Ticks the Black Mkt checkbox by default when you open Custom Autofit while docked at a market. |
| **Smart Weapon Groups by Default** | On | Sorts fitted weapons into balanced weapon groups when applying a fit. Turn it off to keep your own groups. |
| **Remember Fits per Ship Type** | On | Recalls your last preset, fighter role and hullmod choices for each ship type. Turn it off to always start fresh from your Default Preset. |

## AI Assistance Disclosure
This mod was built with the help of **Grok Bot**, an AI assistant. Grok Bot helped write the Java code and unit tests and generated the mod's banner, icon and poster art. No custom training data was used.

<details>
<summary><b>Source Architecture (for modders)</b></summary>

All code lives in `src/com/makethefuture/customautofit/` (package `com.makethefuture.customautofit`, 25 Java source files, Java 17, no `java.lang.reflect` - Starsector's script class loader blocks it, so dynamic lookups go through `SafeInvoke` / `MethodHandles`).

**Entry points & Refit screen integration**
| File | What it does |
|---|---|
| `CustomAutofitModPlugin` | Mod entry point. On every game load it registers the campaign plugin and the Refit button injector. |
| `CustomAutofitCampaignPlugin` | Swaps in `CustomAutofitPlugin` as the AutofitPlugin for the player's Refit screen only (NPC fleet generation is untouched). |
| `RefitButtonInjector` | Per-frame script that finds the vanilla `Autofit... [V]` button in the UI tree and mounts `Custom Autofit...` beside it, matching vanilla's font, size and style. If the screen can't be found it leaves the `Hullmods & Fit...` quick action as the way in. |
| `DirectRefitDelegate` | Public-API-only AutofitPluginDelegate used when the button is clicked outside vanilla's own Autofit dialog. |
| `CustomAutofitPlugin` | The orchestrator: extends `CoreAutofitPlugin`, runs the 3-stage solver (hullmods, then fighters and weapons, then flux), applies the result to the variant, regroups weapons and writes the log summary. |
| `SafeInvoke` | Tiny reflection-free `MethodHandle` helper (used for LunaLib and obfuscated-UI lookups). |

**UI**
| File | What it does |
|---|---|
| `CustomAutofitPickerOverlay` | The full-screen Custom Autofit window: preset buttons, inventory checkboxes, hullmod picker, Live Build Preview and Apply / Save / Cancel. |
| `PreviewViewportState` | Pure-Java zoom / pan / double-click model and scissor-rectangle math for the ship preview (unit-tested, no OpenGL). |
| `AutofitPreviewSnapshot` | Immutable result of a preview run (OP, flux, cost, planned hullmods/weapons/fighters) that the window draws. Nothing on the ship changes and no credits are spent. |
| `HullmodTagFilter` | Pure-Java model of the hullmod tag filter bar: tag collection, vanilla ordering, counts, filtering, All fallback and pill wrapping (unit-tested, no UI). |
| `HullmodCatalogHelper` | Builds and sorts hullmod picker rows and resolves description templates safely. |
| `PickerLayout` | Pure-Java geometry of the picker window, unit-tested at every UI scale. |
| `PickerText` | Pure text helpers for the picker window, unit-tested so wording never overflows its box. |

**Solver**
| File | What it does |
|---|---|
| `FitPreset` | The 9 presets (3 Core + 6 Specialized) with their names, descriptions and tooltips. |
| `HullmodPlanner` | Chooses hullmods within the OP budget, the logistics-mod cap and compatibility rules; never adds S-mods; records why each hullmod was installed or skipped. |
| `WeaponPlanner` | Picks weapons for every slot per preset, using Cargo, Storage, Market and Black Market stock. |
| `WeaponSymmetryPlanner` | Moves already-chosen weapons between interchangeable slots so identical weapons mirror left and right and a single leftover weapon takes the centerline. |
| `FighterRolePreference` | Carrier-only wing role choice (Auto / Bombers / Fighters / Interceptors). |
| `FluxPlanner` | Splits leftover OP between vents and capacitors and decides when flux hullmods are worth it. |
| `WeaponGroupPlanner` | Sorts fitted weapons into Kinetic, HE/Energy, Missile and Point Defense (Autofire ON) groups. |
| `OfficerSkillAdvisor` | Reads the captain's combat skills and suggests matching presets (gold `*` marker). |

**Data & reporting**
| File | What it does |
|---|---|
| `AutofitProfile` | Plain settings object (preset, fighter role, toggles, selected and excluded hullmods). |
| `ProfileStore` | Loads defaults JSON, your saved settings and LunaLib values; saves the last report. |
| `HullRecipeStore` | Remembers the last preset, fighter role and hullmods per ship type in campaign persistent data (a plain string map, so saves stay clean if the mod is removed). |
| `AutofitDecisionReport` | Structured record of every decision, formatted for `starsector.log` and the saved report file. |

Data files: `data/config/LunaSettings.csv` (6 LunaLib settings), `LunaSettingsConfig.json` (icon), `custom_autofit_defaults.json` (defaults).

</details>

## Changelog

### v1.4.7
- **Internal cleanup:** the mod's code now lives under the `com.makethefuture.customautofit` package name. Nothing changes in the game, and existing saves keep all of their saved hull recipes.

### v1.4.6
- **Mirrored weapon symmetry:** identical weapons now go on matching left/right (port/starboard) mounts and an odd single weapon takes the centerline mount, e.g. Heavy Autocannon centered with Heavy Mortars on the flanks, or PD Laser centered with Phase Lances left and right.
- **Smart Weapon Groups default to autofire ON** for every non-missile group; missile groups stay manual.
- **Pixel-aligned Custom Autofit... [B] Refit button** with the B hotkey and a minimum width guard so the label never clips.
- **UI scaling audit (100% / 125% / 150%):** inward-rounded preview scissor so the ship never draws over the border, whole-pixel modal centering (no blurry text at 125%), tighter status-line spacing, and extra left/right padding on the preview panel so text no longer hugs the border.
- **New Rosie-the-Riveter shipyard engineer artwork**, aligned across the forum banner, poster and both icons (assets/forum_banner.png, assets/we_can_fit_it_poster.jpg, assets/icon_256.png, assets/icon.png).
- **Fixed: Apply left the ship unchanged on the Refit screen.** The Custom Autofit... button created Starsector's refit delegate in preview mode, so the fit ran but the Refit screen never refreshed and kept showing the old loadout. It now uses a live delegate exactly like vanilla Autofit, so hullmods, weapons, fighters, vents, capacitors and weapon groups appear immediately and match the Live Build Preview to the credit, from both Custom Autofit... and Autofit... -> Hullmods & Fit...
- **Strip First follows vanilla rules everywhere:** installed hullmods can be stripped even if you have not unlocked them (as in the vanilla refit screen); only hullmods the game forbids removing right now (for example dock-only mods away from port), S-mods and perma-mods are kept. Live Build Preview and Apply now share this exact rule, so the preview matches the result.
- **Fixed the log/report capacity** ignoring Flux Coil Adjunct and Flux Distributor bonuses.
- **Fixed text overlap** between the active preset description and the Cargo / Storage / Market / Black Mkt / Strip First row (the description now has a fixed two-line box and long text is shortened).
- **Shorter preview subtitle** (`Scroll: Zoom | Drag: Pan | Right-click: Reset`); the "nothing changes until Apply" reminder moved into the preview heading.
- **Refit button placement:** Custom Autofit... now sits in the same column as vanilla Next w/ free OP with vanilla's 4 px column gap (same cut style as the vanilla buttons).

### v1.4.5
- **Vanilla-style hullmod tag filter:** A slim one-row bar of filter pills sits right above the Unlocked Hullmods list (about 24 px of height; a second row only appears if a heavily modded save has more tags than fit). It shows `All (N)`, `Selected (M)` and then only the tags that at least one listed hullmod carries, in vanilla order (`Defenses`, `Engines`, `Logistics`, `Weapons`, `Special`, `Requires Dock`) followed by any modded tags alphabetically, each with its hullmod count like the vanilla refit screen. Click a pill to filter the list instantly; your ticked hullmods and the Live Build Preview are never touched. `Selected` is a quick review of everything you have ticked. Turning `Show Incompatible` on or off recalculates the counts, and a tag with no remaining matches falls back to `All`.

### v1.4.4
- **Zoom and pan the ship preview:** Scroll the mouse wheel over the graphical ship preview to zoom in (up to 5x) toward the cursor, so you can inspect individual turrets on capitals like the Onslaught. Hold the left mouse button and drag to pan; right-click (or double-click) to snap back to the fit-to-box view. The hull and weapons are clipped to the preview frame, and the frame is always drawn on top.
- **Smart Weapon Groups now include built-in weapons:** Identical built-in weapons (for example the Onslaught's two Thermal Pulse Cannons) used to end up one per group at the end of the list (Group 5 and Group 6). They are now grouped with the rest of the fitted weapons, and identical weapons always share a single group.

### v1.4.3
- **New mod icon:** The LunaLib / mod-list icon is now the text-free female shipyard engineer holding a big spanner (64 x 64).
- **Fixed phantom "Not unlocked" hullmods:** A hullmod saved from another campaign or an older config (for example `Heavy Armor`) that you haven't unlocked has no checkbox to untick, yet it used to show up in orange as `x Heavy Armor - Not unlocked` in the Live Preview. Hullmods that aren't unlocked are now ignored everywhere (opening the window, preview, Apply, saved per-ship fits), and the `Selected: N (X OP)` counter only counts hullmods you can actually see and tick.
- **New LunaLib setting - Smart Weapon Groups by Default:** Off = Apply leaves your weapon groups alone (the vanilla autofit groups are used when you pick a vanilla goal variant).
- **New LunaLib setting - Remember Fits per Ship Type:** Off = Custom Autofit opens fresh on your Default Preset with nothing ticked and no longer saves per-ship fits.

### v1.4.2
- **Removed the post-fit summary popup:** Everything it listed is already in the Live Build Preview before you press Apply. The `Popup Log` checkbox and the `show_popup_log` LunaLib setting are gone; a short decision summary is still written to `starsector.log` on every Apply for debugging.
- **Vanilla button font:** `Custom Autofit...` now uses Starsector's own Refit-button font (`graphics/fonts/orbitron20aa.fnt`, "Orbitron 20"), 190 x 25 size and cut-corner style, exactly like `Autofit... [V]`, `Strip` and `Weapon groups...`.
- **Plain-language wording:** Tooltips, preview headers and LunaLib descriptions no longer use developer terms (e.g. "dry-run", "hull recipe", "fallback", "override"); abbreviations such as ITU/DTC are spelled out.
- **Modder docs:** Added the Source Architecture guide below; every class in `src/` has a top-level Javadoc.

### v1.4.1
- **Windows fix:** Fixed an error when opening Custom Autofit on Windows (`CoreUIAPI.getTradeMode()` null) by passing the real Refit screen UI into the fallback delegate and making market lookups crash-proof.
- **Button polish:** `Custom Autofit...` now uses the same font size as vanilla Refit buttons, and its tooltip uses plain wording instead of "modal".
- **LunaLib icon:** Bundled `LunaSettingsConfig.json`, `graphics/icons/custom_autofit_icon.png` and `icon.png` so the mod icon shows in the `F3` settings menu.
- **Smart Weapon Groups:** Groups are now always ordered Kinetic (1), HE / Energy (2), Missiles (3), Point Defense with Autofire ON (4) on Apply.

### v1.4.0
- **Cross-Platform Refit Button:** Replaced hardcoded obfuscated class names with dynamic UI-tree + `MethodHandles` discovery and a pure-API `DirectRefitDelegate` fallback, fixing direct button attachment on Windows, Linux, and macOS.
- **Live Graphical Ship Preview:** Added a framed blueprint ship & weapon renderer at the top of the Live Build Preview that updates live as you change presets or toggles.
- **Smart Weapon Group Assignment:** Added `WeaponGroupPlanner` to group Kinetic, HE/Energy, Missiles, and Autofire PD cleanly on Apply.
- **Preset-Aware Fighters & Carrier-Only Toggle:** Added `FighterRolePreference` (`Auto | Bombers | Fighters | Interceptors`), shown only on ships with fighter bays, and made `Auto` fighter selection follow the active preset.
- **Officer Skill Awareness:** Added `OfficerSkillAdvisor` with gold `*` preset markers, hover tooltips, and a 1-line preview summary.
- **Hull-Class Recipe Memory:** Added `HullRecipeStore` to remember per-hull preset, fighter role, and hullmod selections in save-safe persistent data.
- **Testing Polish:** Single-click Apply (removed 2-click red confirm), removed redundant `Spend Free OP` button, widened hullmod descriptions (64 -> 92 chars), fixed `Flux Distributor` / `Flux Coil Adjunct` preview flux math, added reliable in-Refit `Popup Log` window, streamlined LunaLib `F3` settings to 5 options, and bundled `src/` + MIT `LICENSE`.

### v1.3.1
- Rewrote Refit UI hook and LunaLib settings bridge with `MethodHandles` (`SafeInvoke`) to comply with Starsector's `ScriptClassLoader`.
- Fixed text ghosting in scrollable preview and hullmod list by swapping whole holder panels on rebuild.

### v1.3.0
- Added direct `Custom Autofit...` Refit button and two-column Live Build Preview window.

## Building from source

Compile `src/` with JDK 17 against Starsector's game jars, then package the compiled classes into `jars/CustomAutofit.jar`. The Java source is included in the download under `src/`.

## License
Released under the [MIT License](LICENSE). Copyright (c) 2026 MakeTheFuture.

---

Custom Autofit is and will always be completely free. If you enjoy my mods and want to buy me a coffee, you can support me on [Ko-fi](https://ko-fi.com/makethefuture).
