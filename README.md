# Armor & Hotbar Tracker

**Minecraft Java 1.21.11** · **Fabric Loader 0.18.1+** · **Java 21**

Track nearby players' armor, enchantments and held items. Press **Y** to pick a player and see their gear, a reconstructed hotbar, and estimates of item use.

[Download the latest JAR](https://github.com/FriendlyNeighbourhoodSpider/armor-hotbar-tracker/releases/latest) · [Report an issue](https://github.com/FriendlyNeighbourhoodSpider/armor-hotbar-tracker/issues)

This mod runs entirely on the client. No Fabric API or server plugin is required. Check your server's rules before using player tracking.

## Getting started

1. Download the JAR from [Releases](https://github.com/FriendlyNeighbourhoodSpider/armor-hotbar-tracker/releases).
2. Place it in your Fabric instance's `mods` folder. Remove any older Armor & Hotbar Tracker or KitWatch JAR. Your key binding and settings carry over.
3. Restart Minecraft, join a world and press **Y**. Click a name or head to inspect the player. Press **Esc** to close.

Change the shortcut under **Options > Controls > Key Binds > Miscellaneous > Open Armor & Hotbar Tracker**.

**Search** by clicking the field above the player list or pressing **Ctrl+F**. Type any part of a username or a nickname shown in the world or the player list. Capitalization does not matter. The filter applies to both **Near** and **Away**. Switch tabs to see each group. Click the small **x** to clear the filter. Enter or Escape leaves the search field. Press Escape again to close Armor & Hotbar Tracker.

**On / Off** in the top right controls all tracking. Turning it off immediately clears every player, item, hotbar and statistic. The setting persists across restarts. Press **Y** in a world and click **Enable Armor & Hotbar Tracker** to start a new session. No history is restored.

**Near** lists other loaded, non-spectator players within the client's render range. **Away** keeps the last observations for players who left range. The list is alphabetical and updates while the screen is open. Use the scroll wheel over either panel or its arrow buttons. Left and right arrow keys change tabs.

| Tab | What it shows |
| --- | --- |
| Armor | Four current armor slots and both hands. Scroll down for previously worn gear. Hover an item for its name, count, durability and available enchantments with levels. |
| Held items | A nine-slot hotbar fills as the player switches items. The blue slot shows their current main-hand item. The offhand appears separately. Click **History** for the original list of changes. |
| Statistics | Estimated uses and the last held stack size for pearls, regular and enchanted golden apples, Strength, Speed and Instant Health. A dash means no held stack was observed. |

### Reading the hotbar

Slots fill from left to right in the order you first see distinct main-hand items. Minecraft does not share the other player’s hotbar slot numbers. Switching from sword to axe and back highlights the first sword slot again. The same item keeps its place as durability or quantity changes. Different enchantments or potion effects can occupy separate slots. Hover an item for its quantity and enchantments. Older items also show when you last saw them.

Once all nine slots are full, a new item replaces the one held least recently. The **History** button still shows earlier changes in both hands, newest first. Click **Hotbar** to go back. When a player is away, the hotbar keeps the last observations without the live blue highlight.

### Interpreting the numbers

When enabled, Armor & Hotbar Tracker starts observing when a player enters range, even with the screen closed. Minecraft shares equipment changes. Other inventory slots and their numbers remain unknown. An item never held, a brief switch the server skipped, or a stack count or enchantment hidden by a server cannot be recovered. The last seen quantity can differ from what remains. Identical stacks switched without an equipment update look like one stack.

Pearls and thrown potions use projectile identity, owner and item data. Meals and drinks use visible item-use timing or a completion cue. Lag, late cancellations, missing events and projectiles first encountered in flight can affect usage estimates. Drinkable, splash and lingering variants count in their respective categories. Other potions may appear in held history but are excluded from statistics.

### Reset and privacy

Click the clock in the upper right to cycle between 1, 5 and 10 minutes. The default is 5. Returning before expiry keeps that player's observations. Expiry removes the entire row, including the head, gear, reconstructed hotbar, held history and statistics. Disconnecting clears the session. There are limits of 512 recent held-item changes and 128 past armor changes per player.

Observations stay in memory. The only mod preference file is `config/kitwatch-timeout.txt`, containing the timeout in minutes and the on/off setting. Existing one-line settings files keep their timeout and start with tracking enabled. Search text stays in the open screen. Minecraft stores the key binding. The mod uses the client’s normal skin textures and sends no extra requests for inventory data.

## Interface

The selected player and active hotbar slot are blue. Hover a row for details. Smaller windows stack the equipment details on two lines and shorten the reset timer to its clock icon and duration. This version skips player profiles whose names are blank or consist only of invisible characters. On servers that hide profile names, this can also hide genuine players. The filter applies on all servers.

The four UI textures include icons and lettering rendered from Inter 3.019 Regular and Semi Bold. Inter is copyright 2020 The Inter Project Authors. See the SIL Open Font License in `src/main/resources/Inter-OFL.txt` or `Inter-OFL.txt` inside the mod JAR. Minecraft renders other scripts, player heads, tooltips and item textures. Resource packs may change their appearance.

## Source and verification

The generated textures and character widths are included. A normal build needs no installed fonts. To regenerate them optionally, run `java tools/BakeUi.java /path/to/Inter-Regular.otf /path/to/Inter-SemiBold.otf` with Inter 3.019.

With JDK 21 and Gradle 9.2.0, run `gradle build` from the extracted project directory. The remapped mod is in `build/libs`. The `verifyClient` task runs a Fabric pre-launch test with simulated players and a recording GUI surface. Test-only reflection and fixtures are excluded from the mod JAR.

Version 1.3.2 passed 201 checks covering blank profiles, full row removal at all three timeout settings, the four interface textures, search editing, nickname and profile filtering, the tracking switch, keyboard focus, hotbar placement and replacement, stack updates, item history, counters, timeout boundaries, selection, enchantments, clicks and small and large screen layouts. Separate headless checks loaded the remapped JAR alone and alongside Component Guard 1.7.0 and verified seven hooks in each case. Live multiplayer, GPU rendering, launcher-specific behavior and individual server settings remain untested.
