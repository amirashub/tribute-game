# Tribute — COE 421L game controller

Java controller for **Tribute**, a one-room Hunger Games-style arena game:
LilyPad armbands, IR and RFID-tagged weapon props, RFID stations, and a ZigBee
network, all run by this program on a laptop.

## Run it

1. In Eclipse: **File > Import > Maven > Existing Maven Projects**, choose this folder.
   Eclipse downloads the two libraries (jSerialComm, JUnit) automatically.
2. Open `src/main/java/edu/aus/tribute/app/TributeApp.java` and **Run As > Java Application**.
3. Two windows open:
   - **Gamemaker dashboard**: press **Start match**.
   - **Hardware simulator**: plays the part of every board. Tap weapons on armbands
     to pick them up, fire, tap weapons on stations, and watch the dashboard react.

### Using a real board

Plug the board in, then add program arguments
(**Run As > Run Configurations > Arguments**):

```
--list-ports                              # prints the serial port names, then exits
--usb /dev/cu.usbserial-XXXX POD1         # your LilyPad is POD1; everything else stays simulated
--usb /dev/cu.usbserial-AAAA POD1 --usb /dev/cu.usbmodem-BBBB CORNUCOPIA
```

Close the Arduino Serial Monitor first: only one program can use a port at a time.

## Tuning

- `src/main/resources/match.properties` — every game number (HP, damage, timers, hazards).
  Copy it next to the program to change values without recompiling.
- `src/main/resources/weapons.properties` — which RFID tag is which weapon. When real
  tags arrive, tap each one in the lobby; the dashboard prints `Unknown tag 04A2B91C`.
  Put that UID in the file.

## Tests

Right-click `src/test/java` > **Run As > JUnit Test** (or `mvn test`). The tests drive
the game with fake time and a fake network, so they run instantly without hardware.

## Structure

| Package | What's in it | Pattern |
|---|---|---|
| `comm` | `NodeLink` + `SimulatedLink`, `UsbLink`, `CompositeLink`, `XBeeLink` (stub until the XBees arrive), `MessageParser`, `NodeId` | — |
| `events` | Event classes, `EventBus` (one game-logic thread) | Observer |
| `state` | `GameController`, `LobbyState`, `BloodbathState`, `SurvivalState`, `GameOverState` | State |
| `weapons` | `WeaponBehavior` + gun/bow/knife/axe, `WeaponRegistry` | Strategy, Factory |
| `ammo` | `AmmoRoll`, `UniformRoll`, `WeightedRoll` | Strategy |
| `hazards` | `Hazard` + 3 hazards, `HazardStrategy` + 2 pacings, `HazardDirector` | Strategy |
| `services` | Armory, combat, Cornucopia, Cave, River, `GameClock` | — |
| `output` | `NodeCommander` (protocol), `MatchLogger` (logs/ folder) | Observer |
| `ui` | `Dashboard`, `SimulatorWindow` | — |
| `firmware/` | Arduino sketches for the Cornucopia + console and the zone stations | — |

**Threads:** serial reader (`UsbLink`), game logic (`EventBus`), scheduler (`GameClock`),
Swing UI. Only the game-logic thread changes game state; the others post events.

## Message protocol

Node → Java: `R,NAME` ready · `M,uid` tag on armband · `F` shot fired · `H,n` hit by pod n · `T,uid` tag on station

Java → node: `A,n` ammo · `C,g|y|r|b|o` HP light · `V,n` feedback · `L,0|1` trigger lock ·
`G,0|1` fog · `S,0-180` needle · `Z,n` buzzer
