/*
 *  TRIBUTE - Armband node (POD1, POD2)
 *  One sketch for both armbands.
 *
 *  What this node does
 *  - Trigger button: fires one IR shot and tells Java ("F"). Java decides
 *    whether the shot was allowed; the armband never counts ammo itself.
 *  - IR receiver: when hit by the other pod, tells Java ("H,<pod>").
 *  - RFID reader: picking up a weapon ("M,<id>").
 *  - RGB LED: green / yellow / red / blinking red shows the player's HP,
 *    and short coloured flashes are private feedback (hit, healed, denied...).
 *
 *  Message protocol
 *  Node -> Java :  R,POD1         node booted and is ready
 *                  M,<id>         a weapon card was tapped (10 hex characters)
 *                  F              the trigger was pulled
 *                  H,<pod>        hit by that pod's IR beam
 *  Java -> Node :  C,g|y|r|b|o    HP light: green, yellow, red, blinking red, off
 *                  V,<n>          feedback flash (1 hit, 2 hazard, 3 pickup,
 *                                 4 healed, 5 denied, 6 immune, 7 blocked)
 *                  A,<n>          ammo left (shown as n quick blue blinks)
 *                  L,0|1          unlock / lock the trigger
 *                  P              ping; node answers with R,POD<n>

 */

// IRremote must know which pins to use before the library is included.
#define IR_SEND_PIN      3
// We only use the NEC protocol, the same one that TV remotes use.
#define DECODE_NEC
#include <IRremote.hpp>
#include <SoftwareSerial.h>

// Which armband is this? Change before uploading to each board.
const uint8_t POD_NUMBER = 2;        // 1 or 2

// ZigBee network (must match the PC's XBee: ID 1170, MY 0, API mode)
// Addresses: 1 CORNUCOPIA, 2 CAVE, 3 RIVER, 4 POD1, 5 POD2
const char* XBEE_PAN_ID = "1170";    // group 70's lab network ID

// Pin map
// Reader SOUT -> RX (D0, the RXI pin on the FTDI header), 2400 baud
// IR LED      -> D3 (fixed by IRremote on this board; see IR_SEND_PIN above)
const uint8_t PIN_IR_IN       = 2;   // IR receiver OUT
const uint8_t PIN_RFID_ENABLE = 4;   // D4 -> reader /ENABLE (LOW = reading)
// If the RGB module's G and B wires are on each other's pads (B on D6, G on D5), set this to true.
const bool    RGB_GB_SWAPPED  = false;
const uint8_t PIN_B           = RGB_GB_SWAPPED ? 6 : 5;   // RGB blue
const uint8_t PIN_G           = RGB_GB_SWAPPED ? 5 : 6;   // RGB green
const uint8_t PIN_TRIGGER     = 7;   // push button to D7 and to -
const uint8_t PIN_R           = 9;   // RGB red
const uint8_t PIN_XBEE_RX     = 10;  // XBee TX / DOUT -> D10  (as in Lab 8)
const uint8_t PIN_XBEE_TX     = 11;  // D11 -> XBee RX / DIN   (as in Lab 8)

// Set true if your RGB module lights up when a pin is LOW (common anode).
const bool RGB_COMMON_ANODE = false;

// IR coding: every Tribute shot is NEC address 0x5A, command = the pod number.
// Anything else (a TV remote, sunlight) is ignored.
// Every shot carries this address, so a shot is not confused with any other IR signal.
const uint16_t IR_ADDRESS = 0x5A;

// Tunable settings
const unsigned long SAME_TAG_COOLDOWN_MS = 2000;  // ignore re-taps of the same card
const unsigned long READER_PAUSE_MS      = 300;   // reader off after each read
const unsigned long DEBOUNCE_MS          = 200;   // one shot per press
const unsigned long OWN_SHOT_BLIND_MS    = 300;   // ignore our own beam bouncing back
const unsigned long HP_BLINK_MS          = 300;   // blinking-red speed
const unsigned long FLASH_MS             = 250;   // one feedback flash
const bool          DEBUG                = true;  // echo activity to the Serial Monitor

// Hardware objects
SoftwareSerial xbee(PIN_XBEE_RX, PIN_XBEE_TX);   // the radio (Lab 8 wiring)
#define rfidSerial Serial                        // the reader, on the hardware RX pin

// LED state
// The HP colour letter Java last sent: g, y, r, b (blinking red) or o (off).
char          hpColour     = 'o';     // set by Java with C,<colour>
// Time of the last on/off change while blinking red.
unsigned long lastHpToggle = 0;
// Whether the blinking red is on or off right now.
bool          hpBlinkOn    = false;

// A feedback or ammo flash sits on top of the HP colour for a moment.
uint8_t       flashR = 0, flashG = 0, flashB = 0;
uint8_t       flashesLeft = 0;        // how many more on/off steps
bool          flashOn = false;
unsigned long flashUntil = 0;

// Trigger and IR state
bool          triggerLocked  = true;  // Java unlocks it when a match starts
bool          lastButton     = HIGH;  // INPUT_PULLUP: HIGH = not pressed
// When the button was last pressed. Used for the debounce.
unsigned long lastPressAt    = 0;
unsigned long blindUntil     = 0;     // ignore IR just after we fire

// RFID state
// A Parallax reader sends 12 bytes per card: 0x0A, 10 ID characters, 0x0D.
// The card ID being built: 10 characters plus an end marker.
char          rfidPacket[11];
// How many ID characters have arrived so far.
uint8_t       rfidIndex    = 0;
// True between the start byte and the stop byte of a card.
bool          rfidInPacket = false;
// The last card read. Used to ignore the same card tapped twice in a row.
char          lastUid[11]  = "";
// When that card was read.
unsigned long lastUidTime  = 0;
// The reader is switched off for a moment after every read, until this time.
unsigned long readerOffUntil = 0;

// Incoming command line buffer
// The command from Java that is being received, one character at a time.
char    cmdLine[32];
// How many characters of it have arrived.
uint8_t cmdLen = 0;

// This node's name, built once in setup(): "POD1" or "POD2".
char nodeName[6];

// RGB LED

// Drives the three colour pins, flipping the levels for a common-anode LED.
void writeRgb(uint8_t r, uint8_t g, uint8_t b) {
  analogWrite(PIN_R, RGB_COMMON_ANODE ? 255 - r : r);
  analogWrite(PIN_G, RGB_COMMON_ANODE ? 255 - g : g);
  analogWrite(PIN_B, RGB_COMMON_ANODE ? 255 - b : b);
}

// Start a flash: n on/off steps in one colour, on top of the HP light.
void startFlash(uint8_t r, uint8_t g, uint8_t b, uint8_t times) {
  flashR = r; flashG = g; flashB = b;
  flashesLeft = times * 2;          // each flash is one on step and one off step
  flashOn = false;                  // updateLed() turns it on straight away
  flashUntil = 0;
}

// The colour the HP light should be right now.
void hpColourNow(uint8_t* r, uint8_t* g, uint8_t* b) {
  *r = 0; *g = 0; *b = 0;
  switch (hpColour) {
    case 'g': *g = 255; break;
    case 'y': *r = 255; *g = 140; break;
    case 'r': *r = 255; break;
    case 'b':                         // blinking red: low HP
      if (hpBlinkOn) *r = 255;
      break;
    default:  break;                  // 'o': off
  }
}

// Called every loop: runs any flash, otherwise shows the HP colour.
void updateLed() {
  unsigned long now = millis();

  // Blinking red: flip it on or off every 300 ms.
  if (hpColour == 'b' && now - lastHpToggle >= HP_BLINK_MS) {
    lastHpToggle = now;
    hpBlinkOn = !hpBlinkOn;
  }

  // A flash is running: step it on or off. While it is on, it is shown instead of the HP colour.
  if (flashesLeft > 0) {
    if ((long)(now - flashUntil) >= 0) {       // time for the next step
      flashOn = !flashOn;
      flashesLeft--;
      flashUntil = now + FLASH_MS;
    }
    if (flashOn) {
      writeRgb(flashR, flashG, flashB);
      return;
    }
  }

  // No flash is on, so show the HP colour.
  uint8_t r, g, b;
  hpColourNow(&r, &g, &b);
  writeRgb(r, g, b);
}

// Outgoing messages

// Send one protocol line to Java, e.g. sendLine("H", "2").
void sendLine(const char* type, const char* value) {
  xbee.print(type);
  if (value != nullptr) {
    xbee.print(',');
    xbee.print(value);
  }
  xbee.print('\n');  // '\n' only, no '\r', keeps Java parsing simple

  if (DEBUG) {
    Serial.print(F("-> "));
    Serial.print(type);
    if (value != nullptr) { Serial.print(','); Serial.print(value); }
    Serial.println();
  }
}

// Diagnostic line for the Serial Monitor only.
void debugLine(const __FlashStringHelper* text) {
  if (DEBUG) Serial.println(text);
}

// Incoming commands

// The flash colour and count for one feedback code (see Feedback.java).
void feedbackFlash(int code) {
  switch (code) {
    case 1: startFlash(255, 0,   0,   3); break;  // HIT: three red flashes
    case 2: startFlash(255, 90,  0,   2); break;  // HAZARD: orange
    case 3: startFlash(0,   0,   255, 2); break;  // PICKUP: blue
    case 4: startFlash(0,   255, 120, 2); break;  // HEALED: green
    case 5: startFlash(255, 0,   120, 2); break;  // DENIED: pink
    case 6: startFlash(0,   180, 255, 2); break;  // IMMUNE: cyan
    case 7: startFlash(255, 255, 0,   2); break;  // BLOCKED: yellow
    default: break;
  }
}

// Act on one complete command line such as "C,g".
void handleCommand(const char* cmd) {
  if (DEBUG) { Serial.print(F("<- ")); Serial.println(cmd); }

  if (cmd[0] == 'P' && cmd[1] == '\0') {        // ping
    sendLine("R", nodeName);
    return;
  }
  if (cmd[0] == '\0' || cmd[1] != ',') return;  // malformed: ignore

  const char* value = cmd + 2;
  switch (cmd[0]) {
    case 'C':                                   // HP light colour
      hpColour = value[0];
      break;
    case 'V':                                   // private feedback
      feedbackFlash(atoi(value));
      break;
    case 'A': {                                 // ammo: that many blue blinks
      int shots = atoi(value);
      if (shots > 0) startFlash(0, 0, 255, shots > 6 ? 6 : shots);
      break;
    }
    case 'L':                                   // lock / unlock the trigger
      triggerLocked = (atoi(value) == 1);
      break;
    default:
      break;
  }
}

// Collect characters from the XBee until '\n', then run the command.
void readCommands() {
  while (xbee.available()) {
    char c = xbee.read();
    if (c == '\r') continue;
    if (c == '\n') {
      cmdLine[cmdLen] = '\0';
      if (cmdLen > 0) handleCommand(cmdLine);
      cmdLen = 0;
    } else if (cmdLen < sizeof(cmdLine) - 1) {
      cmdLine[cmdLen++] = c;
    } else {
      cmdLen = 0;  // line too long: drop it rather than overflow
    }
  }
}

// Trigger and IR

/*
 * Fires one coded shot and reports it. Java holds the ammo count, so the
 * armband asks every time and lets Java refuse.
 */
void fireShot() {
  // Send the IR shot: our fixed address, with our pod number as the command.
  IrSender.sendNEC(IR_ADDRESS, POD_NUMBER, 0);
  blindUntil = millis() + OWN_SHOT_BLIND_MS;   // don't "hit" ourselves
  sendLine("F", nullptr);
}

// Called every loop: one shot per press, with a short debounce.
void pollTrigger() {
  bool button = digitalRead(PIN_TRIGGER);      // LOW while pressed
  unsigned long now = millis();

  // The button was just pressed (it changed from not pressed to pressed).
  if (lastButton == HIGH && button == LOW && now - lastPressAt > DEBOUNCE_MS) {
    lastPressAt = now;
    if (triggerLocked) {
      startFlash(255, 0, 120, 1);              // locked: one pink blink
    } else {
      fireShot();
    }
  }
  lastButton = button;
}

// Called every loop: reports a hit when the other pod's beam arrives.
void pollIr() {
  // Nothing received yet, so there is nothing to do.
  if (!IrReceiver.decode()) {
    return;
  }
  // Read what the IR receiver got.
  uint16_t address = IrReceiver.decodedIRData.address;
  uint16_t command = IrReceiver.decodedIRData.command;
  bool repeat = IrReceiver.decodedIRData.flags & IRDATA_FLAGS_IS_REPEAT;
  IrReceiver.resume();                         // ready for the next beam

  if (repeat || address != IR_ADDRESS) {
    return;                                    // not a Tribute shot
  }
  if (command == POD_NUMBER) {
    return;                                    // our own beam bouncing back
  }
  if ((long)(millis() - blindUntil) < 0) {
    return;                                    // too soon after our own shot
  }

  char podText[2] = { (char)('0' + command), '\0' };
  sendLine("H", podText);                      // Java works out the damage
}

// RFID (Parallax 125 kHz serial reader)

// True for 0-9 and A-F: the only characters a valid card ID contains.
bool isHexChar(char c) {
  return (c >= '0' && c <= '9') || (c >= 'A' && c <= 'F');
}

// A full, valid card ID arrived: report it unless it is a repeat.
void onCardRead(const char* id) {
  // The same card read again within 2 seconds is ignored. A different card, or the same one later, is reported.
  bool sameTag   = strcmp(id, lastUid) == 0;
  bool tooRecent = millis() - lastUidTime < SAME_TAG_COOLDOWN_MS;

  if (!(sameTag && tooRecent)) {
    sendLine("M", id);
    strcpy(lastUid, id);
  }
  lastUidTime = millis();

  digitalWrite(PIN_RFID_ENABLE, HIGH);         // one tap, one read
  readerOffUntil = millis() + READER_PAUSE_MS;
}

// Called every loop: assembles the reader's 12-byte packets.
void pollRfid() {
  // The reader's pause is over: switch it back on.
  if (readerOffUntil != 0 && (long)(millis() - readerOffUntil) >= 0) {
    readerOffUntil = 0;
    digitalWrite(PIN_RFID_ENABLE, LOW);
  }

  // Read the card bytes as they arrive.
  while (rfidSerial.available()) {
    char c = rfidSerial.read();
    if (c == 0x0A) {                           // start byte
      rfidInPacket = true;
      rfidIndex = 0;
    } else if (!rfidInPacket) {
      // noise between packets: ignore
    } else if (c == 0x0D) {                    // stop byte
      rfidInPacket = false;
      if (rfidIndex == 10) {
        rfidPacket[10] = '\0';
        onCardRead(rfidPacket);
      }
    } else if (rfidIndex < 10 && isHexChar(toupper(c))) {
      rfidPacket[rfidIndex++] = toupper(c);
    } else {
      rfidInPacket = false;                    // wrong length or character
    }
  }
}

// XBee setup (Series 1 / 802.15.4)
// Every boot, the sketch gives its XBee the game's network settings using
// AT commands. Nothing is saved to the XBee (no ATWR): the settings are
// simply applied again at every boot.

// Waits for the XBee to answer "OK\r".
bool xbeeWaitOk(unsigned long timeoutMs) {
  unsigned long start = millis();
  char last[3] = {0, 0, 0};
  while (millis() - start < timeoutMs) {
    if (xbee.available()) {
      last[0] = last[1];
      last[1] = last[2];
      last[2] = xbee.read();
      if (last[0] == 'O' && last[1] == 'K' && last[2] == '\r') return true;
    }
  }
  return false;
}

// Sends one AT command such as "ATMY4" and waits for OK.
bool xbeeCommand(const char* cmd, const char* value) {
  xbee.print(cmd);
  if (value != nullptr) xbee.print(value);
  xbee.print('\r');
  return xbeeWaitOk(1000);
}

// Channel, network ID, MAC mode + this node's address; we always send to the PC (address 0).
bool configureXBee(const char* myAddress) {
  delay(1100);                          // XBee needs 1 s of silence before "+++"
  while (xbee.available()) xbee.read(); // throw away anything left over
  xbee.print("+++");                    // enter command mode (no line ending)
  if (!xbeeWaitOk(2500)) return false;  // ...and 1 s of silence after, then "OK"
  bool ok = xbeeCommand("ATCH", "C")      // same radio channel as the PC's XBee
         && xbeeCommand("ATID", XBEE_PAN_ID)
         && xbeeCommand("ATMM", "0")      // 802.15.4 + MaxStream header with ACKs
         && xbeeCommand("ATA1", "0")      // don't wait to associate with a coordinator
         && xbeeCommand("ATMY", myAddress)
         && xbeeCommand("ATDH", "0")
         && xbeeCommand("ATDL", "0");   // destination = the PC's XBee (MY 0)
  xbeeCommand("ATCN", nullptr);         // leave command mode
  return ok;
}

// Setup and main loop

void setup() {
  pinMode(PIN_R, OUTPUT);
  pinMode(PIN_G, OUTPUT);
  pinMode(PIN_B, OUTPUT);
  writeRgb(0, 0, 0);
  pinMode(PIN_TRIGGER, INPUT_PULLUP);   // button to - needs no resistor
  pinMode(PIN_RFID_ENABLE, OUTPUT);
  digitalWrite(PIN_RFID_ENABLE, HIGH);  // reader off until setup is done

  strcpy(nodeName, "POD");              // "POD1" or "POD2"
  nodeName[3] = (char)('0' + POD_NUMBER);
  nodeName[4] = '\0';

  xbee.begin(9600);        // must match the XBee's BD setting (as in Lab 8)
  rfidSerial.begin(2400);  // the Parallax reader's fixed speed

  // Start the IR sender and the IR receiver.
  IrSender.begin(IR_SEND_PIN);
  IrReceiver.begin(PIN_IR_IN, DISABLE_LED_FEEDBACK);

  // Each pod needs its own radio address: POD1 is 4 and POD2 is 5.
  const char* myAddress = (POD_NUMBER == 2) ? "5" : "4";
  // Set up the radio, then say hello to Java with R,POD1 or R,POD2.
  bool radioOk = configureXBee(myAddress);
  sendLine("R", nodeName);
  if (radioOk) debugLine(F("XBee setup OK"));
  else         debugLine(F("XBee setup FAILED - check XBee wiring (10/11) and power"));

  // Boot signal: one long green glow = XBee OK, three red blinks = no answer.
  // (delay() is fine here: it runs once, before the game loop starts.)
  if (radioOk) {
    writeRgb(0, 255, 0); delay(800); writeRgb(0, 0, 0);
  } else {
    for (int i = 0; i < 3; i++) {
      writeRgb(255, 0, 0); delay(400);
      writeRgb(0, 0, 0);   delay(400);
    }
  }

  digitalWrite(PIN_RFID_ENABLE, LOW);   // start reading (reader LED turns red)
}

void loop() {
  // Nothing here blocks, so no shot, hit or card read is ever missed.
  readCommands();   // commands from Java
  pollTrigger();    // the trigger button
  pollIr();         // incoming shots
  pollRfid();       // weapon pickups
  updateLed();      // HP colour and feedback flashes
}
