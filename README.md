# SmoothLand (Forge 1.20.1) - version 0.1, not yet built or tested in game

## Get the jar from GitHub
Every upload runs "Build mod" under the Actions tab. When it is green, open the run and download `smoothland-jar`, then put the jar inside it in your `mods` folder.

## Build it on a PC
Install JDK 17 and Gradle 8.8, then run `gradle build` here. The jar appears in `build/libs`.

## What it does
- Slopes on grass, dirt, sand, stone, gravel, sandstone, clay and snow blocks
- Walking collision that follows the slopes, and a smoothed camera
- Green grass sides and a 2x2 stretched grass texture
- Other blocks stay vanilla

## Known limits
- Ramps and bevels, not rounded curves; steep or rough ground keeps half-block ledges
- Caves and overhangs are only partly smoothed
- Placed natural blocks get smoothed too (a lone block looks like a slab)
- Embeddium, Rubidium and OptiFine replace the renderer, so do not use them with it
- Performance has not been measured
