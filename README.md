# Mine

A small, single-file voxel sandbox game in pure Java (Swing + a software raycaster). No
dependencies, no assets — every texture and icon is generated in code at startup, and every mob is built from
simple 3D boxes.

The world is a 256 x 256 x 40 block island with hills, lakes and a sea, random lava pools, trees,
and giant bone rib-cages and arches scattered across the land. It is populated by pigs, cows, sheep, chickens, horses, wolves (in packs), cats, polar bears, pandas and five kinds of fish.

> **Not affiliated with Mojang Studios or Microsoft.** Mine is an original voxel game inspired
> by the genre. It contains no code, textures, models, sounds or trademarks from any other game. Wolves hunt sheep
and cats hunt pigs. There are plenty of polar bears and a few always start within sight of your
spawn point, so you can actually meet one.

## Requirements

- Java 8 or newer (JDK to compile, JRE to play)
- A desktop environment — the game draws to a window, so it needs a display

## Build and run

```sh
javac -d build Mine.java
java -cp build Mine
```

## Controls

| Input | Action |
| --- | --- |
| `W` `A` `S` `D` | walk |
| `Space` | jump / swim up |
| `Q` / `R` | turn left / right (keyboard alternative to the mouse) |
| Mouse | look around — move right to look right (click once to capture the mouse, `Esc` releases it) |
| Left mouse | mine the block you are aiming at, or attack a mob |
| Right mouse | place a block, eat, tame, ride, or sit a tamed animal |
| `Shift` + right mouse | make a tamed rideable animal sit / follow |
| `1` – `9` | select hotbar slot |
| `E` | inventory and crafting |
| `G` | drop one of the selected item |
| `[` `]` | change field of view |
| `Esc` | close the inventory / release the mouse |

## Mobs

Every animal is a small 3D model built from boxes (body, head, muzzle, eyes, nose, ears, tail and
four legs with a walking swing), so it has real depth, turns smoothly to face the way it is walking,
and its legs move as it goes. Cows and horses are noticeably the big animals of the world. Every animal also gets one of five random colour patterns (plain, spots,
stripes, pale belly, dark face), so a herd is never made of identical copies. When you hit one its
whole body glows red for about a second.

| Animal | Temperament | Drops | Notes |
| --- | --- | --- | --- |
| Pig | passive, runs away | raw porkchop | rideable with a plain right click (slow) |
| Cow | passive, runs away | raw beef + leather | |
| Sheep | passive, runs away | raw mutton + wool | |
| Chicken | passive, runs away | raw chicken | |
| Horse | passive, runs away | raw horse meat + leather | tame with a **carrot**, then ride — much faster than a pig |
| Wolf (dog) | fights back when hurt, hunts sheep | bone | tame with a **bone** (or a bone block); **spawns in packs** |
| Cat | fights back when hurt, hunts pigs and chickens | bone | tame with any of the **five fish**; **spawns alone** |
| Panda | fights back when hurt | bone | |
| Polar bear | fights back when hurt | raw horse meat + leather | tame with a **snowball**; hardest hitting animal (6 damage); prefers snow, and several start near spawn |
| Fish (cod, salmon, tuna, clownfish, pufferfish) | swims in water | its own fish | five species, five colours |

- **Rivalries:** a wolf or dog hunts any wild sheep it sees, and a cat hunts any wild pig or
  chicken. Tamed or wild hunters do this, but a tamed pet leaves your own tamed animals alone.
- **Tamed animals** follow you unless you make them sit. Cats, dogs, pandas and other
  non-rideable animals sit with a plain right click; horses, pigs and polar bears are mounted
  with a right click, so they sit with `Shift` + right click.
- **Only cats, dogs, pandas and polar bears fight.** They never turn on you, even if you hit
  them, and never run away either: instead they fight back against any untamed animal that hurts
  them and attack any mob that hurts you. Tamed pets never fight your other tamed animals, and a
  tamed dog or cat only hunts wild sheep, pigs or chickens.
- **Sheep, cows, horses, pigs and chickens are passive.** Even tamed they never fight back, they
  only follow you (or sit) and run from danger when wild. Hit one and it turns and bolts; hit a
  wolf, cat, panda or polar bear and it turns and fights instead.
- **Riding:** right-click a pig to hop on; tame a horse with a carrot or a polar bear with a
  snowball first. Speed: pig 5, polar bear 7, horse 10.5 blocks per second (walking is 5.2).
  Right-click while riding to get off.

## World and items

- **World** — hills, sand shores, snow peaks, lakes and a sea, caves of stone and ore, trees,
  and 40 random bone structures (rib cages with skulls and bone arches). Glowrock lights up
  caves with a flood-filled light level.
- **Mining** — each block has a hardness and a preferred tool. Ore drops need a good enough
  pickaxe (stone/coal: any pickaxe, iron/gold: iron or better, diamond/obsidian: diamond).
  Snow blocks break into snowballs; four snowballs craft a snow block again.
- **Crafting** — planks, sticks, bricks, stone, glass, glowrock, iron and diamond tools, four
  swords (wood, stone, iron, diamond), and snow blocks. Open `E` and click a recipe.
- **Swords** — a sword is just a strong weapon: hold it and left-click a mob. Damage goes from
  4 (wood) to 8 (diamond); bare hands, picks and shovels do less.
- **Survival** — hotbar with stack counts, dropping and picking items up, food that restores
  hunger and health, hearts and hunger bar, fall damage, swimming. You respawn at the spawn
  point with full health when you die. Swimming up works: hold `Space` and push against the
  bank and you haul yourself out of water or lava instead of being stuck in it.
- **Drowning** — hold your breath for about five seconds under water (a row of air bubbles
  appears above the hearts once you go under). When they run out you take 1 damage every
  0.64 s until you surface; coming up refills them instantly.
- **Lava** — up to ten random lava pools sit on dry land, each with an obsidian rim, and lava glows
  like glowrock. It cannot be mined. Walk or jump in and you catch fire for a random 3–6
  seconds: you take 2 damage every 0.48 s, sink slowly, and the screen gets a flickering red
  tint that flashes harder on every hit. Jumping into water puts the fire out at once, and
  animals that wander into a pool die. Lava is thick but not a trap: hold `Space` and swim at
  the rim to climb out.
- **Sound** — every animal makes a noise of its own, generated in code as a raw waveform (there
  are no sound files): cats meow, wolves and dogs bark, polar bears roar, horses neigh, cows moo,
  sheep baa, pigs oink, chickens cluck and pandas huff. Nearby animals call out now and then,
  cry when you hit them, and speak when tamed; the player grunts when hurt. Volume falls off
  with distance, and if the machine has no sound card the game simply stays silent.

## Project layout

| File | Purpose |
| --- | --- |
| `Mine.java` | the whole game in one class: `main` opens the window, and the class holds world generation, textures, 3D mob models, physics, renderer and HUD |

The software renderer draws a 384 x 200 raycast image and scales it up to the 960 x 500 window,
with a per-pixel depth buffer so the shaded 3D mob models and dropped items are hidden behind
terrain (and behind each other's near faces).

## License

MIT — see [`LICENSE`](LICENSE). Copyright (c) 2026 Yug Mundhra2012.

Mine is an original game. It is not affiliated with Mojang Studios or Microsoft, and it uses no
code, assets, textures, sounds or trademarks from Minecraft or any other game.

