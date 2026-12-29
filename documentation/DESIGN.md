# `Everything In Its Place` — hotbar locks, pick slots and carried shulker boxes (design)

Status: built. This is the spec the code follows, and comments in the code point to its sections.
Target: Minecraft 26.4 / 26.4.1, Fabric Loader 0.20.x, Fabric API 0.169.x.
The mod id is `everything-in-its-place`.

## 1. Purpose

A standalone mod. Parts 1-5 are client-only and work on any server. Parts 6 and 7 are an optional
server-side add-on; with no server part the client still does 1-5 in full. A player without the
mod gets 6 and 7 from the server alone.

1. **Lock hotbar slots.** With an axe, a pickaxe and a shovel in slots 1-3, middle-clicking a
   block while mining replaces the pickaxe in vanilla. With the mod, the block goes to slot 4,
   say, and the selector moves there.
2. **Limit where middle-click may put things**, slots 4-7 by default.
3. **Round robin** through those slots, unless the block is in one of them already.
4. **Settings** for all of this: filters per slot ("any stairs always go to slot 7"), markers with
   colours, and named profiles remembered per server.
5. **Soft lock**, for the middle click only, and **hard lock**, which also prevents dropping (Q)
   or moving the item by accident.
6. **Pull from shulker boxes**: a block that is only in a carried box comes out by itself.
7. **Open a carried shulker box** with a right-click on it in the inventory, like a chest. Off
   until the server's owner turns it on.

"Middle mouse" below means the vanilla **Pick Block** key mapping (`Options.keyPickItem`).
If the player rebinds Pick Block, the mod follows the binding.

## 2. Terms

- **Slot 1-9**: hotbar slots as the player sees them (number keys). In code these are
  inventory indices 0-8; the main inventory is 9-35; the offhand is 40 (`Inventory.SLOT_OFFHAND`).
- Every hotbar slot has exactly one **role**. Any slot can take any role.
  - **Pick**: pick block may put items here (default slots 4-7).
  - **Free**: pick block writes here only through a matching filter; it may select an item already here.
  - **Soft lock**: the mod never moves this slot's item out. A matching filter may fill it only while it is empty.
  - **Hard lock**: soft lock, plus Q, Ctrl+Q, F (offhand swap) and inventory-screen moves
    of this slot's item are blocked.
- **Filter**: an optional list of item ids and tags on a slot (4.3).
- **Pick order**: the round-robin order of the Pick slots (default 4, 5, 6, 7).
- **Profile**: a named set of the per-loadout settings (4.7).
- Roles are exclusive, so "a locked pick slot" cannot exist. If a hand-edited config
  gives a slot two roles, the lock wins and the slot leaves the pick order.
- Locks belong to the slot position, not to the item. A locked slot that empties stays
  locked. Pick block fills it again only through a matching filter.

## 3. How vanilla 26.4 pick block works (checked in the game jar)

Checked with `javap -p -c` on the Mojang-named 26.4 merged jar. In 26.4.1 the following are
identical: the signatures of `Minecraft`, `MultiPlayerGameMode`,
`ServerGamePacketListenerImpl`, `Inventory`, `ItemContainerContents`, both container
screens, the click packet and the input/action enums, and the bytecode of
`pickBlockOrEntity`, `handlePickItemFromBlock`, `tryPickItem`, `getSuitableHotbarSlot`
and `dropItem`.

- Client: `Minecraft.handleKeybinds()` calls `Minecraft.pickBlockOrEntity()` on each
  `keyPickItem.consumeClick()`. That calls `MultiPlayerGameMode.handlePickItemFromBlock(BlockPos, boolean)`
  or `handlePickItemFromEntity(Entity, boolean)`; the boolean is `Minecraft.hasControlDown()`.
  Both only send `ServerboundPickItemFromBlockPacket(pos, includeData)` /
  `ServerboundPickItemFromEntityPacket(id, includeData)`. The client changes nothing itself.
- Server: `ServerGamePacketListenerImpl.handlePickItemFromBlock` checks
  `isWithinBlockInteractionRange(pos, 1.0)` and `isLoaded`, then builds the item with
  `BlockState.getCloneItemStack(LevelReader, BlockPos, includeData)` (block data only when
  `hasInfiniteMaterials()`), and calls private `tryPickItem(ItemStack)`. Fabric API wraps
  that call with `PlayerPickItemEvents.BLOCK` / `.ENTITY` (a non-null result overrides the item).
- `tryPickItem`: `Inventory.findSlotMatchingItem(stack)` scans slots 0-35 with
  `ItemStack.isSameItemSameComponents`. In the hotbar: `setSelectedSlot(i)`. In the main
  inventory: `Inventory.pickSlot(i)`. Not found and `hasInfiniteMaterials()`:
  `Inventory.addAndPickItem(stack)`. Then it sends `ClientboundSetHeldSlotPacket` and runs
  `inventoryMenu.broadcastChanges()`.
- `pickSlot` and `addAndPickItem` both choose the slot with `Inventory.getSuitableHotbarSlot()`:
  the first empty slot counting from the selected one, otherwise the first **non-enchanted**
  slot counting from the selected one, otherwise the selected slot. That is why an
  unenchanted pickaxe you are holding gets swapped out. `addAndPickItem` moves the old item
  to `getFreeSlot()` (any empty slot 0-35) or overwrites it if there is none.

The server decides the slot, so the client cannot just "choose a different slot" in the
pick packet. The mod therefore **does not send the pick packet** in survival (except with
*Let the server decide*, 4.1 step 4). It works out the item and the slot itself and sends
only packets a vanilla client may send.

## 4. Behaviour spec

### 4.1 Pick block (features 1, 2, 3)

When Pick Block is pressed and the active profile has the mod on:

0. **Skip cases.** Spectator: vanilla. Creative with creative behaviour = Vanilla: vanilla.
   Creative Ctrl+pick: section 4.4. Otherwise the client works out the picked item W (same
   calls as the server, section 5.2). If W is empty, go to step 4.
   **Already in your hand:** if the selected slot holds W, do nothing, wherever else W is.
   Nothing would change.
1. **Already in the hotbar.**
   - Reuse = *Whole hotbar* (default): if any hotbar slot holds W, select it. With
     several matches, prefer a Pick slot, then the lowest number. Done.
   - Reuse = *Pick slots only*: if a Pick slot, or a slot whose filter matches W, holds W,
     select it. Done. Other matches are only used at step 4.
2. **In the main inventory.** Take the lowest-index matching stack in slots 9-35. Target
   T = 4.2. If there is no T, go to step 4. Swap the stack with T: the item that was in T
   goes to where the picked stack was, so nothing needs a free slot. Select T.
3. **Not in the inventory.**
   - Creative (mod rules): T = 4.2 (if none, step 4). Put W into T. The item that was in T
     moves to the first empty main-inventory slot; with none, it is overwritten (vanilla
     creative does the same). Select T.
   - Survival/adventure: if W is in any hotbar slot, go to step 4. Otherwise, if the shulker
     pull is available and on (4.6) and T exists, ask the server to pull W into T.
     Otherwise go to step 4.
4. **Fallback.** If any hotbar slot (any role) holds W, select it. If not, and *Let the
   server decide* is on (default off), and a T exists (W known: 4.2 in full; W empty: only
   4.2 (b)/(c)), select T, then let the vanilla pick packet go. The server's
   `getSuitableHotbarSlot()` starts from the selected slot, so when T is empty the item
   lands in T. If T is full, vanilla may choose another empty or non-enchanted slot, even a
   locked one. The locked item is then moved to the main inventory, never deleted. The pointer
   moves on only when something arrived in T, so pressing on blocks the player doesn't have
   keeps one slot selected. If no T exists, nothing is sent. Otherwise nothing happens,
   silently, as in vanilla. One case is explained: the item is in a carried shulker box, but the
   server doesn't have the mod (4.6).

Rules that always hold:
- The selector moves only to the slot that now holds W. After a shulker pull it moves when
  the server confirms. If nothing happened, the selector stays where it was. *Let the server
  decide* is the exception: it selects T first, as the server's answer depends on it.
- Pick block writes to a Free slot only through a matching filter, and to a locked slot only
  through its own matching filter while the slot is empty. It never moves an item out of a locked
  slot. Selecting a locked slot that already holds W is allowed, since nothing is replaced.
- If there is no target (no Pick slots and no matching filter slot), steps 2-3 do nothing.
  The mod never falls back to vanilla's choice on its own, because vanilla's choice could
  land on a locked slot. The only exception is the opt-in *Let the server decide*.
- The offhand is never searched (vanilla does not search it either).
- Several picks in one tick are processed in order against the client's updated inventory.

### 4.2 Choosing the target slot T

- (a) **Filter.** Slots whose filter matches W and whose role lets W in (table in 4.3).
  If there are several: a slot matched by an exact item id beats one matched by a tag.
  Then an empty slot beats a full one, then the lowest slot number. The pointer does not move.
- (b) **Empty pick slot.** Only when *Fill empty pick slots first* is on (default). Starting
  at the pointer and wrapping around, the first empty general candidate.
- (c) **Round robin.** The general candidate at the pointer.
- General candidates = Pick-role slots without a filter, in pick order. A slot with a filter
  takes no turns, whatever its role; nor does a Free, Soft or Hard slot.
- After (b) or (c) fills a slot, the pointer moves to the candidate after it. Selecting an
  existing match does not move the pointer. The pointer starts at the first slot in the
  order on world join, and resets when the order is edited or the profile changes. It is
  not saved.
- Example: order 4-5-6, all full, pointer at 4, slot 7 Free with `#minecraft:stairs`, empty.
  Stone goes to 4, dirt to 5, oak stairs to 7 (pointer stays at 6), sand to 6.
- **Holding the slot the pointer is on**: (c) may replace the pick slot in your hand
  with a different block. Picking the block you already hold does nothing (4.1).

### 4.3 Slot filters (new)

- **What a filter holds**: one or more entries; W matches if any entry matches.
  - Item id, e.g. `minecraft:oak_stairs`. Exact item.
  - Item tag, e.g. `#minecraft:stairs`. Any item in that tag. Tags come from the server you
    are on, so vanilla, datapack and mod tags all work, and they follow that server's datapacks.
- **Not supported, and why**:
  - Name patterns: display names change with the game language, with renaming and with
    resource packs, so one filter would match differently per player.
  - Wildcards on ids: `*stone*` also matches redstone and stone tools. Tags already name the
    groups people mean.
- Matching looks only at W's item (`ItemStack.is(TagKey)` / `is(ResourceKey)`). It ignores
  count, name and other components.
- **Unknown entries** (a typo, a missing mod, or a tag this server does not have) are kept
  but match nothing. The editor shows them greyed with "unknown here". Every pick looks at the
  tags as they are at that moment.
- **Any slot may have a filter.** The filter lets matching items in; the role decides what
  may be pushed out:

| Role + filter | Matching W | Non-matching W |
|---|---|---|
| Pick or Free | goes here first (a); replaces what is there | never written |
| Soft / Hard lock | goes here only while the slot is empty | never written |

- A filter makes a slot a **filter slot**: only matching items are put there, and it leaves the
  round robin. Pick and Free then mean the same thing.
- **A filter slot holding something else** (an item its own filter does not match): unlocked,
  the matching W replaces it, and the old item goes where W came from; it is never deleted in
  survival. Locked, the slot is skipped, and W goes through (b)/(c).
- **Example**: 1-4, 7 and 8 locked (sword, pickaxe, shovel, bow, water bucket,
  rockets), 5 Pick, 6 with a filter for stairs, slabs and doors. Stairs go to 6, and another
  stair or a door replaces them there. Everything else goes to 5. Without the filter, picks
  alternate between 5 and 6, whatever is in them.
- **A hard-locked empty slot with a filter**: a matching W fills it, then the hard lock
  protects it (Q blocked). That is the way to keep a refillable, undroppable stairs slot.
- Filters never change step 1: W already anywhere in the hotbar is selected, even if a
  filter points elsewhere.

### 4.4 Creative, adventure, spectator

- Survival, adventure, hardcore: rules above.
- Creative, setting *Mod rules* (default): steps 1-2 as in survival; step 3 places a new
  copy. **Ctrl+pick (copy block data)** on a block with a block entity (a chest, a sign)
  needs data that only the server has, so it always takes this path. The mod empties T by moving its item to a free main slot, selects T, and
  sends the vanilla pick packet with `includeData = true`. T is empty and selected, so
  `getSuitableHotbarSlot()` returns T and the item lands there. If there is no T or no
  free main slot, Ctrl+pick does nothing, because vanilla could otherwise pick a locked slot.
  T comes from 4.2 using the item as the client knows it. Filters match by item, so they still apply.
  - Until the server has filled T, or for one second at most, further picks are ignored. The
    client still sees T as empty then, so a second pick could end up in a locked slot.
  - Ctrl+pick on any other block or on an entity is a normal pick (steps 1-3): the client can
    work out the whole item itself, such as the level of a light block.
  - Ctrl+pick on a player or mannequin has no item. For an operator vanilla prints its profile
    instead, so the mod still sends that packet. In case the server gives an item for it, the
    mod first selects a slot from which vanilla would put the item in a Pick slot without a
    filter, and then goes back. If there is no such slot, it sends nothing.
- Creative, setting *Vanilla*: the mod stays out of pick block (locks still apply).
- Spectator: the mod does nothing.

### 4.5 Hard lock (feature 5)

For a hard-locked slot, the mod blocks:
- Q and Ctrl+Q while the slot is selected.
- F (swap with offhand) while the slot is selected.
- In any inventory or container screen: picking the item up, shift-clicking it, Q/Ctrl+Q
  over it, number-key or F swaps that move it out, a number-key swap that targets it
  from another slot, and a double-click collect that would pull from it.
- In the creative screen, the same clicks on every tab, and a number key that would put a new
  item over it. Shift-click on the bin (clear the inventory) and loading a saved toolbar
  still work, but leave the hard-locked slots as they are.
- Not blocked, because the item stays in the slot: adding more of the same item to it,
  drag-spreading into it, creative middle-click copy.

Using the item is never blocked: placing, eating, throwing, putting it in an item frame.
A hard lock can't survive a death: the server drops everything (unless the world has the
keepInventory game rule), and no client mod can stop that. An item that breaks or is used up
also leaves the slot empty (the slot stays locked). Section 7 lists the rest.
Pick block may select a hard-locked slot that already holds the picked block (4.1 step 1).
That's expected: Q is then blocked there, as on any hard-locked slot.
Soft and hard locks also apply in creative, where the creative screen is covered
best-effort (section 5.1).

### 4.6 Shulker pull (feature 6, optional server part)

This is the pull for a player with the mod. For one without it, see 6.2.

- Applies only in survival/adventure, only when W is nowhere in slots 0-35, only when the
  server announces support, and only when the profile's *Shulker pull* is on (default on).
- The server searches the player's carried shulker boxes (hotbar then main inventory,
  lowest index first). It does not look inside boxes in boxes, bundles, the offhand,
  armour slots or the ender chest. In the first box that has W, it takes the first
  matching box slot, which is never more than one stack, and puts it in T.
  T comes from 4.2, so filters apply.
- The item that was in T goes to the first empty main-inventory slot (9-35). If there is
  none, it goes into the box slot that was just emptied, but only if a box may hold it
  (`Item.canFitInsideContainerItems()`). Otherwise the request is refused and nothing changes.
- On success the server selects T. On refusal nothing changes and nothing is shown. The
  Behaviour tab's server line shows the lasting reasons: disabled by server, no permission.
- On a server without the mod, a pick that would have been a pull shows one line above the hotbar:
  "It's in a shulker box, but this server doesn't have the mod". Not when *Shulker pull* is off, and
  not when *Let the server decide* sends the pick to the server.

### 4.7 Profiles (new)

- **Per profile** (one loadout): mod on/off, slot roles, filters, pick order, fill empty
  first, reuse, creative behaviour, shulker pull, let the server decide.
- **Global**: display (markers and overlay), key bindings (in vanilla `options.txt`),
  the server → profile map, the default profile, the new-server rule and auto-switch.
- **Server key**: built from the connection's `ServerData.ip`, lowercased, trimmed,
  with any trailing dot and the default port `:25565` removed (other ports kept).
  - Singleplayer (`Minecraft.hasSingleplayerServer()`): the key `singleplayer`, one key for
    all worlds.
  - LAN (type `LAN`): `lan:<host>`, without the port, because a LAN port changes every time
    the world is opened.
  - Realms (type `REALM`): `realms:<ServerData.name>`, the realm's name, because its address
    can change. Read in the 26.4 code, not tried on a real Realm. Two Realms with the same
    name share a key, and renaming one makes it a new server.
  - A proxy network (one address, many servers behind it) is one key: a switch between its
    servers keeps the same `ServerData`, so the JOIN that fires again changes nothing.
  - The same server under two addresses (name and IP) gives two keys; each is remembered
    separately.
- **On join** (`ClientPlayConnectionEvents.JOIN`), with *Switch profile on join* on (default):
  - Known key: apply its profile.
  - Unknown key: apply the *On a new server* rule, either *Default profile* (default) or
    *Last used profile*, and remember that choice for the key.
  - Silent unless the profile actually changes, then one action-bar line: "Profile: Building".
- **Switching** with the *Next profile* key or the picker applies at once. It also updates
  the map for the current server, so that server gets this profile next time. Locks, filters
  and markers change immediately, and the round-robin pointer resets. Switching while
  disconnected (main menu) only changes the last-used profile.
- **Managing**: New (from defaults), Duplicate (copy of the selected), Rename, Delete,
  Set as default.
  - Names are 1-32 characters and unique ignoring case.
  - Each profile has a stable id (`p1`, `p2`, …) that the server map uses, so renaming
    never breaks a mapping.
  - The last profile cannot be deleted, and Delete asks to confirm. Deleting removes that
    profile's server mappings (those servers fall back to the new-server rule). If it was
    the default, the first remaining profile becomes the default.
- The Profiles tab lists remembered servers with their profile, a picker to change it, and
  a *Forget* button. The config file holds addresses of servers you joined, so be careful
  when sharing it.

### 4.8 Markers and overlay (new, client-only)

- **Where**:
  - The HUD hotbar (on by default).
  - The player's hotbar row in every inventory or container screen (on by default). This
    covers the inventory, chests and furnaces; the creative screen is best-effort.
  - *Show markers* hides all of them at once, and so does its key. It changes only how things
    look: locks, picks, filters and pulls work exactly as before.
  - Hidden with F1, in spectator, and while the profile has the mod switched off. Nothing is
    ever sent to the server.
- **Styles**, each on/off:
  - *Icon*: a small padlock in the top-left corner, with an open shackle for soft and a
    closed one for hard. A filter slot gets a small funnel in the top-right.
  - *Frame*: a 1-px border in the role colour.
  - *Underline*: a 2-px bar just under the item's square.
  - *Tint*: a translucent fill in the role colour.
  - Defaults: icon on, underline on, frame off, tint off.
- **Colours per role** (hex, with presets): Pick `#55FF55`, Filter `#55AAFF`, Soft `#FFAA00`,
  Hard `#FF5555`; Free has none. On a filter slot, the filter colour replaces the role colour.
  The lock role still shows through the icon.
- **Opacity**: *Marker opacity* (icon, frame, underline; default 100 %) and *Tint opacity*
  (default 35 %).
- Soft and hard differ by shape, not only colour, so the markers work for colour-blind
  players. The art is the mod's own small sprites.
- All display settings are global, not per profile.

## 5. Client implementation

### 5.1 Hooks (one client-only mixin config; MixinExtras ships with Fabric Loader)

| Target (26.4 Mojang names) | Injection | Purpose |
|---|---|---|
| `MultiPlayerGameMode.handlePickItemFromBlock(BlockPos, boolean)` | `@Inject` HEAD, cancellable | run 4.1 instead of sending the vanilla packet |
| `MultiPlayerGameMode.handlePickItemFromEntity(Entity, boolean)` | same | same, for entities |
| `MultiPlayerGameMode.dropItem(LocalPlayer, boolean)` | HEAD, cancellable | hard lock: Q / Ctrl+Q (it predicts with `Inventory.removeFromSelected` before sending, so cancel at HEAD) |
| `Minecraft.handleKeybinds()` → `ClientPacketListener.send(Packet)` | `@WrapWithCondition` (the only `send` in that method; also check the action is `SWAP_ITEM_WITH_OFFHAND`) | hard lock: F |
| `MultiPlayerGameMode.handleContainerInput(int, int, int, ContainerInput, Player)` | HEAD, cancellable | hard lock in every screen. All vanilla screen clicks pass through here, via `AbstractContainerScreen.slotClicked(SlotWidget, int, int, ContainerInput)` |
| `CreativeModeInventoryScreen.slotClicked(...)` | HEAD, cancellable; `@WrapWithCondition` on its `Slot.set` and `handleCreativeModeItemAdd` calls | hard lock in the creative screen; clearing the inventory skips hard-locked slots |
| `CreativeModeInventoryScreen.handleHotbarLoadOrSave(...)` | `@WrapWithCondition` on `Inventory.setItem` and `handleCreativeModeItemAdd` | hard lock: loading a saved toolbar skips hard-locked slots |
| `CreativeModeInventoryScreen.SlotWrapper.target` | `@Accessor` | the real slot behind the creative inventory tab's slots |
| `MultiPlayerGameMode.ensureHasSentCarriedItem()` | `@Invoker` | send the new selected slot at once |
| `SlotWidget.extractWidgetRenderState` | end | markers in screens (5.4) |

The hooks sit on `MultiPlayerGameMode`, not on the mouse button. Because of that they also
catch other mods that call the same methods. When the mod runs the vanilla packet itself
(4.1 step 4, 4.4 Ctrl+pick), the pick hooks let that call through.

### 5.2 Doing a pick (no new packets; only what a vanilla client sends)

- Work out W on the client the way the server does: blocks use
  `level.getBlockState(pos).getCloneItemStack(level, pos, false)`, entities use
  `entity.getPickResult()`. Match with `ItemStack.isSameItemSameComponents`, like
  `findSlotMatchingItem`.
- Select: `Inventory.setSelectedSlot(i)`, then the `ensureHasSentCarriedItem` invoker sends
  `ServerboundSetCarriedItemPacket`. This matters because `MultiPlayerGameMode.tick()` runs
  before `handleKeybinds()` in `Minecraft.tick`, so without the invoker the slot change
  would go out a tick late.
- Swap: `gameMode.handleContainerInput(player.inventoryMenu.containerId /*0*/, menuSlot,
  T, ContainerInput.SWAP, player)`. Menu slots: main inventory 9-35 map 1:1
  (`InventoryMenu.INV_SLOT_START..INV_SLOT_END`); hotbar index h is menu slot 36+h
  (`USE_ROW_SLOT_START`). This applies `AbstractContainerMenu.clicked` locally (instant
  prediction) and sends `ServerboundContainerClickPacket` with the changed-slot hashes. The
  server's `handleContainerClick` only needs a matching container id (0 when no other
  menu is open), and the player must not be a spectator or dead. No open inventory screen
  is needed. A state-id mismatch makes the server resend the full inventory.
- Only act when `player.containerMenu == player.inventoryMenu`. Otherwise do nothing.
- Creative put: set the slot locally and call `handleCreativeModeItemAdd(stack, 36+T)`,
  which sends `ServerboundSetCreativeModeSlotPacket`. The server accepts menu slots 1-45
  when `hasInfiniteMaterials()`. The displaced item goes to its new slot the same way.

### 5.3 Hard-lock guard (pure rule, unit-tested)

In `handleContainerInput`, resolve `menu.slots.get(slotNum)`. It is a hotbar slot when
`slot.container` is the player's `Inventory` and `slot.getContainerSlot()` is 0-8, so the
check works in chests and furnaces too. For a hard-locked slot:
- `PICKUP` (left or right click) is three cases. (a) Empty cursor: it would take all or half
  out, so block. (b) Cursor holding a different item: it would swap the locked item out, so
  block. (c) Cursor holding the same item (`ItemStack.isSameItemSameComponents`) with room
  left in the slot: it only merges in, so allow it (section 4.5).
- `QUICK_MOVE` on the locked slot itself moves it out: block. Shift-clicking another slot
  whose item merges INTO the locked one is allowed (the clicked slot isn't locked).
- `THROW` and `SWAP` on it: block.
Each of these is a unit-test case for the guard. Also block a `SWAP` whose button is a
hard-locked hotbar index (button 40 is the offhand; it is blocked when the clicked slot is
locked). Also block `PICKUP_ALL` when a hard-locked slot holds an item matching the cursor.
`QUICK_CRAFT` and `CLONE` pass. The mod's own swaps never take items out of locked slots
(a filter only fills an empty one), so they pass.

### 5.4 Filters, profiles, markers, keys

- **Filters**: an id is compared with the item's own id; a `#tag` is asked through
  `ItemStack.is(TagKey.create(Registries.ITEM, id))` at every pick. The item always knows the
  tags it has now, so there is nothing to compile, cache or re-resolve: a tag reload, a join or
  a profile switch counts from the next pick. The id/tag field suggests names from the
  client's item registry and the item tags the server sent.
- **Profiles**: `ClientPlayConnectionEvents.JOIN` builds the server key from
  the connection's `ServerData` / `hasSingleplayerServer()` and applies the profile (4.7).
  Whether the player has left is checked at each switch, not on `DISCONNECT`: Fabric may raise
  that from the network thread, after the next server was joined. Every profile change is
  saved at once.
- **Markers**:
  - HUD: WRAP the vanilla hotbar element, so the markers draw exactly when and where the
    hotbar does (a mod that hides or moves the hotbar, or another mod hiding it while chat is
    open, takes the markers with it; if a mod replaces the hotbar outright, neither draws):
    `HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, old -> element)`, whose
    `extractRenderState(GuiGraphicsExtractor)` calls `old.extractRenderState(g)` then draws
    the markers, and whose `update(DeltaTracker)` calls `old.update(...)` (Fabric API 0.169's
    rendering-v1 30.0.x: `replaceElement(Identifier, Function<HudElement, HudElement>)`;
    `HudElement` has `extractRenderState(GuiGraphicsExtractor)` and a default `update`). Slot cells follow
    vanilla `Hud.extractItemHotbar`: a 182×22 bar at (width/2 − 91, height − 22), slot i at
    +i·20.
  - Screens: a mixin at the end of `SlotWidget.extractWidgetRenderState`, where vanilla draws one
    slot of any container screen, for the hotbar slots identified as in 5.3. There the marker is
    over the item but under the stack on the cursor and the tooltips; `ScreenEvents.afterExtract`
    would draw over those. The widget knows its place, so nothing needs `leftPos` or `topPos`.
- **Keys**: `KeyMappingHelper.registerKeyMapping` (fabric-key-mapping-api-v1) under a mod
  category (`KeyMapping.Category.register(Identifier)`). The keys are *Turn the mod
  on or off*, *Toggle soft lock on selected slot*, *Toggle hard lock on selected slot*, *Next profile*,
  *Show or hide the markers* and *Open settings*, all unbound by default. The first one comes first in Controls.
  - *Turn the mod on or off* is the *Mod* switch of the settings screen: it changes the active
    profile and is saved. Off is the normal game, with no locks and no markers. It shows
    "Everything In Its Place: off" or "on".
  - *Show or hide the markers* is the *Show markers* switch of the Display tab.
  - A toggle or a profile switch shows one action-bar line, e.g. "Slot 2: hard lock".
  - The same toggle again makes the slot Free. The other toggle replaces the lock.
  - Toggling a lock on a Pick slot removes it from the pick order. Unlocking makes it Free.
    The filter stays either way.
- The settings screen uses plain vanilla widgets, with no config-library dependency.

## 6. Optional server part (feature 6)

### 6.1 Payloads and handshake

All registered in the common entrypoint with `PayloadTypeRegistry.serverboundPlay()` /
`clientboundPlay()` (fabric-networking-api-v1 6.4.10 in Fabric API 0.169.5).

| Id | Dir | Fields |
|---|---|---|
| `everything-in-its-place:hello` | S→C | protocol (int, =1), access (ALLOWED, DISABLED, NO_PERMISSION, PLAYER_OFF), cooldownTicks (int) |
| `everything-in-its-place:pull` | C→S | requestId (int), kind (block/entity), pos or entityId, targetSlot (0-8) |
| `everything-in-its-place:pull_result` | S→C | requestId, status (OK, NOT_FOUND, IN_INVENTORY, NO_ROOM, SCREEN_OPEN, RATE_LIMITED, NO_PERMISSION, DISABLED, BAD_REQUEST, PLAYER_OFF) |

- Server: on `ServerPlayConnectionEvents.JOIN`, send `hello` only if
  `ServerPlayNetworking.canSend(player, HELLO)`, so clients without the mod never see it. It is sent again when the player turns the pull off or
  on (6.5).
- Client: treat pull as available only after a `hello` with access ALLOWED
  **and** `ClientPlayNetworking.canSend(PULL)`, and only when the protocol is 1. Never
  send `pull` otherwise, so a server without the server part never gets an unknown payload.
- A `hello` with another protocol is read to its end and not understood: the client shows that
  the server has another version. A status or access number nobody knows reads as a refusal.
- The request carries no box positions and no item. The server works out the item and
  finds the box itself when it handles the request, so stale or forged indices are useless.
  Filters and locks stay on the client; the server only gets the target slot.

### 6.2 Server handler (runs on the server thread)

Fabric's `ServerPlayNetworkAddon` runs the handler on the server thread (it checks
`isSameThread`, else `MinecraftServer.execute`). The whole operation is therefore one
step with nothing in between. Steps:

1. Refuse if: pull disabled in the server config; no permission; turned off by the player (6.5); spectator, creative or
   `isDeadOrDying()`; `containerMenu != inventoryMenu`; `inventoryMenu.getCarried()` not
   empty; targetSlot not 0-8; the player's previous pull was fewer than `cooldownTicks` ago.
2. Work out the item the way vanilla does. Block: `isWithinBlockInteractionRange(pos, 1.0)`,
   `isLoaded`, then `PlayerPickItemEvents.BLOCK` override, else
   `getCloneItemStack(level, pos, false)`. Entity: `getEntityOrPart(id)`,
   `isWithinEntityInteractionRange(e, 3.0)`, then the `ENTITY` event, else `getPickResult()`.
   Refuse if empty, not enabled (`isItemEnabled`), or W is itself not allowed in a box
   (`!canFitInsideContainerItems()`).
3. Refuse with IN_INVENTORY if `Inventory.findSlotMatchingItem(W) != -1`.
4. Find the box. Candidates are inventory slots 0-35 except targetSlot, where the item's
   block is a `ShulkerBoxBlock`, `getCount() == 1`, and there is no `CONTAINER_LOOT` and
   no `LOCK` component. Read `DataComponents.CONTAINER` (`ItemContainerContents`) into
   a `NonNullList` with `copyInto`, and find the first matching slot. The list has 27 slots
   (`ShulkerBoxBlockEntity.CONTAINER_SIZE`), or more when a command made a larger box: a
   shorter list would lose the rest when the box is written back. For the same reason a box
   is skipped when a stack in it can't be read (A13).
5. Plan, then apply: take the stack from that box slot, place the displaced
   item (4.6), write the box back with `box.set(DataComponents.CONTAINER,
   ItemContainerContents.fromItems(list))`, put W in targetSlot, and `setSelectedSlot(targetSlot)`.
   If the player was using an item, call `stopUsingItem()` (as `handleSetCarriedItem` does).
   Then send `ClientboundSetHeldSlotPacket` and run `inventoryMenu.broadcastChanges()`.
6. Reply `pull_result`.

Client side: one request in flight at a time. The next one waits for the result or a
2 second timeout. It asks only when it sees the item in one of its own boxes, so other
picks send nothing. No local prediction; the inventory sync shows the result. The pointer
advances on OK when T came from 4.2 (b)/(c).

**A client without the mod** sends vanilla's Pick Block packet, and the server pulls for it. The
hook is at the start of `ServerGamePacketListenerImpl.tryPickItem`, where vanilla has checked the
reach and worked out W. Steps 1 and 3-5 are the same. The target slot is the one vanilla would
use, `Inventory.getSuitableHotbarSlot()`. When nothing is pulled, vanilla goes on as if the hook
weren't there. A client that has the mod (it can receive `hello`) is left out: it asks with `pull`,
so its locks and pick slots decide, and it sends vanilla's packet only for the normal game.

### 6.3 Opt-in and permission

This is about the pull. For opening boxes, see 6.4 and `allowOpen`.

- Server: installing the jar enables it; `allowPull` in the server config can turn it off.
  With `requirePermission: true`, the node `everything-in-its-place:pull` is checked through Fabric API's
  own `fabric-permission-api-v1` (`Entity` implements `PermissionContextOwner`, so
  `player.checkPermission(id, default)` works). When no permission mod answers, operators
  have it (level 2, game masters) and nobody else.
- The config is `config/everything-in-its-place-server.json`, read when the game starts. A file
  that can't be read switches pull and open off, with a warning in the log, and is left as it is.
- Player: the profile's *Shulker pull* setting. The Behaviour tab shows the server's state:
  supported, disabled by the server, no permission, turned off by the player, another version, or not installed.
- The server part adds no registries, game rules, required channels or mod-protocol
  entries. Players without the mod can still join a server that has it.

### 6.4 Opening a carried box (feature 7)

With `allowOpen`, a right-click on a shulker box in the player's own inventory opens it in
vanilla's shulker box screen. The client needs nothing: a right-click is vanilla's click packet.

- The hook is in `ServerGamePacketListenerImpl.handleContainerClick`, after vanilla's own checks of
  the click. It opens when the click is a plain right-click with an empty cursor, on a slot of the
  player's inventory (hotbar and off hand included) in the inventory screen, in survival or
  adventure. Any other click is vanilla's. With the mod on the client, a hard lock stops the
  click, so a box in a hard-locked slot doesn't open.
- Only boxes that can be written back whole: one box in the slot, no lock, no loot still to be
  rolled, at most 27 slots, and every stack readable. Otherwise the click is vanilla's.
- Before the click the client has already shown the box on its cursor, so the server resends the
  inventory first.
- **The box item is the only place the contents are kept.** Every change is written into its
  `CONTAINER` component at once. Saving, dying, leaving and a server stop need nothing more.
- **The open box can't be moved.** Its slot takes no click, and a number key or F that names it
  does nothing. If something else moves, removes or changes it (a command, another mod), the menu is no
  longer valid: vanilla refuses further clicks and closes it on the next tick, and nothing more is
  written.
- What vanilla refuses in a shulker box is refused: the menu is vanilla's `ShulkerBoxMenu`.
- **Dying or leaving** closes the box first, while the player still has an inventory, so the item
  on the cursor goes back there. Vanilla closes a menu only after the drops or the save.
- Nobody else notices: no sound, no game event (sculk) and no angry piglins, unlike a placed box.

### 6.5 Each player's own switches

`/eiip pull on|off` and `/eiip open on|off` turn either one off for the player who types it, and
`/eiip` shows both. Every player may use them, with or without the mod. Both start on, wherever
the server allows them. They can't turn on what the server doesn't allow. An off is saved with
the player (a Fabric data attachment), so it stays after leaving, dying and restarts. The answer goes
to that player only, never to other operators, and is in English, because a client without the mod
has no translations.

## 7. What cannot be prevented

- Server-side changes: death drops (unless keepInventory), `/clear`, `/item replace`,
  plugins or mods that move or delete items, inventory resyncs.
- Normal use: placing the last block, eating, throwing, tools breaking, Curse of Vanishing.
  Hard lock protects the stack's place in the slot. It does not protect the contents of a
  bundle or box sitting in that slot.
- Other client mods that build container-click packets themselves instead of going
  through `MultiPlayerGameMode` bypass the guard.
- Locks, filters and profiles exist only on this client. The server does not know about
  them, and on another PC or a client without the mod there are none.
- Server lag: a swap is applied by slot index. If the server's inventory differs at that
  moment, the server swaps what is really there (nothing is lost or duplicated) and resyncs.
- Server-side pick changes such as custom-block plugins and `PlayerPickItemEvents` are not
  visible to the client. The client may look for the wrong item (section 12). Survival
  picks bypass the server's pick handler entirely, so plugins that hook pick events never
  fire, unless *Let the server decide* sends the vanilla packet.
- With *Let the server decide*, vanilla picks the slot and may move a locked slot's item
  into the main inventory (4.1 step 4).
- In creative, a displaced item is overwritten when the inventory is full (same as vanilla).

## 8. Anti-dupe cases for carried shulker boxes

Invariant for every case: for each item type, the total count across the inventory,
every box's contents and dropped entities is the same before and after. Nothing is created
and nothing is lost. "GT" = Fabric GameTest on a real server (fabric-gametest-api-v1), run by `runGameTest`.

| # | Case | Expected | Test |
|---|---|---|---|
| A1 | Box moved to another slot before the request is handled | Server finds it in its new slot; one pull | GT |
| A2 | Box dropped (Q) before the request lands | NOT_FOUND; dropped box unchanged | GT |
| A3 | Box placed as a block before the request | NOT_FOUND; placed box unchanged | as A2: only the inventory is searched |
| A4 | Box inside a box (made by command) | Inner box never searched; picking a shulker box block → refused | GT |
| A5 | Stack of 2+ identical boxes (`max_stack_size` component) | Skipped (editing one component would change both) | GT |
| A6 | Box with unrolled loot (`CONTAINER_LOOT`) or `LOCK` | Skipped | GT |
| A7 | Another screen open, including a box opened "from hand" by another mod | SCREEN_OPEN | GT |
| A8 | Item on the cursor | SCREEN_OPEN | GT |
| A9 | Two requests in one tick | First OK; second RATE_LIMITED, or IN_INVENTORY if cooldown is 0 | GT |
| A10 | Server lag: 10 requests queued | Each one checked when handled; one pull total | as A9 |
| A11 | The source box is in the target slot | That box skipped | GT |
| A12 | Target full, inventory full, displaced item is a shulker box | NO_ROOM, nothing changes | GT |
| A13 | Box holds a stack larger than allowed (edited), which vanilla reads as empty | That box skipped: writing it back would delete the stack | GT |
| A14 | Dead, dying, spectator or creative player | Refused | GT |
| A15 | Disconnect right after sending | No change, or one complete pull; never half | by design: one step on the server thread (6.2) |
| A16 | Position out of range or unloaded; entity gone | Refused (same checks as vanilla) | GT |
| A17 | Forged targetSlot (-1, 9, 40), garbage kind | BAD_REQUEST | GT |
| A18 | Pull disabled, no permission, no handshake | DISABLED / NO_PERMISSION; no change | GT |
| A19 | Client sends pull while a vanilla container click is in flight | Server applies both in order; full resync on state-id mismatch; invariant holds | real client (check 10) |
| A20 | Items moved in and out of an open box, by click and shift-click | In the box item after every click; the same after closing and opening again | GT |
| A21 | Every kind of click on the open box, and number keys and F naming it, in the main inventory, hotbar and off hand | The box stays, the menu stays open | GT |
| A22 | A shulker box shift-clicked into the open box | Refused | GT |
| A23 | The open box taken away by something else | Nothing comes out or goes in; closed a tick later | GT |
| A24 | Dying with a box open and an item on the cursor | Everything drops, once | GT |
| A25 | Leaving with a box open and an item on the cursor | Everything is there after joining again | GT |
| A26 | `allowOpen` off, turned off by the player, left-click, item on the cursor, lock, unrolled loot | Vanilla's click | GT |
| A27 | Pick Block without the mod: allowed, turned off by either, already in the inventory, not carried | One stack in vanilla's slot, or vanilla's pick | GT |

## 9. Settings and defaults

**Per profile:**

| Setting | Values | Default |
|---|---|---|
| Mod enabled | on/off | on |
| Slot roles (1-9) | Pick / Free / Soft lock / Hard lock, any slot | 1-3 Soft lock, 4-7 Pick, 8-9 Free |
| Slot filters (1-9) | list of item ids / `#tags` per slot | none |
| Pick order | any order of the Pick slots | 4, 5, 6, 7 |
| Fill empty pick slots first | on/off | on |
| Reuse a slot already holding the block | Whole hotbar / Pick slots only | Whole hotbar |
| Creative behaviour | Mod rules / Vanilla | Mod rules |
| Shulker pull (when the server allows) | on/off | on (one stack) |
| Let the server decide when nothing is found | on/off | off |

**Global:**

| Setting | Values | Default |
|---|---|---|
| Switch profile on join | on/off | on |
| On a new server | Default profile / Last used profile | Default profile |
| Default profile | any profile | the first one, "Default" |
| Show markers (all of them) | on/off | on |
| Markers on HUD hotbar / in screens | on/off each | on / on |
| Marker styles: icon, frame, underline, tint | on/off each | on, off, on, off |
| Colours: Pick, Filter, Soft, Hard | hex colour | `#55FF55`, `#55AAFF`, `#FFAA00`, `#FF5555` |
| Marker opacity / tint opacity | 10-100 % | 100 % / 35 % |
| Keys: mod on/off, soft lock, hard lock, next profile, show or hide the markers, open settings | any key (vanilla Controls) | unbound |

Server config: `allowPull` (true), `allowOpen` (false), `requirePermission` (false), `cooldownTicks` (4).
`requirePermission` and `cooldownTicks` are about the pull only.

## 10. Settings screen layout

```
                       Everything In Its Place
  [<]      Mining      [>]                          [Mod: ON]
  [ Slots ] [ Behaviour ] [ Profiles ] [ Display ]
  -- Slots -------------------------------------------------------
  Hotbar   1    2    3    4    5    6    7    8    9   <- with the items
  Role   [Soft][Soft][Soft][Pick][Pick][Pick][Pick][Free][Free]
  Filter [ - ][ - ][ - ][ - ][ - ][ - ][ 3 ][ - ][ - ]
  Pick order   [4] [5] [6]                              [<] [>]
  -- Behaviour ---------------------------------------------------
  Fill empty Pick slots first: ON
  Select a block already in: Whole hotbar
  Creative mode: Mod rules
  Pull from shulker boxes: ON
  Let the server decide: OFF
  Shulker pull: this server doesn't have it
  -- Profiles ----------------------------------------------------
  [ New ] [ Duplicate ] [ Rename ] [ Delete ]
  [ Make this the default ]          [ Switch on join: ON ]
  [ On a new server: Default profile ]
  Remembered servers
    Singleplayer                      [ Building ] [Forget]
    play.example.net                  [ Mining   ] [Forget]
  -- Display -----------------------------------------------------
  [ Show markers: ON ] [ On the hotbar: ON ] [ In inventories: ON ]
  [ Icon: ON ]     [ Frame: OFF ]    [ Underline: ON ]
  [ Tint: OFF ]    [ Tint: 35% ]     [ Markers: 100% ]
  Pick            Filter          Soft lock       Hard lock
  [#] [#55FF55]   [#] [#55AAFF]   [#] [#FFAA00]   [#] [#FF5555]
  Preview   [ ][ ][ ][ ][ ][ ][ ]
  ----------------------------------------------------------------
  [Key bindings...]      [Reset this tab]      [Done]

                       Filter of slot 7        (its own screen)
      Only matching items are put here, and they replace what is there...
  [ Item id or #tag ........................... ] [ Add ]
    #minecraft:stairs                              [Remove]
    minecraft:ladder                               [Remove]
    #mymod:frames (unknown here)                   [Remove]
  [Add held item]            [Clear]             [Done]
```

- One tab shows at a time; the mock lists all four. Slots and Behaviour edit the profile
  shown at the top, and its arrows switch the active profile.
- Everything fits 320 by 240, the smallest size Minecraft lays screens out for. That is why
  a filter has its own screen: a long one needs a list that scrolls.
- Clicking a role button cycles it: Pick → Free → Soft → Hard → Pick. Hover text explains
  each role. Making a slot Pick adds it to the end of the pick order. Slots with a filter are
  not in the order row, since they take no turns.
- The filter screen's text says what the role + filter mean (4.3 table). While something is
  typed, its list shows matching ids, or tags after a `#`, each with *Add*. Enter adds exactly
  what was typed, known here or not.
- *Add held item* adds the id of the main-hand item.
- *Reset this tab* asks to confirm.
- The Profiles tab works on the profile shown at the top. *New* and *Duplicate* switch to the
  new profile. *New* and *Rename* open a small name box, which refuses a name that is taken.
  *Delete* asks to confirm, and says how many remembered servers use the profile.
- Clicking a remembered server's profile gives it the next one: at once for the server the
  player is on, at the next join for the others.
- The Display preview shows one slot of each kind (soft, hard, Pick, filter, filter with each
  lock, Free), so every setting shows there whatever the player's own slots are. The small
  square before a colour steps through eight presets.
- *Reset this tab* on Profiles resets only the two join rules. It deletes nothing.
- *Key bindings...* opens the vanilla controls screen.
- The screen opens from the *Open settings* key, and from Mod Menu. Mod Menu (22.0.0-rc.3 for
  26.4) is optional: the mod compiles against its two API interfaces and runs without it.
- Every change is saved at once; one made by dragging a slider, when the mouse is released.

## 11. Config files

- Client: one file, `config/everything-in-its-place.json`, via `FabricLoader.getInstance().getConfigDir()`,
  written with Gson (bundled with the game). It is written to a temp file and moved into
  place. Slot numbers in the file are 1-9 so people can read them.
  - Why one file and not a folder: profiles, the server map and the default profile are
    saved together in one write, so the map can never point at a profile file that is
    missing. The file stays small. Migration is one step.
  - Sharing a single profile (export/import) was not asked for and is not included.
  ```json
  { "configVersion": 2,
    "display": { "markers": true, "hud": true, "screens": true, "icon": true, "frame": false,
                 "underline": true, "tint": false, "markerOpacity": 100, "tintOpacity": 35,
                 "colors": { "PICK": "#55FF55", "FILTER": "#55AAFF",
                             "SOFT": "#FFAA00", "HARD": "#FF5555" } },
    "profileSettings": { "autoSwitch": true, "onNewServer": "DEFAULT_PROFILE",
                         "defaultProfile": "p1", "lastUsed": "p2",
                         "servers": { "singleplayer": "p1", "play.example.net": "p2" } },
    "profiles": [
      { "id": "p1", "name": "Default", "enabled": true,
        "roles": ["SOFT","SOFT","SOFT","PICK","PICK","PICK","PICK","FREE","FREE"],
        "filters": {}, "pickOrder": [4,5,6,7], "fillEmptyFirst": true,
        "reuse": "WHOLE_HOTBAR", "creative": "MOD_RULES", "shulkerPull": true,
        "serverDecides": false },
      { "id": "p2", "name": "Mining", "enabled": true,
        "roles": ["SOFT","HARD","SOFT","PICK","PICK","PICK","FREE","FREE","FREE"],
        "filters": { "7": ["#minecraft:stairs"] }, "pickOrder": [4,5,6], "...": "..." } ] }
  ```
- **Load rules**:
  - Unknown keys are ignored. A bad value falls back to the default with a log line.
  - If the file cannot be parsed, it is kept as `everything-in-its-place.json.bak` and defaults are used.
  - `pickOrder` is cleaned on load: non-Pick slots and duplicates are dropped, and Pick
    slots missing from it are appended.
  - Filter entries that `Identifier.tryParse` rejects are dropped with a log line.
  - Duplicate profile names get " (2)" appended. A server or default pointing at a missing
    profile id is removed or reset.
- **Migration from v1** (`configVersion` 1, the single-config format):
  - The v1 loadout keys become profile `p1` "Default", and v1 `lockMarkers` becomes the
    HUD and screens switches. Everything else takes its default, and the server map starts
    empty.
  - The old file is kept as `everything-in-its-place.json.v1.bak`.
  - Version 1 was never released, so a v1 file can only come from a pre-release build, but the step
    is cheap and tested.
- **A newer `configVersion`** than the mod knows (after a downgrade): the file is not
  overwritten; the mod runs on defaults in memory and logs a warning. The settings screen
  shows a line at its top, "This config is from a newer version of the mod; changes made now
  won't be saved", so nobody spends time setting up profiles that vanish at quit.
- Key bindings live in vanilla `options.txt`, as for every key mapping.
- Server: `config/everything-in-its-place-server.json` with the four server keys.

## 12. Compatibility

- **Other pick-block mods** (mods that change pick behaviour or add their own pick logic):
  only one mod should own pick block. Ours injects at HEAD of the two `handlePickItem*`
  methods. If another mod cancels earlier, ours never runs. The README will say so.
- **Inventory mods** (sorters, Mouse Tweaks-style drags, "locked slot" features of their
  own): clicks that go through `handleContainerInput` respect the hard lock; a sorter may
  then report that it could not finish. Two lock systems at once will confuse users. The
  README will advise using one.
- **How the swap is sent**: vanilla's Pick Block also moves an item from the inventory to the
  hotbar with no screen open, but the server picks the slot. The mod sends an inventory swap
  instead, because that is how it chooses the slot.
- **Custom-block plugins / server pick overrides**: the client works out the vanilla item
  (e.g. a note block), not the server's custom one. Pick then selects or moves the vanilla
  item, or does nothing. *Let the server decide* (per profile, off by default) handles the
  "does nothing" case by sending the vanilla packet after selecting T. Vanilla may then swap
  a locked slot's item into the main inventory (the item is moved, never deleted). It
  sends only what vanilla sends.
- **Tags**: filters use the tags the server sends, so a server that changes
  `#minecraft:stairs` in a datapack changes what the filter matches there.
- **HUD mods** that move or restyle the hotbar: markers are drawn at vanilla positions and
  will be misplaced. Turn *Markers on HUD hotbar* off there. Screen markers use real slot
  positions and are not affected.
- **Singleplayer** works, shulker pull included: the integrated server runs the server
  part from the same jar. Older servers reached through protocol translators are out of scope.

## 13. Test plan

**Unit tests (plain Java, no game classes).** Put the rules in a `rules` package with no
Minecraft imports. Items are compared through a small `ItemKey` interface (id plus tag set),
so tests use strings.
- `PickPlanner`: every branch of 4.1 for survival and creative and both reuse modes, with
  no Pick slots, all Pick slots full, W in a locked slot, W in the hotbar and main
  inventory at once, and *Let the server decide* on and off (sends only when T exists).
- `TargetChooser` (4.2): (a) beats (b) beats (c). The full role + filter table from 4.3
  (Pick, Free, Soft, Hard × slot empty or full × W matching or not). With several matching
  filter slots: id beats tag, then empty beats full, then the lowest number. (a) leaves the
  pointer alone. *Fill empty first* off skips (b).
- `RoundRobin`: pointer moves, wrap, order edits and profile switches reset it, a removed
  slot is skipped.
- `FilterMatcher`: id, tag, OR of entries, an unknown id or tag matches nothing, components
  are ignored, and a reload with a changed tag set changes the result.
- `ClickGuard`: a table of (input, slot role, button, cursor-matches-locked) → allow/block,
  covering every row of 5.3.
- `ServerKey`: case, spaces, trailing dot, `:25565` removed, other ports kept, IPv6 in
  brackets, `singleplayer`, `lan:<host>` without the port.
- `ProfileStore`: create, duplicate, rename (mapping follows), delete (mappings removed,
  default moves, the last profile is protected), and the unique-name rule. Join on a known
  key, on an unknown key under both new-server rules, and with auto-switch off.
- `ConfigCodec`: defaults, v2 round trip, overlapping roles (lock wins), bad numbers,
  missing keys, unknown keys, a broken file → `.bak`, v1 → v2 migration, a newer version
  left untouched.
- `BoxPullPlanner`: rows A4-A6, A11-A13, A17, plus the count invariant.

**GameTests (fabric-gametest-api-v1, real server, no client).** Every GT row in section 8,
with a test player: the pull's payload handler is called directly, and a player without the mod sends
vanilla's packets.

**Real-client checks (both 26.4 and 26.4.1 clients).** Most are automated in `src/gametest` with
fabric-client-gametest-api-v1 (`runClientGameTest`); the rest are done by hand. Run against a Fabric server
without the server part, the same with it, one with `allowPull: false`, and one with the
permission denied. For 17, add a test-only server mod that overrides pick results through
`PlayerPickItemEvents`.
1. The basic case: tools in 1-3, mining with 2, pick stone that is in the main
   inventory → stone in 4, selector on 4, the pickaxe still in 2.
2. Pick four different blocks → they fill 4, 5, 6, 7, then the fifth replaces 4.
3. Pick a block already in 6 → selector goes to 6; nothing moves.
4. Q, Ctrl+Q and F on a hard-locked slot do nothing; on a soft-locked slot they work as vanilla.
5. In the inventory and in a chest: click, shift-click, number keys, F and double-click
   collect on a hard-locked slot are all blocked; the item stays.
6. Creative: pick a block not in the inventory → lands in a pick slot. Ctrl+pick a chest
   with items → lands in the target slot with its data.
7. Shulker pull: block only in a carried box → pulled into the target slot, the box count
   drops by that amount, and a relog shows the same state.
8. Same as 7 with the server part absent: nothing happens, and no unknown-payload errors
   appear in either log.
9. A vanilla client (no mod) joins the server that has the server part.
10. Fast repeated picks for 30 s while moving: no desync left after a relog.
11. Filter: slot 7 Free + `#minecraft:stairs`. Oak, then birch stairs from the main inventory
    → slot 7 each time, also when 7 holds a sword. Stone never goes to 7, as Free or as Pick.
12. Filter on a hard-locked slot: when empty, a matching pick fills it and Q is then
    blocked. When it holds something else, the pick goes to 4-6.
13. Priority: with 5 empty and the pointer on 4, a non-matching block → 5. With no empty
    slot → 4. A matching block → its filter slot.
14. Profiles: server A → "Mining", server B → "Building", singleplayer → "Default". Rejoin
    each and check that the right profile is applied. A new server gets the default
    profile, or under the other rule the last used one.
15. *Next profile* key: switches, shows the name once, and the server keeps the new profile
    after a rejoin. Delete a mapped profile → that server falls back to the rule.
16. Markers: each style, colour and opacity, on the HUD and in the inventory, a chest and
    the creative screen. Check GUI scales 1-4 and a window resize, and F1 hides them. *Show markers* and its key hide them all.
17. *Let the server decide*: with a pick override active, a pick with nothing found lands
    in T when T is empty. With it off, nothing happens.

## 14. Build and modules: one mod, split entrypoints

**One jar**, `"environment": "*"`, built with Loom's split source sets (`src/main` common
and server, `src/client` client only), so common code cannot reference client classes.
- `main` entrypoint: payload registration, server receiver, join hello, server config.
- `client` entrypoint: key bindings, config and profiles, screen, HUD/screen markers,
  `hello` / `pull_result` receivers.
- Mixins: a client-only config (`"environment": "client"`), and a common one for what a client
  without the mod sends: `ServerGamePacketListenerImpl` (clicks and picks, 6.2 and 6.4) and
  `ServerPlayer` (closing a box before dying or leaving).
- Depends on: `minecraft` `~26.4` (26.4 and 26.4.1), `fabricloader >=0.20.0`, `fabric-api`
  (build against 0.169.5+26.4.1, test on 0.169.x for 26.4). Java version and Loom plugin as
  generated by the Fabric template for 26.4.1.

Why one jar rather than a client mod plus a server mod: the payload ids and codecs are
defined once and cannot drift between two releases. Singleplayer gets the pull for free.
There is one version, one listing and one file for both players and server owners.
Nothing is required on the other side: a client without the mod still joins, and the
client works on servers without it. The only cost is that client classes also ship in
the server jar, where they are never loaded.

## 15. Build items

All of them are done.

| # | Item | Done when |
|---|---|---|
| B1 | Project skeleton (Loom, split source sets, fabric.mod.json, empty entrypoints) | Jar builds; loads on a 26.4.1 client and on a dedicated server with no errors |
| B2 | `rules` package: `PickPlanner`, `TargetChooser`, `RoundRobin`, `FilterMatcher`, `ClickGuard` + unit tests | All 4.1-4.3 and 5.3 cases pass in plain JUnit |
| B3 | Config v2: global, profiles, server map, validation, v1 migration; `ProfileStore`, `ServerKey` + tests | Every `ConfigCodec`, `ProfileStore`, `ServerKey` case in section 13 passes |
| B4 | Pick hooks + survival executor (select, SWAP click, carried-slot invoker) | Real-client checks 1-3 pass |
| B5 | Creative path incl. Ctrl+pick via emptied target | Real-client check 6 passes |
| B6 | Hard lock in the world: `dropItem`, offhand `send` wrap | Real-client check 4 passes |
| B7 | Hard lock in screens: `handleContainerInput` guard, creative screen | Real-client check 5 passes; creative coverage noted |
| B8 | Filters live: filter targets in the executor, current tags at every pick (5.4) | Real-client checks 11-13 pass |
| B9 | *Let the server decide* | Check 17 passes |
| B10 | Profiles at run time: server key on join, new-server rule, remember on switch, pointer reset | Real-client check 14 passes |
| B11 | Key bindings (soft, hard, next profile) + action-bar lines | Real-client check 15 passes; toggles save |
| B12 | Settings screen and its *Open settings* key: Slots tab (roles, filter editor with suggestions, pick order) + Behaviour tab | Every per-profile setting can be changed and saved; the server status line is correct |
| B13 | Settings screen: Profiles tab (picker, new/duplicate/rename/delete/default, remembered servers) | All profile operations work from the screen and survive a restart |
| B14 | Settings screen: Display tab with preview + Mod Menu entry | Every display setting changes the preview and the HUD at once |
| B15 | Markers on the HUD hotbar, by wrapping the hotbar element (replaceElement) | Real-client check 16 passes on the HUD; F1 and a hidden hotbar hide them |
| B16 | Markers in container screens, with a mixin in `SlotWidget` | Real-client check 16 passes in screens |
| B17 | Payloads + hello handshake (common) | Client shows "supported" or "not installed" correctly; real-client check 9 passes |
| B18 | Server handler, server config, permission | All GT rows pass |
| B19 | Client pull path (one in flight, timeout, result handling, filter targets) | Real-client checks 7, 8, 10 pass |
| B20 | README: features, limits (section 7), compatibility (section 12) | Text contains no server names or links |
| B21 | Final pass on both 26.4 and 26.4.1 | Full manual list passes on both |
| B22 | Opening a carried box (6.4), pull without the mod (6.2), each player's switches (6.5) | Rows A20-A27 pass |
| B23 | *Show markers* and its key | Real-client check 16 passes |

## 16. Not confirmed

- Whether `ClientPlayNetworking.canSend` is already true at play join. Not relied on; `hello` is the signal.
- Whether the client's `getPickResult()` / `getCloneItemStack` give the same item as the
  server for every entity and block. They do for vanilla code; plugins can differ.
- Joining a real Realm. The `realms:` key comes from reading the code (4.7).
