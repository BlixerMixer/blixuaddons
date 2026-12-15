# Changelog

All notable changes to blixuAddons.

## [1.0.2] - 2026-12-15

### Added
- **Stretched Resolution** (Camera tab): stretches the world sideways like CS stretched res. The GUI, HUD and crosshair stay sharp.
  - Presets: 4:3 (1440×1080, 1280×960, 1024×768), 5:4 (1280×1024), 16:10 (1680×1050), 3:2 (1620×1080) and 1:1 (1080×1080)
  - **Custom**: type a ratio (`1:2`), a resolution in pixels (`1280x720`), or use a slider
  - Only the shape of the resolution is used; the game still renders at your window's full resolution

### Fixed
- Release builds now use Java 25 and the jar is attached to the release automatically

## [1.0.1] - 2026-12-08

### Added
- New **bx logo** in the menu sidebar and as the mod icon
- `/blixu hud` opens the HUD editor straight from chat
- Settings gear on every HUD element in the HUD editor, sliding out that element's settings
- **Profit Tracker** HUD with a frosted see-through background, and a button to turn off SkyHanni's slayer and Diana profit trackers so they don't double up
- Whole-config **export/import** (clipboard) in Config Profiles
- One **Export / Import** for all player cosmetics in the Player Customizer
- Live menu previews use the **real mob and block models** with the actual in-game glow (design, edge, aura and animation update as you change settings)
- Block Overlay preview from **your own point of view**, aiming at a crafting table
- Sven slayer visuals, laser wall renderer, third-person aim, cosmetic fur
- Funny quotes that rotate every 5 seconds in the empty space of the menu

### Changed
- Menu window is wider and frosted, and fits more cards side by side
- Long cards (Profit Tracker, HUD Blur & Glow, Damage Tags…) now span the full width with their settings in balanced columns
- Config Profiles always sits at the bottom of the HUD page
- HUD Blur & Glow split into Panel, Blur, Glow and Accent & motion sections
- Shorter previews on the Active Modules and Combat Visuals cards (less dead space)
- Player Customizer: the config card stays in one fixed place so it never covers what you're editing; bigger shadow behind the header
- UI font switched from Inter to Rubik
- Version in the menu is read from the mod itself

### Fixed
- Game crash on Vulkan when opening the menu (`/blixu`) with glow previews on screen
- Crash when a menu preview mob was checked by the mob glow before it had an ID
- Glow previews showing no aura around the model
- Block Overlay preview drawing every block as a crafting table

### Removed
- Per-module save/export preset rows (replaced by the single whole-config export)
- Per-part export buttons in the Player Customizer
- Bundled Inter font files

## [1.0.0] - 2026-10-25

- First public release
