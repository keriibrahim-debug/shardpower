# ShardPowers – Complete Edition (source project)

Target: Paper 1.21.11, Java 21.

## Included
- Nine custom shard items: BLUE, RED, YELLOW, GREEN, ORANGE, PURPLE, PINK, BROWN, BLACK.
- Sneak + right-click laser activation.
- Configurable 28-block range, 10 damage (5 hearts), 8-second cooldown.
- Beam particles, multi-target hit detection, and per-shard debuffs.
- Green shard passive: 15% chance to dodge, with a 5-second internal cooldown.
- Admin command: `/shard give <player> <type>`.

## Important implementation notes
This is a starter implementation, not a verified production release. The current Bukkit damage call does **not** guarantee armor bypass; the `laser.bypass-armor` setting is reserved for a Paper-specific damage-source implementation. The laser does pierce multiple targets. Effects named “vulnerability”, “healing block”, “cooling”, and “conduit disruption” are approximations using vanilla potion/effect mechanics, not custom status systems. The black shard currently applies a combined debuff set. The shard crafting recipe and full custom shard buffs still need to be added and tested.

## Build ZIP into JAR
1. Install a Java 21 JDK.
2. Extract this ZIP.
3. Open a terminal in the extracted `ShardPowers-Complete` folder.
4. Run `gradle build` (or `./gradlew build` if you add the Gradle wrapper).
5. Find the output in `build/libs/ShardPowers-Complete-1.0.0.jar`.
6. Back up your server, put the JAR in `plugins/`, then restart Paper.
7. Check the console for `ShardPowers enabled`.

If Gradle is not installed, install Gradle or generate a wrapper with `gradle wrapper` first.

## Commands
`/shard give <player> blue`
`/shard give <player> green`
Use the lowercase name of any shard.

## Before public use
Test on a copy of your server. Review damage balance, armor behavior, status effects, recipes, and Bedrock interaction. Do not install this source ZIP as a plugin: only the compiled JAR belongs in `plugins/`.
