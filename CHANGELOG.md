# Changelog

## MewDroid Duo 0.8.1
- The first start after updating translates the game again, once.
- **Fixed: the game could close by itself in the middle of a fight.** A hit can come from nobody, and some effects ("only if it is an enemy", "only if it is an ally"…) asked who it came from without looking first, and the game closed. Mods use those effects a lot, mine too, but the game has them as well. Now the effect is skipped and the fight goes on (`runtime/src/mew_nobody.c`). In the normal version and in the beta 1.2.
- **Fixed: a very long run could run out of addresses**, with memory to spare, and close.
  - The game has some 2,250 kinds of things (statuses, effects, passives, abilities…), and the first time that each one appears it reserves 1 GB of addresses for it, for good. It is not memory in use, but there is a limit: 128 TB on Windows, 512 GB on many Android devices. The more different things in a run, the closer to it, and the game does not check whether there was room.
  - Each kind now gets 64 MB, and one that fills them goes on in another block, which the game already knew how to do. In the same fight, from 175 GB reserved to 11 (`runtime/src/mew_room.c`). In the normal version and in the beta 1.2.
- **The menu gives back the memory it used to translate the game**, or to make the second screen's drawings, before the game starts. It kept some hundreds of MB, just when the game needs the most, on the first start after an update.
- **Fixed: the pinch in the house did nothing** (issue #15, thanks to a03z) unless both fingers landed at almost the same moment and still. Now the second finger may come later, the first may be moving already, and it can stay on the screen from one pinch to the next. If you are carrying a cat or a piece of furniture with one finger, a second one zooms and you keep it.
- **The exported log says why a game closed**: what Android knows of the last ones (out of memory, a crash and its address…), the log of the game before if it did not close by itself, and every two minutes what the game is using (`[health]`). When the system refuses it memory, addresses or a thread, that is written down too.
- A thread that could not be started left the game waiting for ever; its work is now done on the spot.
- With more than 31 mods, the rest were ignored without a word. All of them reach the game now.
- Dragging while the game stuttered could lose the moment you lift the finger, and the button stayed down.

## MewDroid Duo 0.8.0
- **Move cats between rooms from the second screen.** In the house, *Map* shows your rooms as they are, with who is in each one. Touch a cat and then its new room, or drag it. Before you let go, each room says what would change: its comfort, a good pair, or family.
  - The room it comes from is in gold, with the cat you chose in front of the others, and each room says how many there would be.
  - It is the game itself that places the cat, as when you drag it with the mouse. The game writes the house to the save when you end the day, as always.
- **More filters for your cats**: several at once, also by room and by mutation. *Show N cats* is always in sight.
- **Mutations say what they do**, in the cat's page, with the game's own words and numbers.
- **D-pad shortcuts in fights**, in *Controls*. Each direction can be what you want: move, basic attack, an ability, your weapon or trinket, the tactical view or end the turn. Only on your turn: in menus, on the pause and on the enemies' turn it works as always. Off until you choose one.
- **Your Steam achievements**, in *Steam* and on the second screen: how many you have, when you got each one, and the ones you are missing. The secret ones stay covered until you touch them. When you get one while playing, a small notice says it.
- **Your saves in Steam Cloud**, in *Steam*: you see what is on Steam and what is on this device, and choose which one to bring or to send. Nothing moves by itself, and what gets replaced is kept first. A save with things from mods cannot be sent: the game on the PC could not open it.
- **Bring the game from your own Steam account**, without a PC: *Steam*, *The game*. It is your copy, from Steam's own servers, and an account that does not have the game cannot download it.
  - You choose the version, normal or beta, and see how much there is to download before you start: 4.4 GB the first time, and about 340 MB to go from one version to the other. What you already have is not downloaded again.
  - You can stop and go on, and if the connection is cut nothing is lost. The game you have is not touched until everything has arrived and has been checked, and a copy of your saves is kept before the version changes.
  - If there is no room it says how much is needed, before starting or if the device fills up on the way.
  - Copying the folder from your PC, without an account, works as always.
- Moving cats, the filters by mutation and room, and the D-pad shortcuts come from MewDroid DS, Maximiliano Cortés's version of this app. Thank you!
- **Fixed: when typing in the game, the keyboard changed words by itself.** It no longer corrects or suggests: the game gets what you type.
- **Fixed: after choosing a file, the lower edge of some buttons was cut**, on phones. And the dates of the copies are in the language of the app, not in the device's.
- **The start menu, put in order.** One row for each thing, each with how it is now: *Saves*, *Mods*, *Picture and performance*, *Controls*, *Second screen* (only where there is one), *Steam*, *App* and *Help*. *More options* is gone, nothing is in two places, and going back leaves each page as it was. *Esc* on a keyboard goes back too.
  - Your settings keep their values: only their place changes. *Light effects* and *Light weather* are in *Picture and performance*, no longer also in *Mods by espi0207*.
- **Tap twice to act**, in *Controls* (issue #15, thanks to LocalWeirdo). In fights, the first tap on a tile only shows what would happen, and a second quick tap on the same tile does it. Another tile, or more than half a second, and it starts again. Off unless you choose it.
  - For moving, attacks, abilities and items. Buttons and cards still need one tap, and with a gamepad or a mouse nothing changes.
  - It is the game's own *double click* for empty tiles, with its half a second, asked on every tile. Only in the two versions of the game the app knows: 1.1.21239 and the beta 1.2.21765.
- **Zoom with two fingers in the house, also while you place furniture** (issues #15 and #16, thanks to LocalWeirdo, nguyentienmanhbnvn2003-blip and a03z). Pinch to see the whole house or to go up to a room, as with the mouse wheel.
  - You can place and take furniture with the whole house in view, and a second finger does not drop what you are carrying. Tapping with two fingers is still a right click.
- **Show FPS**, in *Picture and performance* (issue #15, thanks to LocalWeirdo): the frames the game drew in the last second, small and dim, at the top right of the game's screen. It changes once a second, moves a few pixels now and then so that it leaves no mark on an OLED screen, and takes no touches. Off unless you choose it.
- **New animations for the five classes.** The cat takes each thing out, holds it with its paw and uses it towards where it hits, on the four sides; over the enemy there is only the blow.
  - Things are now the size they should be next to a cat, in the Pyromaniac's too: a bomb, a pan or a monitor is about one cat wide, and the Grandmaster's lance a cat and a half.
- **The mods by espi0207 have their own license, from this version on**: © 2026 espi0207, all rights reserved. Playing them and showing them in videos needs no permission; sharing them, changing them or using any part of them does, and always with credit. The app is still under the GPL, and it builds and works without them. See `NOTICE.md` and `LICENSE-MODS.md`.
- **Your cats' turn is a little lighter** (issue #13, thanks to Caioxxd). While it is your turn the game writes again, every frame, the text of every card, item and passive, and for each one it fills the same table with the words about that cat (its name, he, she, his, her…). That table is now filled once per frame and cat (`runtime/src/mew_texts.c`).
  - On an AYN Thor, 7 to 8 % less processor time per frame: 13.1 to 12.1 ms with nothing chosen, 15.3 to 14.2 with *Move* chosen. The rest of that work is the game's and is still there: your turn still costs more than the enemies'.
  - The texts are the same: compared more than 700,000 times in fights, none was different.
- **Fixed: a black screen with *Smooth edges* or *As on PC* when the picture is smaller than the screen**, as with *Low*. The game went on, with its sound, but nothing was seen. The screen did not take the picture as it was; now it gets it by way of a copy (`runtime/src/gl_es.c`).
- **Fixed: some cards on the second screen said "X damage" instead of the number**, most of them of the new classes. The number is the one the game has worked out for its own card, with its bonuses, and it changes when the game's does. Outside a fight there is no number yet, and it is still an X.
- **Fixed: on the second screen, a long name could run into the class next to it.** And with large letters on a phone, *Play* was at the edge of the screen.
- **Fixed: the page of *Mods by espi0207* went back to the top when a class was turned on or off.**
- **Fixed: on the second screen, the map could show a cat with the class of another one of the same name** from a different save, seen in an earlier fight. Out of a fight, the class now comes from the save that is open.
- **Fixed: a copy of a save could be broken if the game had been closed while it was saving** (by the player, or by Android). The save is then half written, and the rest is in a file next to it, the journal, that the game uses the next time it opens it. The app did not look at that file, so the copies it makes before importing, going back to an earlier save or changing mods, and the save it exports, could be only the broken half. Now they are the whole save (`SaveWhole.java`).
  - The other way round too: if you put a good save by hand where one had been cut short, the game would mix the two. Before starting, the app sees that the journal belongs to another save and sets it aside.
- **Fixed: an exported or copied log could have your network address, or the names of your folders.** Android writes them by itself when a connection or a file fails. Before the log goes out they are now taken away, and also the device's name and the Steam account's (`LogClean.java`).
- **Fixed: when Android closed the game for lack of memory, the menu came back without saying anything.** Android had closed the menu too, so it did not know. It now asks Android how the game ended (Android 11 or later) and says it.
  - The game takes about 3 GB while it loads, with or without mods and at any picture size. 8 GB of memory are recommended. With 6 GB it runs on some phones, and on others Android closes it while it loads: the menu says so before the files are copied, and you can go on.
- **Fixed: without the game's files, the button to import them did not fit on a phone.** It now takes Play's place. With large letters, *Português (Brasil)* was cut too.
- **Fixed: after using a gamepad, the first tap on the screen did nothing.** The game was moving the pointer back to where the gamepad was aiming, in the middle of the tap.
- **Fixed: the README said that on a battle tile the first tap previews and the second confirms.** With a finger, the first one acts.
- **Fixed, Grandmaster: *Pawn* could stay locked without having been used**, if the cat had something of the game that counts turns the same way.
- **Fixed, Chef: each ingredient put the count of the *Empty Generator* back to zero** (and the *Fanny Pack*'s, which counts in the same way).
- **Fixed, Hacker**, together with other classes and passives of the game:
  - *Blue Screen* could never be used by a cat with the passive *Late Bloomer*, and *VPN* could be locked by things that count turns.
  - *DDoS* took away the dynamite that the Pyromaniac had left on that enemy, and *Backup* took *Late Bloomer* away from the cat it saved.
  - The end of a recharge asked the game for a status that does not exist. On Android it was only a warning in the log.
- **Changes in the five classes:**
  - Boosts last 3 turns instead of the rest of the battle: *Gambit*, upgraded *Sacrifice*, *Mustard*, *Chili*, *Hard Hat*.
  - Hacker: each *VPN* antenna lasts the round it is placed and the whole next one, whatever happens to the others or to who placed it. It bounces every Hacker ability aimed at it (attacks, to the closest enemy; help, to the closest allied cat), not only *Ping* and *Exploit*. In *DDoS*, every infected enemy that can reach the chosen one attacks it with its own attack. *Backup* leaves no injury; upgraded, the cat comes back with 75% health instead of all of it.
  - Grandmaster: *Bishop's Attack*, 1 more damage per tile after the first. *Fork*, 2 more damage to each enemy for every other one hit. *Decoy* throws a pawn at the enemy, that goes for you until your next turn. *Offer a Draw* stuns every enemy, bosses too, once per battle. *Castling* gives its shield only to the ally, and upgraded *Rook* gives 2 instead of 4. *Decoy*, *Pin*, *Check!* and *Discovered Attack* belong to other pieces. Mana: *Promotion* 14 (12 upgraded), *Fortress* 8, *Pin* 7, *Castling* 4.
  - Handyman: *Wrecking Ball* pushes 2 tiles and knocks down the wall someone is slammed into. *Crane Hook* picks up from above. *Nail Gun* fires three nails and pins 25% of the time. *Duct Tape* gives 2 shield and removes a random debuff, and no longer heals. *Work Zone* draws the enemies within 2 tiles. *Lunch Break*, only if you have done nothing yet. *Scaffolding* costs 5.
  - Pyromaniac: *Big Bertha* is left on the next tile and takes your movement that turn. *Oops...* hurts the cat too. *Wind-Up Mouse* is let loose on an empty tile next to you and runs from there.
  - *Keylogger*, *Wet Concrete*, *Zugzwang*, *Fianchetto* and the Grandmaster's *Skewer* are no longer offered. A cat that has one keeps it, and it works.
- **Hacker: *Good Signal* now does what its text says, so it is stronger than before.** Its +2 range (+4 upgraded), and the whole map with the VPN on, only reached *Ping*. Now they reach *Exploit*, *Phishing*, *Firewall*, *Security Patch* and *VPN* too.
  - The other abilities already reached the whole board, or have no range. Anything else in the game that gives the Hacker range lengthens these five as well.
- **The five classes also work in the 1.2 beta of the game.** From 1.2 on the game leaves out any mod that does not name its exact version, and a save with one of those cats then closes the game; the class icon of the fight also has another name there. The app reads both from the game that you have and fits its own mods to it before each start, and back again if you return to 1.1 (`ModFit.java`). Mods by other people are not touched.
  - Tried on an AYN Thor with 1.2.21765: three saves, fights with the five classes, the house, saving and opening again, and *Light weather*.
  - A save that the beta has written opens in 1.1 with a warning from the game. Keep a copy before trying the beta.
- The first start after updating translates the game again, once.

## MewDroid Duo 0.7.0
- **Mods by espi0207**, a page of their own under *Mods*: five new classes (Hacker, Grandmaster, Chef, Handyman and Pyromaniac), each with its abilities, passives, animations and sounds, all made for this. They come in the app, off: a switch puts each one in the game, with no download, and an update of the app updates them.
  - In a game already started, Butch gives their collars when an adventure ends.
  - Your saves are looked after. A save is never opened without a class that it has. Turning a class off takes it out of the saves, with a copy kept before. Exporting offers a clean copy for a PC without the mods: the cats become similar classes of the game.
  - *Light effects* and *Light weather* are there too.
- **Classes from other mods**: if a save has one that is not on, the app says so before playing.
- **Fixed: the game closed when pausing at home with more than 14 classes**, of these or of any other mod, and also without the mod if the save had their collars. The pause menu draws a collar for each class and has places for 14. It now shows the first 14, the game's own before the rest; to choose a team they are all there, as always. Your save was not harmed. On a PC the game still does it (`runtime/src/mew_collars.c`).
- **Light weather**, in *More options*: fewer drops, flakes, leaves, sand and fog when there is weather, in fights and at home (issue #14, thanks to LocalWeirdo). Off unless you choose it.
  - Rain, snow and wind keep about half of what is seen; sandstorms, meteornados and the house's thunderstorm, a third; fog, heat, acid rain and firestorms, 60 %. The dust in the wind, almost transparent and as costly as the leaves, goes down to a tenth.
  - Only the number of particles changes. Damage, wind, water, ice and lightning are in other files of the game, and those are not touched. Nor are the swarms, tornadoes and meteors: the game's code draws them, not that list.
  - The game's files are not written: the numbers change as it reads them (`runtime/src/w64_weather.c`).
- **Fixed: on the second screen, a familiar that you control looked like one more enemy.** The Fetus of the Weird Egg, the druid's animals, the Mech Suit and others now have their turn as your cats do: portrait, health, mana and their abilities as cards to touch.
  - The panel asks the game who is playing that unit at that moment, not what it is called or whose side it is on. The same Fetus is an enemy when it is one, familiars that play by themselves stay as they were, and if the control changes hands the panel changes with it.
  - It works the other way too: a cat that plays by itself for a turn (charmed, mad, possessed…) no longer shows cards that cannot be used, only its portrait and health until you have it back.
- **The bottom row of the second screen is a little bigger** (basic attack, items, *Move* and *End Turn*), with *Move* and *End Turn* further apart. The outline of the empty item slot no longer sits too low, and long item names fit on their label.
- **Fixed: the app's questions had a grey panel over them on Samsung phones.** They look the same everywhere now.
- The first start after updating translates the game again, once.
- Not tried yet: 90 frames per second on a 90 Hz screen (on an AYN Thor set to 120 Hz, 90 on the title and 76 to 80 in a fight), the five classes on a real Windows PC, and the beta of the game.

## MewDroid Duo 0.6.2
- **45 and 90 frames per second**, besides 30 and 60 (issue #12). 90 shows up only on a screen that can show it, and the app asks Android for the rate that suits each; the one set in the system's settings is the limit.
  - The speed of the game does not change: it moves in 60 steps a second, and above that it draws what lies between two of them.
- **Two smaller pictures**, up to 854 and 720 px wide, under *More options* (issue #12). Small text is hard to read in both.
- **Fixed: striped rays of light** at the start of some fights. The game looks for a texture by a name that is changed for OpenGL ES, did not find it, and drew the rays with whatever image was at hand (`runtime/src/gl_es.c`).
- **Fixed: a whitish picture** after closing the text keyboard with a button. Android was tinting the game as if it were a selected button.
- **The second screen knows more about mods**: the classes, abilities, passives, characters and status effects they add show up with their own names, texts and drawings.

## MewDroid Duo 0.6.1
- **Fixed: the game closed when it saved, and then said that the save was corrupt.** It happened with a save copied in from outside, over a cable or with some file managers. If you have one like that, update and open it: it loads again, as it was the last time it could be saved.
  - Cause: Android may leave such a file so that the app can read it and not write it. The app opened it for reading and told the game that all was well. At its next save, after a fight or when choosing a passive, the game closed, and the journal it left half way kept the save from loading.
  - Fix: a file that cannot be written is replaced, before the game opens it, by a copy of the same bytes that can (`runtime/src/w64_own.c`, `tools/w64_own_test.c`). It has been in the port since its first version.
- If it is the folder of the saves that cannot be written, the start menu says so before you play.

## MewDroid Duo 0.6.0
- **Steam account: the achievements you earn reach it.** Start menu, *Steam account*. No password: Steam shows a code and you approve it in its app. The key it gives is encrypted with the device's Keystore, left out of backups and only sent to Steam. Achievements are only ever added, are kept while there is no connection, and only for an account that owns the game: any other is signed out at once and nothing of it is kept. Nobody needs it to play.
- **Mod library in the start menu**, with what is published on GameBanana and the name of each author. Downloads come over https from its own servers, have to be the file the list describes, and are opened without trusting them: programs stay in the pack, no paths out of their folder, no endless files. Mods in a ZIP can be added too, turned off and removed.
- **Mods from Nexus Mods**, where most of them are (#11). The *Mods* page opens theirs, and a ZIP downloaded with the browser opens with the app, which asks before adding it. If a file brings several mods, you say which. What needs a Windows program (`.dll`, `.exe`) is not added, or you are told that part of it may not work. RAR and 7z have to be made a ZIP first.
- Mods are now always loaded in the order of their names; before, it was the one the storage gave.
- Before playing with other mods than the last time, the saves are copied to `backups`.
- **New permission: internet**, for those two things. Without a Steam account and without opening the library, the app connects to nothing.
- *About* says whether the app is the one published here, and *Licenses* has the text of the license of everything that others wrote and is in the app.
- **The game finishes loading in the background sooner**: 62 s after pressing Play instead of 109, and 11 s of CPU instead of 17.5 (AYN Thor, two starts of each).
  - Cause: the translator turned the instructions that work on 4, 8 or 16 numbers at once into code that did them one by one. The game scales its pictures with them while it loads.
  - Fix: some 90 of them are now one or a few NEON instructions. Each one gives the same as an x86-64 processor in 99,888 runs with ordinary and extreme data, on a PC and on an AYN Thor. In a fight the difference is small, about 2 %.
  - The game is translated again the first time, about 25 s on an AYN Thor.
- **Half the work for the GPU in a fight**, and it looks the same: 304 ms of GPU a second before, 154 now (AYN Thor, the same fight; its scenery changes a little each time).
  - The light on the floor was 45 % of it. It is a picture of only 12x12 points, but in a format that phone GPUs read very slowly (32 bits a channel). In 16 bits no pixel changes by more than one step of 255.
- **Light effects**, in *More options*: no rays of light, film grain or dust, and simpler light on the floor and reflections in water. Off unless you choose it.
- **Less work for the graphics driver in a fight.** Before each of its draws the game sets masks, stencil and blending again, nearly
  always to what they were: 6,300 calls a frame, and 4,600 of them no longer reach the driver. On an AYN Thor the driver does 17 %
  less work in the same fight; other GPUs are not measured yet (`runtime/src/gl_state.c`, `tools/gl_state_test.c`, #6).
- **And sooner again**: some 41 s after pressing Play instead of 56, both measured the same way, and a third less work in the first minute (50 thousand million cycles instead of 79, AYN Thor).
  - The game's drawings are unpacked with [libdeflate](https://github.com/ebiggers/libdeflate) when they come whole. Anything it does not accept goes to miniz, as before (`tools/mew_inflate_test.c`).
  - They are compressed for the GPU sixteen pixels at a time. Every block is the same as before, to the last bit: 24 million of ten kinds compared on the device (`tools/mew_dxt_test.c`).
- **Fixed: *Import PC save* rejected good saves on newer versions of Android**, with "Invalid save database: TEXT value in properties.data" (#10).
  - Cause: the app checks a copy of the save, changed so that old versions of Android can read it. In that copy, newer versions of SQLite took the number of the Steam account, kept as text, for damage.
  - Of 224 saves and copies tried with a new SQLite, 208 were rejected before and none now; one that is really damaged still is.
- **Saves copied by hand are found.** The game only looks in one folder, and the README did not say which: a save loose in the app's
  folder, or in the folder named after your Steam account, was never seen. The start menu now offers to put it in a slot, and
  says where the saves are on the PC (#10). A copy of the game's is also offered for its own slot, not one taken from its date.
- **Some 2 % less work in a fight**, and 17 % less in the sound (AYN Thor, 30 fps, three measures of each).
  - Nearly all the sound the game multiplies and mixes, 97 of every 100 samples, is silence. It is no longer worked on (`tools/mew_natives_test.c`).
  - The game's registers were copied from one place to another and back in each call out of the game, some 20,000 a frame. Now both places are the same one.
  - `malloc` and `free` no longer ask the system which thread they are in (`tools/w64_pool_test.c`).
- **A clean top screen in fights**, in the panel's settings: the menu, the portrait and the turn order leave the picture, since the
  panel already shows them. It is the game's own switch, found by Maximiliano Cortés for
  [MewDroid DS](https://github.com/MaximilianoCortes/mewdroid-DS). Off unless you choose it, and everything is back if the panel goes away.
- **A new cat may be called LocalWeirdo**, as a thank you to [who has tested this port on a Mali phone](https://github.com/LocalWeirdo111) and sent logs and more logs. Three of every hundred names are now of people who have helped; for now, that is one.
- **Earlier saves**, in *More options*: go back to a copy of a save.
  - The game makes copies by itself as you play, but on Android there was no way to use them. The list has the date, day, percentage and hours of each one. The app's own are there too: before importing a save, and before changing mods.
  - What the slot had is kept in the same list, so going back can be undone. A copy that cannot be read is shown as such and cannot be picked.
- Importing a save asks to close the game first if it is still open. It would have written its own save over the imported one.
- **Picture detail**, in *More options*. On an AYN Thor, in a fight at 30 fps:
  - *Light*, the one there was: 4.2 GB of memory in all, GPU 37 % busy.
  - *Smooth edges*: the game's antialiasing, so no jagged lines. The same memory, GPU 47 % busy.
  - *As on PC*: the values the game itself starts with, with full-size drawings and rounder curves. 5.4 GB, GPU 47 % busy. Only on devices with 12 GB or more.
- The mouse buttons on screen (R and M) step aside while you use a controller, and come back when you touch the screen. They covered the end of the tutorial's texts.
- **The title screen comes up sooner**: 14.6 s after pressing Play instead of 18, with 67 s of CPU instead of 88 (AYN Thor, three starts of each), and some 300 MB less memory.
  - The game cuts all its drawings into triangles when it starts, with libtess2, a free library. That library is now compiled for ARM instead of translated. It gives the same triangles to the last bit: 24,000 random shapes, 13 million points, against the code of both versions of the game that the app knows (`tools/mew_tess_test.c`). In a version of the game with another libtess2 the app leaves it alone.
  - The game reads its data file 4 KB at a time, some 200,000 reads. They now come out of blocks of up to 256 KB read in one go (`w64_readahead.c`).
  - The game's small blocks of memory no longer come from Android's allocator, where the threads that load waited for each other (`w64_pool.c`).
- **Fix: broken drawings on some Adreno GPUs, since 0.5.2**: portraits or items left blank, loose triangles, a different thing each time and until the game was closed.
  - Cause: the fix of 0.5.2 for the stutters sends new shapes to the GPU through a small buffer, always the same one. By the rules of OpenGL that is right, but the driver of the AYN Thor (Adreno 740) copied some of them from the wrong place. A newer driver (Adreno 750, Galaxy S24 Ultra) does it well.
  - Fix: a new small buffer each time, just as fast. Outside the game, on the AYN Thor: wrong bytes in 24 of 24 rounds before, in 0 of 24 now (`tools/gl_subcopy_test.c`).
- **A damaged save no longer closes the game.** Its slot says *Error*, as on PC, and the other two work. Before, the app closed on pressing *Play* in the title screen, every time, until you deleted the file.
  - Cause: the game recovers from some errors with C++ exceptions, and the port could not read the tables that say where: they are in the format of Visual C++ 2019, and it only knew the one before. Any of those errors was the end.
  - Now an exception does what it does on Windows: it finds who catches it, destroys what the functions in between had alive, and goes on from there.
- **The second screen draws less while nothing changes**: 9 frames per second in the title screen instead of 36, and none for what another view covers. What moves looks the same.
- **Some 190 MB less graphics memory**: 536 MB in a fight instead of 734, 295 in the title screen instead of 484 (AYN Thor).
  - The game compresses its pictures to DXT5, and the port undid it, because Android does not create those textures the way the game asks. Now it makes them the way Android does, and the GPU gets the blocks as they are.
  - Only where it works: when it starts, the app draws a small texture and compares it. It passes on an Adreno 740 and a 750, whose driver has a fault of its own that the app goes around. Everywhere else, all is as before. `tools/gl_s3tc_test.c` is the same test on its own; `W64_NO_S3TC=1` turns it off.
- **Half the CPU for the sound.** The two loops where the sound engine spends most of its time run on the host: 88 million cycles per second in the title screen instead of 175. The result is the same to the last bit.

## MewDroid Duo 0.5.2
- **Fix: frozen picture after coming back from another app** (#7, by ysosrsss).
  - Cause: Android stops the game while it is in the background, so the game took the whole pause for one very long frame. Its timer averages the last frames, overshoots after such a long one, and pays the difference back with steps of 0: music and drawing go on, but nothing moves, for about 0.4 times the time away.
  - Fix: the clock the game reads stands still from the moment the app leaves the screen until it is back, so there is no long frame. OnePlus 12: 3 of 5 returns froze before, 0 of 5 now. AYN Thor: 0 of 3 with the fix.
- **Fix: short stutters when the game draws something new, on Adreno GPUs** (#8, by ysosrsss).
  - Cause: the game keeps its shapes in one 80 MB buffer and adds a few hundred bytes to it when something is drawn for the first time. If the GPU is still using that buffer, Adreno's driver copies all of it: 37 ms for 160 bytes on a OnePlus 12.
  - Fix: writes to buffers of 1 MB or more go to a small buffer first, and the GPU copies only those bytes. AYN Thor, in a fight: 10 of 44 five-second windows with a frame over 40 ms, 16 of 45 without the fix. Average fps does not change. Only on Adreno for now: nobody has measured other GPUs. `W64_SUBCOPY=0` turns it off.
- **Fix: a game update could be skipped when importing.**
  - Cause: a file that was already there with the same size counted as the same file, and an update can leave the size as it was.
  - Fix: `Mewgenics.exe` is always copied, and `resources.gpak` whenever its size or date differs. New files are written next to the old ones and take their place only when complete, so an import that is stopped while copying leaves the old version working. After ysosrsss/mewgenics-android.
- **Fix: changing an option in the start menu could lose the game's other settings.**
  - Cause: if `settings.txt` was there but could not be read, the menu treated it as empty and wrote a new one with a single line. It also dropped empty lines and could change characters that are not UTF-8.
  - Fix: a file that cannot be read is left alone, and every other line comes back byte for byte. After ysosrsss/mewgenics-android.
- **The guard against a crash at the end of the night, also in versions of the game the app does not know.**
  - Cause: when the adventure box picks up a cat, the game can ask for a sound through a null pointer. The app already guarded against it, but only at the addresses of the versions it knows.
  - Fix: the two functions are now looked for by their code. They were taken from 1.1.21239, so another version may not have them in that form; the log says `null guards found` or `not found`. Not tested with an unknown version yet. After ysosrsss/mewgenics-android.
- **The log says why there is no performance hint session** (issue #6). On some phones, like the POCO M3 Pro 5G, the system does not support them and gives none to any app. That cannot be fixed from the app, and the game works without it.
- The first start after updating translates the game again, once.
- **New license: GNU GPL, version 3 or later** (it was MIT). Your own versions are still welcome, with their source code, the credits and their own name. The original port and everything up to 0.5.1 stay under MIT. See `NOTICE.md`.

## MewDroid Duo 0.5.1
- **Every version of the game gets the fast functions, not only the two the app knows** (issue #5). The game's `malloc`, `free`, `realloc`, `memcmp`, `memcpy`, string-map find, texture compressor and unpacker run on the host at fixed addresses, listed for 1.1.21239 and for the beta 1.2.21765. With any other `Mewgenics.exe`, an older or newer beta for example, all of them were silently off. The app now finds each one by its code: the whole function has to be the same, leaving out the addresses that move between builds, and be there exactly once; otherwise the game's own is used. Tested with both known builds (`tools/mew_find_test.c`), and on an AYN Thor with an executable made to look unknown: 7 % fewer CPU cycles per frame in the same fight (37.7 to 35.1 million, two and three runs), and the textures of a fight finish loading in the background after 65-69 s instead of 92. The second screen still needs a build the app knows. The log says `not a build this knows` and how many of the 10 it found.
- **A file that does not exist no longer costs a read of its folder.** The game's save is a SQLite database, which looks for two files that are normally missing whenever it is read, and the app searched the whole folder for them in case only upper and lower case were different. Android's shared storage ignores case by itself, so the app now checks that once per folder. On an AYN Thor, through Android's storage service: 3.1 ms to 0.4 ms per missing file.
- The log also names the game's own errors in the beta.

## MewDroid Duo 0.5.0
- **Less CPU everywhere: better translated code.** Nothing the game computes changes; it gets there in fewer ARM instructions. In the same fight on an AYN Thor the game thread needs 6 % fewer CPU cycles per frame (38.0 to 35.6 million, three runs each). The first start after updating translates the game again, like a first install.
  - Calls between the game's functions (190,000 places) are now direct jumps, filled in when the translation is loaded, instead of a lookup in a table each time.
  - A comparison and the `if` that follows are one compare and one branch. The x86 flags were worked out one by one and put together again: up to 16 instructions for a "greater than".
  - Flags are no longer stored when leaving for another function: nothing reads them there.
- The game's `realloc` and `memcpy` run on the host, like `malloc`, `free` and `memcmp` already did, and a call from the game to the system copies less back and forth.
- **The Butch Jobs beta (1.2.21765, Steam build 27561992) works too**, second screen included, with the same APK: the app sees which `Mewgenics.exe` it was given. Import the executable and `resources.gpak` of the same version. By TeeFynster (#3, #4), who found the addresses of the beta and the MMX instruction that stopped its translation. Other versions still start without the second screen.
- Second screen: the card of an enemy with a lot of text (Alice, Franklin, the druid's crow…) ran under your cats; it now fits, for all 469 enemies in the seven languages. Texts no longer show blanks only the game can fill in, like `{buddyname}`.
- The app tells Android that it is a game, so the phone's own game mode can find it.
- How it was checked: 20,000 pieces of the game's code against a PC processor, and 9,600 whole game functions on random data, registers and memory compared, both as x86 code and as the ARM code phones run. The only differences (30 functions; some ask which processor there is) are exactly the ones 0.4.3 has.

## MewDroid Duo 0.4.3
- **Fix: long-press the icon → Options did nothing** (issue #2). The shortcut was declared in a resource file where Android does not fill in the app id, so it pointed at an app that does not exist, with any launcher. The app now creates the shortcut itself when it starts; it opens the start menu even with "Open the game directly" on, and with the game still open.
- **Performance hints (Android 13 and newer).** Every frame the game thread tells Android how much CPU it used against the time a frame may take (1 s / frame cap), through the system's hint API for games. Phones keep the clock low unless something asks: in a report from a POCO M3 Pro the game thread was 92-99 % busy with its fast cores at 1788 of 2200 MHz, sometimes 985, and no heat. Where the phone supports hints it can now raise the clock while a fight is behind. Not measurable on an AYN Thor, whose CPU profile caps the clock; the `[hint]` line in the log says whether it is on. `W64_NO_HINT=1` turns it off.
- Two more of the game's hottest little functions run on the host: the lookup in its string-keyed hash maps (568 call sites; it scanned 16 bytes at a time with SSE instructions that take several on ARM) and `memcmp`. Both checked against the game's own code run on a PC (160,000 lookups, 400,000 comparisons: no difference). The gain is small, about a point of the game thread in a fight.
- The frame limiter's wait sleeps once and spins at most 0.2 ms, instead of SDL's 1 ms steps plus a spin as long as the worst oversleep seen.
- The log has a `[turno]` line with the time each unit's turn starts, so a report shows how long turns take.
- Tried and left out: `update_rate 30` with the 30 fps cap. It would cut the game thread's work by a third (66 → 46 % of a core on the Thor), but the game's logic moves in fixed steps, so everything ran at half speed (enemy turns took twice as long).

## MewDroid Duo 0.4.2
- A little less CPU in fights: the game's `malloc` and `free` run directly on the host instead of going through translated code and the import bridge, and each thread keeps small freed blocks for reuse (up to 256 KB). In the same fight on an AYN Thor (lowest CPU profile, 30 fps cap) their share of the game thread went from ~12 % to ~4 %, and the thread's total load from about 74 % to 70 % of a core.
- **Performance report fix: the profiler's list for the game thread was misleading.** Between two calls out of the game it kept naming the function that made the last one, so `free` and `malloc` (0x140d4cb24, 0x140d6d1f8) could show up with more than half of the time. It now reads the thread's real program counter, and names the port's and the system's own functions too ("host …").
- The `[perf]` line also says how much of the game thread's time is spent in the kernel, and how many memory pages a frame had to come back from swap (or from a file, while loading).

## MewDroid Duo 0.4.1
- One screen is fine: MewDroid Duo runs on any ordinary Android phone, tablet or single-screen handheld. The second screen is only an extra for devices that have one (the README now says so at the top).
- **Performance report** (More options → Diagnostics, off by default), so a slow device can be looked into without ADB. With it on, `runtime.log` gets, every 5 s, a `[perf]` line (frame rate; whether the cap, the CPU or the GPU holds it back; how busy the game thread is; the whole process's CPU; time waiting on the driver; which cores the game thread ran on and their clock) and a `[diag]` line (Android's thermal state, free memory, the game's memory in RAM and in swap). It also turns on the runtime's sampling profiler (`W64_PROF`, now with a separate list for the game thread) and the import call counts (`W64_GLSTAT`). **Export log** sends all of it; the header names the chip, the RAM, the frame cap and whether the report was on.
- Profiler fix: game code called back from inside an import (SDL_RunApp runs the whole game loop) was counted as time in that import, so the game thread showed up as "SDL_RunApp". Its own functions now show.
- Tried and left out: turning off the game's `texture_compression` (the port decodes DXT back to RGBA8 anyway) loads a fight a little faster on an AYN Thor but keeps ~1.2 GB more in memory, too much for phones with 6 GB; `texture_scale_small 0.5` saves only ~170 MB; a sleep-then-short-spin replacement for SDL_DelayPrecise changed nothing measurable (the game thread really is busy: ~75 % of a fast core in a fight at 30 fps on the Thor's lowest CPU profile).

## MewDroid Duo 0.4.0
- **Passives on the panel**, each in its own slot with the game's drawing, on the map and in fights; tap one to read it.
- **End turn from the panel works on a new installation**: the app gives the game's End turn action a key (F5) on the first start if it has none. The button greys out while the game would not take it.
- Fix: retired cats were worked out from the wrong byte of the save. The panel now reads what the game uses (the flag behind the crown before the name), live; in a long save this moved dozens of cats between "Ready for adventure" and "Retired". "Ultra retired" follows the game's rule for defending the house too.
- Strays still outside are marked as such ("Stray, outside the house") and can still go on an adventure.
- Fix: after coming back from another app on the adventure map, the panel could stay in the last fight and show its numbers (a stat raised for that fight, the abilities from before levelling up) instead of the real ones.
- Fix: items defined as a variant of another (the tutorial's stick, cursed and irradiated items, 29 in all) were missing from the panel.
- Fix: the abilities a cat was born with (what its kittens inherit) were listed as if it could use them; a newly learnt ability shows on the map.
- **The second screen works in the Lazy JIT build**, the one that carries nothing from the game. The app makes its drawings and texts on the device from your `resources.gpak` (`panelkit/`, Rust); no PC step.
- **The whole game is translated before the first start**, once, with a progress bar (~55,500 functions). The translated code is faster too: XMM registers live in variables, calls, switches and division are inline, and calls out of the game look up no thread-local storage. At the 30 fps cap on an AYN Thor it takes about the same CPU as the AOT build.
- **No more drop to 8 fps on your turn.** On an AYN Thor with the lowest CPU profile, version 0.3.7 fell to 8 fps whenever it was the player's turn. It now holds the 30 fps cap, on your turn and on the enemies'. The first minute after loading a fight still runs at 24-27 fps.
- Translator fixes: the overflow flag of shifts by one; a test against the real instructions (400,000 snippets of the game, 392 kinds) finds no difference.
- Loading screen with the logo instead of a black screen.
- A black screen under the panel stops what was on that display (a front end with an animated wallpaper kept drawing unseen and heated the device).
- Its own app id, so it installs next to the original port.
- Fix: importing a PC save failed on Android 13 and older ("Invalid save database"): the game's tables are STRICT, which the system's SQLite there cannot read. The save is now checked on a copy and stored byte for byte.
- Fix: exporting a save could leave an empty file if Android closed the app while the file picker was open.
- After going to another app and back in the middle of a fight, the panel still knows each cat and the abilities already used.
- The panel shows only what the game itself says (`docs/second-screen.md`): when a fight, an event or the house starts and ends, the turn order, who is a boss, the stats, health and rooms.
- Fix: the basic attack and Move stay greyed out once used, and come back if something in the game gives them back.
- Fix: the panel could end a fight with enemies still standing, and show an injured cat as fallen.
- Fix: health and mutation were swapped in the room sheet.
- Every enemy with a portrait in the game has it in the panel, including bosses and champions.
- Fix: on a new installation, or with several saves, the panel could read a save other than the one being played.
- Fix: the end-of-fight summary came out without cats if the panel had dimmed.
- The end-of-fight summary closes by itself, and breaking a rock no longer counts as a kill.
- Optional companion panel on a second display, in the game's language: English, Spanish, French, German, Italian, Portuguese or Russian (`docs/second-screen.md`). It uses the game's own translation, and its Cyrillic font for Russian.
- The panel is drawn with the game's own art: attack plates, collar tags, paper signs and animated cats (`panel-web/DESIGN.md`).
- The panel follows the ability the game has selected (read from `PlayerBrain`), so cancelling with B or Esc, or picking an ability on the top screen, shows below too. Cancel no longer sends Esc when nothing is selected (that opened the pause menu). Items use the key of their type (weapon 2, trinket/food 3); self-use items get the second press the game needs.
- Items show how many uses they have left (ability +0x38, read live), with a tag like the game's.
- Self-cast abilities (Play Dead, Burgeoning Barrier…) ask for confirmation: the first press arms them (read from `PlayerBrain+0x3f8`) and the panel shows Use / Cancel; Cancel disarms them without opening the pause menu. An ability the game refuses (no target in range) returns to the cards.
- Buttons in the aim view only react if the finger went down on them: the click that follows a tap on a card no longer picks the button that appears under it.
- Each ability card takes the colour of its class (collarless ones in grey, borrowed ones in their own class colour).
- On the adventure view, a cat is shown as fallen only if its current health is 0, not because it fell in the previous fight.
- `tools/save_lab.py`: copies a save and edits it for tests (item uses, ability slots).
- Downed cats show how many hits their body can still take ("Body 2/3", the number on the game's skull: the corpse status at `Character+0xe78`, stacks at +0x5c). A cat whose body is destroyed is shown as dead, in the team strip, the end-of-fight summary and the adventure view.
- Once-per-battle and once-per-turn abilities (54 and 73 of them, read from their own text) grey out after use with "Already used this battle/turn". The game does not mark them in memory, so the panel follows its log ("Trigger Ability <id>").
- Warning when a downed cat's body can take only one more hit, and its bar turns red.
- All of a cat's injuries are shown, not just the last one: the save keeps their sum in the third stat block.
- Empty item slot when a cat carries no usable item.
- The dimmed panel no longer shows a text.
- Fix: a downed cat's skipped turn could give its name to another unit (end-of-fight summary showed "Bisso 0/36"), and the summary could leave out cats the memory scan missed.
- Statuses (poison, bruise, brace…) with the game's own icons and numbers: next to the turn order for the cat that plays, on the enemy's page and over each cat in the team strip. Tap the row to read what each one does. They are read live from the status list at `Character+0xe78`; which icon goes with each comes from the game's own table.
- New name and look, MewDroid Duo: own logo (a cat whose two panels are the two screens), adaptive icon and start menu. It sets the game's language (the menu follows it) and the 30/60 fps cap in `settings.txt`, the second-screen panel and "Open the game directly"; a long press on the icon, then Options, always shows the menu. Works with a gamepad. New Spanish texts. The app id is unchanged, so data and saves stay.
- First run: the chosen language is kept (without `prev_steam_language` the game went back to English).
- Fix: the system bars stayed over the game when the previous window had hidden them (Android 13).
- Faster start-up: the small-block free quarantine is per thread now; one shared lock made HeapFree a quarter of the CPU while ~24 loader threads ran. The title screen comes up about 3 s sooner on the Thor (19.8 s vs 23 s, three runs each) and one of the two frozen stretches is gone.
- The panel no longer shows a warning on top of the end-of-fight summary.
- `tools/save_lab.py`: `--objeto` and `--lesiones` for test saves. `setprop debug.mew.registro 1` copies the game lines the panel receives to runtime.log.
- Panel requests for the adventure box expire when there is no box; a late one could close the game in the morning.
- Guard against a null pointer read when the adventure box picks up a cat at the end of the night.
- The game gets the same window and GL context back when it recreates its window (Android allows only one).
- `SDL_GetWindowSizeInPixels` is cached within a frame.
- Mods in `files/game/mods/` are passed to the game with `-modpaths`.
- The logs of the last five sessions are kept.

## 0.3.7 — 2026-12-10
- **Qualcomm Adreno Battle-Turn TBO Stall Fix (Issue #12):**
  - `runtime/src/gl_es.c`: Restricted the `v0.3.5`/`v0.3.6` `glBufferData(GL_TEXTURE_BUFFER, ...)` → `glTexBuffer` re-attach workaround strictly to ARM Mali GPUs (or drivers that reject initial `glTexBuffer` with `0x501`/`0x502`).
  - On Qualcomm Adreno (e.g. Adreno 840 / Snapdragon 8 Elite, Adreno 7xx/6xx), `glBufferData` on `GL_TEXTURE_BUFFER` now passes straight through without invalidating the TBO descriptor or triggering driver flushes on every turn-overlay update, while preserving 100% of the Mali-G52/G57 fix (#9).

## 0.3.6 — 2026-12-10
- **Mali-G52/G57 Per-Texture-Unit TBO Tracking Fix (Issue #9):**
  - `runtime/src/gl_es.c`: Tracked `glActiveTexture` (`GL_TEXTURE0..31`) and replaced the single global `g_bound_tbo_tex` scalar with a per-unit `g_bound_tbo_tex[32]` array.
  - Fixes a `v0.3.5` regression where `es_glBufferData(GL_TEXTURE_BUFFER, ...)` restored a TBO handle from a *different* texture unit onto the currently active texture unit, causing intermittent screen glitches and lighting shifts during gameplay on Mali-G52.
  - Also records TBO links before the `texbuf_is_seen` fast-path return in `es_glTexBuffer` so re-bound TBO buffers stay tracked with zero `glGetError()` overhead.

## 0.3.2 — 2026-12-09
- **Mali-G57 / Valhall `glTexBuffer` regression fix & Steam `1.1` shader hardening:**
  - `runtime/src/gl_es.c`: `glTexBuffer{,ARB,EXT,OES}` and `glTexBufferRange{,EXT,OES}` now execute
    directly first (matching `v0.3.0` behavior on drivers such as Mali-G57 MC2 where pre-binding
    `GL_TEXTURE_BUFFER` could corrupt `bitmap_atlas_info`); only if the driver rejects an unbound
    handle with `GL_INVALID_OPERATION` (`0x502`) and `!glIsBuffer(buf)` is the buffer materialized
    via `GL_ARRAY_BUFFER` (`0x8892`) and retried once with diagnostic logging.
  - `runtime/src/glsl_xlate.cpp`: Generalized `rewrite_for_mali()` to split **all** `mat2x4`
    inter-stage varyings (in any `struct` or standalone `in`/`out`) into plain `vec4` pairs and log
    a warning if any `mat2x4` varying remains in emitted ESSL — protecting against Steam `1.1`+
    shader changes on ARM Mali Valhall GPUs.
- **1-Tap Export Log (GitHub) via Android SAF:**
  - Added **Export Log (GitHub)** / **Log für GitHub exportieren** (`ACTION_CREATE_DOCUMENT`) with
    a diagnostic header (APK/mode, device/ABI, render resolution, active GLES renderer) and
    teardown-spam filtering, localized in English and German.

## 0.3.1 — 2026-12-05
- **Mali `glTexBuffer` fix (Issues #3 & #7, credit: `LukeValen`):**
  - OpenGL ES 3.2 on ARM Mali strictly rejects `glTexBuffer` / `glTexBufferRange` with
    `GL_INVALID_OPERATION` when passed a bare `glGenBuffers()` handle that has never been bound
    with `glBindBuffer(GL_TEXTURE_BUFFER, buf)` yet (desktop GL accepts it).
  - `runtime/src/gl_es.c` now intercepts `glTexBuffer{,ARB,EXT,OES}` and
    `glTexBufferRange{,EXT,OES}` and materializes any unbound buffer object via `glBindBuffer`
    first, restoring full texture-buffer rendering on Mali GPUs alongside the `0.2.4` shader fixes.
- **Full English + German Launcher Localization (Issue #7):**
  - Added Android string resources in English (default, `res/values/strings.xml`) and German
    (`res/values-de/strings.xml`) across `Launcher`, `GameImporter`, and `SaveManager` so the app
    automatically matches the device language.
  - Added a one-tap **Clear JIT cache** button in the Lazy JIT launcher.

## 0.3.0 — 2026-12-04
- **Clean-Room On-Device Cranelift ARM64 Lazy JIT (`--lazy` / `W64_LAZY_JIT=1`):**
  - Added a clean-room Rust `jit/` crate (`iced-x86 1.22` + `cranelift-codegen 0.138`) that decodes
    and JIT-compiles functions directly from the user's own `Mewgenics.exe` on-device to native
    ARM64 machine code — **zero lifted game code** in the APK (`libmain.so` shrinks from ~78 MB to
    ~12 MB, allowing clean-room APK distribution with zero copyrighted game bytes).
  - **Dynamic Win64 PE Import Binding:** Resolves all 456 PE imports at load time directly from
    `Mewgenics.exe`'s Import Directory (`DataDirectory[1]`), removing the single-SHA-256 build lock
    so any Win64 Steam update of `Mewgenics.exe` can run.
  - **Persistent ASLR-safe On-Device Code Cache:** Compiled functions are cached in
    `user/jit_cache/mewjit-v1-aarch64-<sha16>.bin` and reloaded across restarts in ~200 ms
    (7,578 cached functions reloaded in 191 ms on Galaxy Tab S8 Ultra; 100–120 FPS).
  - **Mega-Function Chunking & C++ EH Support:** Functions > 1,024 instructions (such as 256 KB C++
    static initializers) are cleanly chunked with lazy `SE_TAIL_PENDING` transitions while preserving
    Win64 `.pdata` C++ exception-handling landing pads across chunks.
  - **Hot Host Overrides Preserved:** `stb_dxt` and `miniz` native C overrides remain active on
    matching Steam builds via `w64_jit_skip_va`.
  - **Launcher UI:** Displays `Clean-Room Lazy JIT für Android (v0.3.0)` and live on-device
    `JIT-Cache` size; validates any Win64 PE32+ `Mewgenics.exe` on import.
  - **Expert AOT Mode Intact:** Classic static C recompilation (`tools/build.sh /game/Mewgenics.exe`)
    continues to work unchanged alongside `--lazy`.

## 0.2.4 — 2026-12-04
- **SteamFriends018 crash fix (Issue #5):** Fixed an off-by-one in the `ISteamFriends` vtable stub
  where `GetFriendCount` (`#2`) returned `1` instead of `0` and `GetFriendPersonaName` (`#6`)
  returned `NULL`, causing a reproducible null-pointer `SIGSEGV` once the game queries Steam
  friends.
- **Mali-G615 / Dimensity 8300 white-screen fix (Issues #2 & #3):** Split `mat2x4 color_xform`
  inside `struct vertex` into two `vec4` varyings and enabled SPIRV-Cross I/O block flattening
  (`force_flattened_io_blocks`) so no `struct` or non-square matrix varyings cross the VS→FS
  boundary on ARM Mali Valhall drivers; also guarded `log2(0)` in `mip_level()`.
- **Clean `:game` process isolation & crash diagnostics (Issue #6):** `MewActivity` now runs in its
  own `:game` process and always terminates cleanly on exit so relaunching never collides with a
  stale `0x140000000` mapping; if the game exits unexpectedly, the launcher now shows a clear note
  pointing to `user/runtime.log` instead of looking like missing game files.

## 0.2.3 — 2026-12-02
- **Caves crash fix (Mali / Dimensity & all OpenGL ES drivers):** `GL_RGBA16F` HDR framebuffers in
  Caves were created with desktop-style `GL_UNSIGNED_BYTE` type, which OpenGL ES rejects with
  `GL_INVALID_OPERATION` (`0x502`), leaving an incomplete FBO (`0x506`) that crashed Mali drivers
  before battle. Float textures (`RGBA16F`, `RGBA32F`, `RGB16F`, `R/RG16F/32F`) and float
  renderbuffers now use valid ES types/caps and MSAA sample clamping; `uniform sampler2D noise`
  (renamed to `_noise` by SPIRV-Cross in Caves godrays & vignette shaders) is now resolved cleanly.
- **Smoother rain & battles:** Eliminated per-blit `glGetIntegerv`/`glGetError` pipeline stalls on
  non-MSAA framebuffers, added a 16 MB warm cache in the memfd arena to prevent `fallocate` +
  page-fault stutter on transient particle/combat buffers, and added a 1280 px Performance render
  preset alongside 1920 px Standard and Native resolution.
- **PC Save Import & Export:** Import `.sav` files from Steam (`steamcampaign01..03.sav`) into any
  slot right in the launcher (with automatic backup & `owner_steamid` alignment), plus export back
  to PC.
- **Easy Right-Click & Middle-Click (Tactical View):** Added a compact draggable/collapsible
  floating `R` / `M` helper pill (tap `R` for one-shot right-click, long-press `R` to lock; tap `M`
  to toggle middle-click / tactical view) plus 3-finger tap for middle-click and wider 2-finger
  right-click timing.

## 0.2.2 — 2026-11-24
- DXT texture atlases are decoded to RGBA8 on every OpenGL ES driver. Drivers that expose S3TC
  (Adreno 840, Galaxy Z Fold8) showed battles without floor and with broken scenery, because the
  game allocates compressed atlases with `glTexImage3D`, which ES does not allow.

## 0.2.1
- "Save and Quit to Desktop" exits cleanly (two CRT atexit thunks were missing from the lift).
- x87 control-word instructions of the CRT are handled.
- Game data is also found in the app's OBB folder (`Android/obb/ch.plum.mewgenics/`).

## 0.2.0
- Renders at up to 1920 px width and lets the compositor scale (storage/inventory screens 22 → 60+
  fps on a 2960×1848 tablet); launcher option for full resolution.
- Reliable finger drags (cats, items, collars), first tap previews / second tap confirms.
- Relaunching from the home screen returns to the running game.
- Short-lived game threads free their memory.
- Lifter: functions after `ret`/`int3` padding are found (fixed a crash in the first battle).

## 0.1.0
- First Android build: boot, menus, saves, map, first battle; low-memory profile and memfd arena so
  the game stays under vendor memory limits; GLSL 150 → ESSL translation; DXT decode; touch → mouse.
