# Testing in the game

The test driver (`neoforge-1.21.1/dev`) plays a small script in the test instance and takes pictures. It is only built
into `dist/test`, never into the jars in `dist`, so packs and servers never get it.

1. `./build.sh test`
2. `& tools\swap-when-closed.ps1 -Name 'Astral Test 1.21.1' -Jar 'test\asterian_astral-1.0.0-neoforge-1.21.1.jar'`
3. Write the script as `astral_test_new.txt` in the instance's `minecraft` folder, then rename it to `astral_test.txt`
   (renaming, so the game never reads a half-written file). It runs as soon as a world is open, and is deleted.

One command a line:

| Command | Does |
|---|---|
| `wait 40` | waits 40 ticks (2 seconds) |
| `close` | closes any open screen |
| `cam 0` / `1` / `2` | first person, third person from behind, from the front |
| `look 90 5` | turns to that yaw and pitch |
| `cmd time set noon` | runs a command |
| `key meditate` | presses a key by the end of its name (`flight`, `project`, `pocket`, `forward`...) |
| `hold forward 20` | holds a key for 20 ticks |
| `fly on` / `fly off` | telekinetic flight on or off, whichever way it was |
| `trace 200` | writes the flight pose of the next 200 ticks to `astral_trace.csv`: body turn, lean, bank, boost |
| `down forward` / `up forward` | keeps a key held until `up`, so several can be held at once |
| `turn 5 40` | turns the view by 5 degrees a tick for 40 ticks, while the script goes on |
| `defaults` | writes every astral key with its default to the log |
| `shifted project` | puts a key on Shift for this session |
| `pad on` / `pad off` | with Controlify and a controller plugged in: plays that controller; `pad axis left_stick_up 1`, `pad button south down`/`up`, `pad bind project left_paddle_1`, `pad say text` (speed, mode, screen to the log) |
| `wheel` / `wheel off` | keeps the power wheel open for a picture |
| `tk 32 0` | sends a power straight to the server (32 opens a rift) |
| `land text` | how many chunks beyond far rifts are held, the frame rate, and how clearly each gate near you shows its far side |
| `count x0 y0 z0 x1 y1 z1 name` | how many blocks stand in that box, which entities are about it, and the saved black hole block setting |
| `mouse dx dy` | puts the pointer that far from the middle of the screen (for the open wheel) |
| `pick` | lets go of the wheel over what the pointer is on |
| `focus` | fills your focus |
| `grim` / `grim off` | opens the grimoire as if its key were held; `mouse dx dy` then points at a sigil and `pick` casts it |
| `grim shut` / `open` / `gone` / `free` | sets your floating book whatever you do (free: as it comes) |
| `click dx dy [button]` / `type text` / `press code` | a click on the open screen that far from its middle; typing into it; one key by its GLFW code (257 Enter, 256 Esc, 267 Page Down) |
| `rec name` / `rec off` | films the game to `build/t/clips/name.mp4` (720p, 30 a second, needs ffmpeg) |
| `view orbit r h deg/s start` / `view rel dx dy dz` / `view fix x y z` / `view off` | a free camera that looks at you: circling, beside you, or from a fixed spot; `view aim 1.2` sets the height it looks at |
| `hud off` / `hud on`, `chat` | hides the HUD and name tags; clears the chat |
| `cast project` | presses and holds one of the mod's keys for you, as picking its sigil in the grimoire does (the way to project in a scene: the key itself sits on Shift) |
| `clickdown teleport` | a press that stays down until `up teleport`, for keys that start on the press and act on letting go |
| `astral text` | logs whether you are out of your body, in the pocket, or still meditating |
| `drop 100 name` | for 100 ticks: height, speed, fall and glide state on both sides, a line whenever one changes |
| `poses text` | the pose Customizable Player Models gives every player |
| `shot name` | saves `screenshots/zz_name.png`, also in the background |
| `snd`, `fps`, `log`, `keys` | write sounds playing, frame rate, effect state, key settings to the log (`DBG`) |
| `bot add` | a second player "Starling" joins, with nobody behind it; `bot at x y z yaw`, `bot kit`, `bot project`, `bot back`, `bot possess`, `bot double`, `bot power` (telekinesis on or off), `bot hurt`, `bot kill`, `bot leave`, `bot cursor` |
| `bot sleep x y z`, `bot wake`, `bot dream` | the bot lies down in a bed there (at night), gets up, or walks into the nearest dream; `bot mysleep x y z`, `bot mywake` do the first two with you |
| `pocket text` | what the astral pocket holds, by the server and as shown |
| `rejoin text` | leaves the throwaway world and opens it again; the scene then goes on (wait 200 before projecting: 10 s cooldown) |
| `respawn`, `say text` | back to life after dying; writes a line to the log |
| `bot tk 9` | the bot uses a power (9: flight on or off) |
| `bot cpm me` | the same model for you |
| `bot cpm`, `bot cpm off` | gives the bot a real Customizable Player Models model (its skin and a green hat), with that mod installed |
| `bot inv` | writes both inventories to the log, and what would be saved to disk for each |
| `who` | writes how every player looks to this client: name, skin, armour, model |

## Effects

`tools/test/scenes/vfx1.txt` (the constellation strike seen close), `vfx2.txt` (from afar, looking up at the open sky) and
`vfx3.txt` (meditation, shield, burst, black hole, projection, flight) film every heavy effect; `key toggleShaders`
switches the shader pack, so each can be filmed with and without one. `tk 13 1` casts the constellation, `tk 13 0` a
black hole. A camera placed far from you with `view fix` does not take hold (near ones do): stand back and use the
ordinary views instead. The client options `vfxDensity` and `screenShake` scale particle counts and camera shake.

## Scenes and scripts

Only worlds named `AstralThrowaway…` are ever opened. The scripts are in `tools/test`:

| Script | Does |
|---|---|
| `go.sh` (`ALL=1` for the release jars too) | checks the GPU shaders, ports, builds the test jar, closes the last test game |
| `launch.ps1`, `cycle.ps1`, `world.sh` | start the NeoForge test game, close it (never while it is the window in front), wait for its world |
| `play.sh scene prefix KEY=value…` | plays `scenes/scene.txt` with NAME, YAW, PITCH, PX, PZ… filled in and lists what the log said |
| `tile.py out columns shots…` | puts pictures side by side in `build/t/out.png` |
| `fab.sh` (`NOBUILD=1`, `HEAP=5`) | builds the Fabric test jar and starts Fabric from `build/run-fabric`, without a Prism instance |

For the Fabric game put `GAME=/e/Projects/AsterianAstral/build/run-fabric` before `play.sh` and `tile.py`.

Scenes: `project1`, `flight1` (third person), `boost1` (first person, turning), `tk1`, `tkfp` (first person), `shield1`,
`quasar1`, `hole1`, `star1`, `end1`, `push1` (larger and larger), `rest1` (every other art), `text1` (commands, wheel, grimoire),
`hand1` (first-person boost with a simulated mouse, effect toggle), `mom1` (streaks against the way you drift), `boom1` (the
sonic boom after letting go of the boost), `near1` (own body and double at your own eyes). `star1`, `hole1` and `end1` need `UP=39 UQ=40`
(the height of the glass to watch from, and the feet on it).

Mouse and flight commands of the driver: `sweep yaw pitch ms; ...` turns the view like a hand on a mouse, `aim N` logs for N ticks
`degrees between look and flight @ speed x10 / degrees between streaks and flight`, `booms` counts sonic booms, `calm` switches off
whatever an earlier scene left on (blocks in orbit, shield, flight); every scene starts with it.
`max1` (everything at `preset max`), `reach1` and `reach2` (a long finale, RAD=1000), `hand1` (the arm in first person,
the interface has to be shown or the arm is not drawn; `hand.py` enlarges it), `core` (state of the effect core, and
whether the depth and the middle it works with agree with a real ray through the world).

Forge 1.20.1: `./build.sh test120`, then `launch.ps1 -Name 'Astral Test 1.20.1' -World 'AstralThrowaway1'`, with `GAME` set to
that instance's `minecraft` folder. Forge 1.20.1 hands over the projection as the pose at AFTER_LEVEL; the port keeps the
level's own pose from the stage before.

## Fabric settings screen (Fzzy Config, Mod Menu)
`tools/fabric_settings.py` writes the two Fzzy Config classes and their names from `AstralConfig.java` on every Fabric build; `FzzySettings`
keeps them and the mod's own files the same. Both mods are optional. Scenes `modmenu1` (Mod Menu and its settings button), `modmenu2` (two
pages), `modmenu3` and `modmenu4` (change one option on each page and save; each run flips them). `tap dx dy` points and clicks in one go.
`star1` also needs `YAW=40`; `orbsize.py clip from to` measures whether the star grows steadily.

Black hole scenes: `charge1` (held for 3 x CHG ticks and thrown; SEEN = 0 own eyes, 1 from behind, 2 from the front), `charge3` (the same,
circled from START degrees), `edge1` (tap, collapse, a screen opened over it, both mouse buttons, the wheel, spectator, death), `edge2`
(boosted flight, the sky, your own feet), `edge3` (frame rate through it), `hole2`/`hole3`/`holefilm` (open, from above and the side),
`holeburst` (its end), `carve1` (boosted turns). `hole <word>` logs every black hole: phase (0 open, 1 held, 2 thrown), charge, how far it
will eat, size, distance. Use land the world has already made (`PX=-900 PZ=300` in AstralThrowaway3): on new land the server falls
seconds behind and the scene runs ahead of it. `aim left right up n` takes a 4th number, `wakeview.py` draws the boost's wake from a clip.
The recorder writes 1280x720 through the graphics card's own encoder.
