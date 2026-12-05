# THE PLAYGROUND

![The Playground](docs/cover.png)

*A deadly children's-games survival story for Minecraft (Fabric 1.21.1).*

> You're broke. A man in a grey suit on the subway platform offers you a game: red or black.
> You call the number on his card. A van picks you up at midnight. You wake up in a tracksuit
> with a number on it, in a room full of bunk beds and strangers.

Twelve games across three seasons, played in order, against NPC contestants who play to win.
Every scene opens with a cutscene: letterboxed camera moves, dialog, title cards.
Between games you vote to keep playing (O), to stop (X), or you stand up and **rebel**.

## How it plays

1. **Join a world.** A calling card is slipped into your pocket. **Use it.**
2. **The recruitment.** Red-or-black with the Gentleman on the subway platform, a phone call, the van, the gas.
3. **Season 1.** Wake in the dorm, hear the rules, then play the games in order. Your inventory is safely banked until you come home.
4. **Win Season 1**, and you're dumped on a street with a fortune and a car. **Drive it** (W/S throttle, A/D steer) back to the subway to find the man in the grey suit... and you get **dragged into Season 2**.
5. **Season 2** ends with the uprising. Vote **REBEL** at any vote and fight your way to the control room with a rifle.
6. **Season 3** and the finale in the sky.

Lose a game and you're eliminated: **retry that game** (progress is saved at the start of every game) or **leave the island**.

## The games

| # | Game | What happens |
|---|---|---|
| — | **Recruitment** | Red or black on the subway platform. Then the van. |
| 1 | **Red Light, Green Light** | Run while Miss Pip, a ten-block wind-up doll, sings. Freeze when her head snaps around. Nervous NPCs don't stop in time; nasty ones shove you as she turns. |
| — | **The Vote** | O, X, or REBEL. In Season 1, yours is the deciding vote. |
| 2 | **Honeycomb** | Pick a line before you know why. Then carve a shape out of candy with your mouse without cracking it. Lick it (L) if Grandma Sun told you how. |
| — | **Lights Out** | The first night. Viktor's gang attacks in the dark. Survive until the lights come on. |
| 3 | **Tug of War** | Ten against ten over a drop. Time your pulls (V). Grandma Sun's formation, and the three-steps-forward trick. |
| 4 | **Marbles** | Odd or even against your partner, who reads your habits and bluffs. Whoever loses doesn't leave the alley. |
| 5 | **Glass Stepping Stones** | Eighteen rows of identical glass panes over a void. Half of them shatter. Pick your vest number. |
| 6 | **The Final Court** | Rain, a sand court, and Viktor. Reach home or put him out of the lines. Then decide whether to finish it. |
| — | **Homecoming** | Drive across the city at night. The Gentleman is waiting. |
| 7 | **Red Light, Green Light (rematch)** | At dusk, with a faster, trickier song. |
| 8 | **Five-Legged Pentathlon** | Five of you tied at the ankle. Five playground games, one clock. |
| 9 | **Mingle** | The carousel turns, the music stops, a number is called. Get into a room with exactly that many people before the doors slam. |
| — | **Uprising** *(if you rebel)* | Rifles, corridors, waves of guards, and the Conductor at the end of it all. |
| 10 | **Hide and Seek** | Blue gets a key, red gets a knife. A maze of locked doors, and Jun is a seeker. |
| 11 | **Jump Rope** | Cross a broken bridge while two giant dolls swing a rope through it. |
| 12 | **The Sky Court** | Three towers above the clouds. Every round, someone must fall. |

## The cast

- **Tomas** (099): sat next to you in the van. Talks too much when he's scared.
- **Viktor** (007): ex-boxer. Will do anything.
- **Ruby** (333): card sharp. Smiles while she counts your marbles.
- **Grandma Sun** (120): knows every playground game. Shares her tricks if you're kind.
- **Dev** (271): engineer. Counts everything.
- **Sergeant Okafor** (404), **Mae** (222), **Lucky** (088): Season 2.
- **Jun** (600), **Iris** (017): Season 3.
- **Miss Pip**: the giant music-box doll. **The Conductor**: the host in the gold mask. **The Gentleman**: the recruiter.

## Guns

- **Guard Rifle**: full-auto, 30 rounds. Hold Use to fire.
- **Conductor's Pistol**: a gold revolver, 8 rounds.
- **R** or **Sneak + Use** reloads from Rifle Magazines / Pistol Rounds. Hitscan with tracers, muzzle flash, recoil and impact effects.

## Controls

| Key | Action |
|---|---|
| Use the card | Start or resume |
| Enter | Skip a cutscene |
| R | Reload |
| V | Pull (tug of war) |
| L | Lick the candy (honeycomb) |
| W/A/S/D | Drive the car |

## Commands

- `/playground start`: start or resume (same as using the card)
- `/playground leave`: go home (progress kept)
- `/playground reset`: forget your progress
- `/playground join <player>`: join a friend's run (co-op)
- `/playground where`: current step, contestants and prize
- `/playground goto <step>`, `/playground skip`: cheats, op only

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/) for Minecraft **1.21.1** and [Fabric API](https://modrinth.com/mod/fabric-api).
2. Drop `the-playground-1.0.0.jar` (from Releases) into your `mods` folder.

## Building

```sh
./gradlew build          # jar in build/libs/
./gradlew runClient      # play in a dev client
tools/smoke.sh           # headless test: runs every step of the story with no player
python3 tools/gen_textures.py && python3 tools/gen_models.py && python3 tools/gen_sounds.py   # regenerate assets
```

All art, models and sounds are generated by the scripts in `tools/`. Characters, music and designs are original.
