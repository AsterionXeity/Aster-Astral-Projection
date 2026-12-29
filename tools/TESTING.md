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
| `respawn`, `say text` | back to life after dying; writes a line to the log |
| `bot tk 9` | the bot uses a power (9: flight on or off) |
| `bot cpm me` | the same model for you |
| `bot cpm`, `bot cpm off` | gives the bot a real Customizable Player Models model (its skin and a green hat), with that mod installed |
| `bot inv` | writes both inventories to the log, and what would be saved to disk for each |
| `who` | writes how every player looks to this client: name, skin, armour, model |
