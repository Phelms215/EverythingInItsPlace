<picture>
  <source media="(prefers-color-scheme: dark)" srcset="branding/logo-dark.png">
  <img src="branding/logo-light.png" alt="Everything In Its Place" width="540">
</picture>

# Everything In Its Place

A Fabric mod for Minecraft 26.4 and 26.4.1 that keeps your hotbar in order when you use Pick Block.

- **Lock slots.** Pick Block never puts anything in place of a locked slot's item. A soft lock stops
  there. A hard lock also stops you from dropping, swapping or moving the item yourself.
- **Choose where picks go.** Pick slots take turns, in the order you set. Free slots are left alone.
- **Give a slot a filter**, such as `#minecraft:stairs` or `minecraft:torch`. Matching items always
  go to that slot.
- **Keep several profiles**, and have the right one switched on when you join a server.
- **Pull from shulker boxes.** If the picked block is only in a shulker box you carry, one stack of it
  comes out. This needs the mod on the server.
- **Open a shulker box in your inventory** with a right-click, like a chest. This needs the mod on
  the server too, and its owner has to turn it on.

You see each slot's role as a small marker on the hotbar and in inventory screens. One switch on the
Display tab, or a key, hides them all. The locks and everything else keep working.

## Installing

You need Fabric Loader 0.20 or newer, Fabric API and Java 25. Put the jar in the `mods` folder.
Everything except the shulker boxes works on any server, with nothing installed there. The shulker
boxes need the mod on the server, and work for players who don't have it.

Set your slots in the settings screen. Open it with a key you choose under Controls (the mod's keys
have none at first) or from Mod Menu. At first, slots 1-3 are soft locked, 4-7 are Pick slots
and 8-9 are free. Another key turns the whole mod off and on, for when you want the normal game.

### On a server

The same jar on a Fabric server adds the two shulker box features for **every player, with or without
the mod**. Pick Block pulls from a carried box, and, if you allow it, a right-click opens one. For a
player without the mod, the pulled stack goes to the slot the normal game would use. With the mod, the
player's own locks and Pick slots decide.

Each player can turn either one off for themselves. The choice is kept.

| Command | |
|---|---|
| `/eiip pull off` or `on` | Pick Block pulling from shulker boxes |
| `/eiip open off` or `on` | right-click opening shulker boxes |
| `/eiip` | shows both |

The server's settings are in `config/everything-in-its-place-server.json`, which is read when the
server starts:

| Key | Default | |
|---|---|---|
| `allowPull` | `true` | `false` switches pulling off for everyone |
| `allowOpen` | `false` | `true` lets players open a shulker box in their inventory with a right-click |
| `requirePermission` | `false` | `true` allows pulling only with the permission `everything-in-its-place:pull`, or for operators if no permission mod decides |
| `cooldownTicks` | `4` | how long a player waits between two pulls, in ticks |

## What it can't do

- Stop the server from changing your items: dying, `/clear`, and plugins or mods that move items.
- Keep an item you use up. Placing the last block, eating, throwing and breaking a tool empty a
  locked slot as usual. What is inside a locked bundle or box isn't protected either.
- Know about a server's custom blocks. The mod looks for the normal item. *Let the server decide*
  asks the server when you don't have that item, but the server may then use a locked slot. The
  item there moves to your inventory.
- Trigger server plugins that react to Pick Block, except through *Let the server decide*.
- Lock anything on another computer. Locks, filters and profiles are kept on yours.
- Keep the old item in creative when your inventory is full. It is overwritten, as in the normal game.
- Open a shulker box in a hard-locked slot, if you have the mod yourself: the lock stops the click.

## Other mods

- **Mods that change Pick Block:** use one of them, not two.
- **Inventory sorters and mods with their own slot locks:** a sorter can't move hard-locked items
  and may say it couldn't finish. Use one lock system. A mod that sends its own inventory clicks can
  still move a locked item.
- **Mods that move the hotbar:** the markers stay where the normal hotbar is. Switch the hotbar
  markers off on the Display tab. The ones in inventory screens stay right.

## Building

`cd mod && ./gradlew build` with Java 25. `runGameTest` tests the server part on a real server, and
`runClientGameTest` tests the mod in a real client. With `-Pgallery`, that one records the pictures
for the mod's page instead, into `build/run/clientGameTest/screenshots/gallery`. The design is in
[documentation/DESIGN.md](documentation/DESIGN.md).

## License

[MIT](LICENSE)
