# Cuppa Soup: Vortex

An offline Android sandbox about owning a time machine.

There is no story, nothing chasing you, and no ending. There is a blue box, a
console with a lever on it, 1,296 places, 2,586 points in time between the first
light of the universe and the end of it, and 119 kinds of room to get lost in.
You go and look at things.

The one thing that keeps score is the myth system, and you are the only cause of
it. Land somewhere with people in it and you are probably seen. Come back a
thousand years later and there is a story about a blue door. Come back ten
thousand years after that and there is a building in the middle of town, and it
is blue.

---

## Installing

The built APK is signed with the standard debug key, so it installs straight
onto a phone with no developer setup:

```
adb install app/build/outputs/apk/release/app-release.apk
```

Or copy the file to the phone and open it — you will need to allow installs from
your file manager once.

Landscape, Android 7.0 (API 24) and up. **No permissions are requested at all.**
No network, no accounts, no advertising, no analytics, nothing to sign in to.

## Building

```
./gradlew assembleRelease      # the installable APK
./gradlew testDebugUnitTest    # 29 tests, generation and rendering
```

Needs a JDK 17+ and the Android SDK (compileSdk 34, build-tools 34.0.0). Point
`local.properties` at your SDK, or set `ANDROID_HOME`.

## How it plays

**Getting off the ground.** You start in the console room. Walk to the central
column, press USE, pick a place and a time, and throw the dematerialisation
lever. If you cannot decide, switch on the randomiser — it is cheaper than
navigating and it is how most of the good places get found.

**Artron energy.** Every flight costs. Distance in space is cheap; distance in
time is not, so a hop of a hundred million years costs many times a hop of a
hundred. Refuel on a rift, salvage caches, or — if you are genuinely stranded —
jettison one of the ship's rooms for thrust. It does not come back.

**Events.** Every landing seeds one to four things that happen at a place and a
time while you are standing in it: a market opening, an eclipse, a launch, an
evacuation, a crack in the wall. Get to the marker while it is running and it
goes in the journal. Some are pinned to a date and always happen — Pompeii in
79, the Titanic in 1912, Tranquility Base in 1969. You cannot change those. You
were never able to. You can be there.

**Turning up at the wrong time on purpose.** Every place has a lifespan. Arrive
before it and you get bare ground; arrive after and you get whatever is left. A
city at its height, the same city four thousand years later, and the same site
before anyone got there are three completely different landings.

**The ship.** Walk out of the console room and keep going — a library, a
swimming pool, a cloister room, a wardrobe several storeys tall, a room that is
just hats. At the far end of every wing there is a grating in the floor; stand
on it and the ship gives you another wing. It is not going to run out.

## The myth system

This is the part the game is actually built around.

Each place keeps a record of when the ship was seen there. A legend's strength
grows with the number of sightings and, much more so, with how long the story
has had to travel — a decade does almost nothing, a millennium does a great
deal. The century you visit in decides what shape it takes: a god at tech level
1, a folk tale at 4, a newspaper curiosity at 6, and a catalogued anomaly with a
reference number at 9.

Twelve strands are possible, assigned per place at the first sighting and fixed
thereafter: sanctuary, warning, trickster, physician, judge, ancestor and
others. Which one you get is luck. What you do with it is not.

The Journal's MYTHS tab lists every place that remembers you, with the strand,
the strength and the year the story started.

## How it is built

One Activity, one `SurfaceView`, one render thread, no layout XML and no
dependencies beyond the Kotlin standard library. Non-modular by construction:
there are no dynamic feature modules and nothing is fetched at runtime.

**Nothing is an image file.** Every tile, wall, tree, person and police box is
drawn in code from the biome's palette the first time it is needed, then cached
as a bitmap. That is why a thousand worlds across a hundred thousand years fits
in under a megabyte, and why the same world generator produces a Victorian
street, a fungal forest and a station deck without anybody painting three
tilesets.

**Everything is deterministic.** Places, eras, terrain, crowds and ship interiors
all come from seeds, so the same coordinates always produce the same landing on
any device, forever. Saves store what you changed — where you are, what you
found, which places remember you — and regenerate the rest.

The camera is a fixed-pitch 2:1 isometric view with four rotations, drawn back
to front in view space so walls hide what is behind them.

```
core/     RNG, noise, name generation, save/load
world/    biomes, tile model, catalogue, eras, terrain and settlement
          generation, events, myth propagation
tardis/   ship state, exterior shells, desktop themes, interior generation
render/   isometric projection, procedural sprite factory, renderer
ui/       immediate-mode canvas UI, screens, hints and controls content
```

### Content

| | |
|---|---|
| Destinations | 1,296 (146 hand-written, the rest grown from seeds) |
| Era presets | 2,586 across 59 bands, plus direct entry of any year |
| Time span | 13.8 billion BC to 98 trillion AD |
| Room types | 119 |
| Exterior shells | 35 |
| Desktop themes | 20 |
| Biomes | 36 |
| Props | 86 |
| Event archetypes | 66 |
| Myth strands | 12 |

## On the size of it

The build budget allowed 20 GB. This is 817 KB, and that is a deliberate trade
rather than an oversight.

Procedural generation buys more variety than baked art could: a thousand worlds
drawn from 36 biome palettes look like a thousand worlds, whereas 20 GB of
hand-painted tiles would still be one tileset repeated everywhere. It also means
no download, no install wait, and instant loads.

If the space should actually be spent, the honest ways to do it are pre-rendered
sprite atlases at several zoom levels, recorded audio (there is none at
present), and baked higher-detail terrain. None of those are in here.

## Testing

29 JVM tests. Generation is plain Kotlin so it tests without an emulator; the
render path runs under Robolectric with native graphics and writes a screenshot
of every screen to `app/build/screenshots/`.

The tests exist to answer the only two questions that matter for a procedural
game — is there enough of it, and can you walk around in what comes out. They
flood-fill every landing to prove it is not a sealed pocket, check that every
actor spawned on ground it can stand on, and confirm the ship's rooms are
reachable from the console. They caught four real bugs during development,
including dense biomes exceeding the percolation threshold and boxing the player
into pockets of a few dozen tiles.

## Small print

An unofficial, non-commercial fan project made for one phone. It uses Doctor Who
names and lore throughout and is not for distribution. No copyrighted assets are
included — every graphic in it is generated by the code in this repository.

There is a Soup Kitchen aboard the ship, and a Soup Pool somewhere in the
corridors. Nobody is going to explain either of them.
