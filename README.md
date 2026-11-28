# Doomer-core

Doomer-core 1.0.19 for Minecraft Java 26.3

Install the same JAR on the client and server, with Java 25 and Fabric API for 26.3. Tested with Fabric Loader 0.19.5; Quilt Loader 0.30.2 was last tested with 1.0.2.

Craft a cigarette from one paper and one tobacco. Hold it in the offhand and flint and steel in the main hand, then press X. Beer is brewed from barley and water bottles without blaze powder; each batch burns one wooden log, wood, plank, stair or slab from the fuel slot. Tobacco grows on farmland from tobacco seeds (grass and chests). Use a green leaf on any wooden fence to hang it underneath; after a few minutes it dries and can be picked. Chests have a 20% chance of dried tobacco with paper. Beer bottles and water bottles stack to 64. Beer extends an active effect by five minutes; another cigarette adds five minutes. Barley seeds grow on farmland like wheat.

Rebind Light cigarette in Options > Controls > Key Binds > Doomer-core. Mod Menu's configuration button opens the same settings. To renew a burning cigarette, keep it in the offhand, carry another cigarette in the inventory, hold flint and steel and press the assigned key.

Removing the burning cigarette from the offhand or drinking milk immediately returns the player at their current coordinates, puts the cigarette out and clears all remaining effect time. Image and music fade smoothly. Put the cigarette back in the offhand to relight it: the new effect lasts only as long as the unsmoked part. Natural burnout preserves time previously added by beer or another cigarette.

The reflection is the same world seen differently: reality block for block, frozen over. Snow lies on it, lava is ice, so is water outside the Overworld and still water under the open sky; reality keeps its liquids. Creatures whose head is in water or lava that freezes stay in reality. At any spot only one side runs machines, fluids and growth (the reflection while a smoker is there and nobody is nearby in reality), and everything it does is repeated on the other; what players do is repeated from either side. Snow, and clearing it, stays local. Entities are never copied: creatures, villagers, items, vehicles and decorations near a smoker are moved across with their names, health, trades, homes and leads, stop attacking, and go back when no smoker is near them. Nothing spawns from the frozen biomes. The Ender Dragon and its fight do not cross. Reflection chunks from versions before 1.0.9 are rebuilt from reality when first loaded: creature copies in them are removed, and blocks that exist only there are replaced. In the reflection, snow also lies under tree crowns and is drawn beneath plants, and some flakes fall through the leaves. Transitions preserve the current coordinates, rotation, velocity and inventory. Session time pauses while logged out. The title screen has an independent five minute preview with menu smoke. While it burns, the title reads Doomer Edition, the splashes become red melancholic quotes and twenty rolling doomer panoramas take turns every 30 seconds. Recreate them with ./gradlew -Ppanorama runPanorama, then java tools/PanoramaStyle.java build/panorama/raw src/main/resources <dark-reference.png>.

Fences, gates, walls, bottom slabs and stairs, paths, bare farmland, composter rims, cacti and plants with a top (flowers, saplings, bushes, mushrooms, sugar cane, bamboo) carry snow caps that a shovel digs into snowballs. Plants, potted plants, fences, walls and gates stand in a snow layer of their own: aim low to dig only the snow, which gives a snowball by hand or with any tool; break what stands in it and the layer stays.

In the reflections, snow blocks, ice, packed ice and blue ice dig out whole by hand or with any tool. Anywhere, blue ice crafts back into 9 packed ice and packed ice into 9 ice. Snow golems follow a player who holds a carrot in either hand, and fight whatever hurts or targets that player. In the reflections snow golems never melt, whatever the biome.

In the reflections, /locate structure, /locate poi and /locate biome (and eyes of ender and treasure maps) find reality's structures, points of interest and biomes, which are at the same coordinates. A biome is found by its usual name or its doomercore:frozen/ name.

Nether portals, End portals and End gateways connect the three reflections using their normal travel rules. The Nether keeps its 8:1 coordinate scale and ceiling, with permanent underground snowfall, real cavern snow, frozen lava and improved visibility. The End has snow, actual ice patches and its own dragon fight. Whatever was built above the real Nether's build range in the reflection is retained.

The doomer soundtrack starts fading in only after the reflection has loaded. Portal travel preserves its playback. Expiry first returns the player to the current realm's normal counterpart, then fades the image and soundtrack out over ten seconds after that world has loaded.

Build with Java 25: ./gradlew build. Server checks: ./gradlew -Pchecks runServerChecks

The checks are in verification/, the panorama generator in panorama/ and the texture generators in tools/.

Snow rendering was checked with Iris and Complementary Unbound; other shader packs are untested.

## Music

The soundtrack was generated with Suno AI. Its 70 files are bundled unchanged as streamed Vorbis audio.

## Security

[security/](security/README.md) holds VirusTotal and Microsoft Defender reports for the released 1.0.19 jar, and shows how to rebuild that exact file from this source.

## License

All rights reserved, as declared in fabric.mod.json.
