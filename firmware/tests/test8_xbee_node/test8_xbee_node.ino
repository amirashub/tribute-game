/*
 * ============================================================================
 *  TRIBUTE - Zone Station node (Cave, River)
 * ============================================================================
 *  Board : LilyPad Arduino, powered at 5V (power bank or 5V supply), because
 *          the RFID reader needs 4.5-5.5V.
 *  RFID  : Parallax 125 kHz RFID Card Reader (Serial, #28140).
 *  Radio : XBee Series 1 (802.15.4) in transparent mode on the hardware
 *          serial pins (RX/TX). The sketch sets its address (CAVE = MY 2,
 *          RIVER = MY 3) and destination (the PC) at every boot.
 *
 *  One sketch for both stations. Before uploading, set STATION_NAME
 *  below to "CAVE" or "RIVER". Nothing else changes.
 *
 *  What this node does
 *  -------------------
 *  Reads a weapon's RFID card and reports it to Java as "T,<id>".
 *  Java applies the zone's effect (Cave: ranged immunity, River: healing)
 *  and gives feedback through the player's own armband.
 *  An LED flashes on every read, and blinks continuously while Java says
 *  this station is covered by the Poison fog hazard.
 *
 *  Message protocol (text lines ending in '\n')
 *  --------------------------------------------
 *  Node -> Java :  R,<STATION_NAME>   node booted and is ready
 *                  T,<id>             a card was read (10 hex characters)
 *  Java -> Node :  G,1 / G,0          Poison fog on / off (LED blinks)
 *                  P                  ping; node answers with R,<STATION_NAME>
 *
 *  Testing without the XBee: take the XBee off, plug in the FTDI, open the
 *  Serial Monitor at 9600 baud with "Newline". You see exactly what Java
 *  would receive, and you can type the commands above.
 *  (The first ~5 s after reset the sketch tries to set up the XBee and
 *  prints "+++"; that is expected when no XBee is plugged in.)
 *
 *  IMPORTANT: unplug the XBee before uploading. It shares the RX/TX pins
 *  with the FTDI, and the FTDI's 5V would also reach it.
 *
 *  Libraries: SoftwareSerial (built in)
 * ============================================================================
 */

#include <SoftwareSerial.h>

// ----------------------------------------------------------------------------
// Which station is this? Change before uploading to each board.
// ----------------------------------------------------------------------------
const char* STATION_NAME = "CAVE";   // "CAVE" or "RIVER"

// ----------------------------------------------------------------------------
// ZigBee network (must match the PC's XBee: ID 1170, MY 0, API mode)
// Addresses: 1 CORNUCOPIA, 2 CAVE, 3 RIVER, 4 POD1, 5 POD2
// ----------------------------------------------------------------------------
const char* XBEE_PAN_ID = "1170";   // group 70's lab network ID

// ----------------------------------------------------------------------------
// Pin map
// ----------------------------------------------------------------------------
//  D0 (RX)  <- XBee DOUT
//  D1 (TX)  -> XBee DIN (through a 1k/2k divider if the XBee board has no
//              level shifting: the LilyPad runs at 5V here, the XBee at 3.3V)
const uint8_t PIN_RFID_SOUT   = 2;   // reader SOUT  -> D2 (2400 baud serial in)
const uint8_t PIN_RFID_ENABLE = 3;   // D3 -> reader /ENABLE (LOW = reading)
const uint8_t PIN_LED         = 6;   // station LED (LilyPad LED has its resistor built in)
const uint8_t PIN_UNUSED_TX   = 7;   // SoftwareSerial needs a TX pin; leave D7 unconnected

// ----------------------------------------------------------------------------
// Tunable settings
// ----------------------------------------------------------------------------
const unsigned long SAME_TAG_COOLDOWN_MS = 2000;   // ignore re-taps of the same card
const unsigned long READER_PAUSE_MS      = 300;    // reader off after each read
const unsigned long READ_FLASH_MS        = 300;    // LED flash after a good read
const unsigned long FOG_BLINK_MS         = 250;    // LED blink speed during fog
const bool          DEBUG                = false;  // true: extra "# ..." lines (Java ignores them)

// ----------------------------------------------------------------------------
// Hardware objects
// ----------------------------------------------------------------------------
#define xbee Serial                                      // the XBee is on the hardware serial pins
SoftwareSerial rfidSerial(PIN_RFID_SOUT, PIN_UNUSED_TX); // the reader only talks, never listens

// ----------------------------------------------------------------------------
// LED state
// ----------------------------------------------------------------------------
bool          fogActive     = false;  // set by Java with G,1 / G,0
unsigned long flashUntil    = 0;      // LED stays on until this time after a read
unsigned long lastFogToggle = 0;
bool          fogBlinkOn    = false;

// ----------------------------------------------------------------------------
// RFID state
// A Parallax reader sends 12 bytes per card: 0x0A, 10 ID characters, 0x0D.
// ----------------------------------------------------------------------------
char          rfidPacket[11];          // the 10 ID characters + '\0'
uint8_t       rfidIndex    = 0;
bool          rfidInPacket = false;
char          lastUid[11]  = "";
unsigned long lastUidTime  = 0;
unsigned long readerOffUntil = 0;      // reader paused after a read until this time

// ----------------------------------------------------------------------------
// Incoming command line buffer
// ----------------------------------------------------------------------------
char    cmdLine[32];
uint8_t cmdLen = 0;

// ============================================================================
// LED
// ============================================================================

/** Light the LED for a short moment to confirm a read. */
void flashLed() {
  flashUntil = millis() + READ_FLASH_MS;
}

/**
 * Called every loop. Priority: a read flash wins, then fog blinking,
 * otherwise the LED is off.
 */
void updateLed() {
  unsigned long now = millis();

  if ((long)(flashUntil - now) > 0) {      // still inside a read flash
    digitalWrite(PIN_LED, HIGH);
    return;
  }

  if (fogActive) {                          // blink while fogged
    if (now - lastFogToggle >= FOG_BLINK_MS) {
      lastFogToggle = now;
      fogBlinkOn = !fogBlinkOn;
    }
    digitalWrite(PIN_LED, fogBlinkOn ? HIGH : LOW);
    return;
  }

  digitalWrite(PIN_LED, LOW);
}

// ============================================================================
// Outgoing messages
// ============================================================================

/** Send one protocol line to Java, e.g. sendLine("T", "0F0184F07A"). */
void sendLine(const char* type, const char* value) {
  xbee.print(type);
  if (value != nullptr) {
    xbee.print(',');
    xbee.print(value);
  }
  xbee.print('\n');  // '\n' only, no '\r', keeps Java parsing simple
}

/** Optional diagnostic line. Starts with '#', so Java's parser ignores it. */
void debugLine(const __FlashStringHelper* text) {
  if (!DEBUG) return;
  xbee.print(F("# "));
  xbee.println(text);
}

// ============================================================================
// Incoming commands
// ============================================================================

/** Act on one complete command line such as "G,1". */
void handleCommand(const char* cmd) {
  if (cmd[0] == 'P' && cmd[1] == '\0') {   // ping
    sendLine("R", STATION_NAME);
    return;
  }
  if (cmd[0] == '\0' || cmd[1] != ',') return;  // malformed: ignore

  int value = atoi(cmd + 2);
  switch (cmd[0]) {
    case 'G': fogActive = (value == 1); break;
    default:  break;
  }
}

/** Collect characters until '\n', then run the command. */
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

// ============================================================================
// RFID (Parallax 125 kHz serial reader)
// ============================================================================

/** True for 0-9 and A-F: the only characters a valid card ID contains. */
bool isHexChar(char c) {
  return (c >= '0' && c <= '9') || (c >= 'A' && c <= 'F');
}

/** A full, valid card ID arrived: report it unless it is a repeat. */
void onCardRead(const char* id) {
  bool sameTag   = strcmp(id, lastUid) == 0;
  bool tooRecent = millis() - lastUidTime < SAME_TAG_COOLDOWN_MS;

  if (!(sameTag && tooRecent)) {
    sendLine("T", id);
    flashLed();                 // instant local "got it" feedback
    strcpy(lastUid, id);
  }
  lastUidTime = millis();

  // The reader keeps sending while the card stays on it. Switch it off
  // briefly: this also stops it blocking incoming XBee commands.
  digitalWrite(PIN_RFID_ENABLE, HIGH);
  readerOffUntil = millis() + READER_PAUSE_MS;
}

/** Called every loop: assembles the reader's 12-byte packets. */
void pollRfid() {
  // Turn the reader back on after its pause
  if (readerOffUntil != 0 && (long)(millis() - readerOffUntil) >= 0) {
    readerOffUntil = 0;
    digitalWrite(PIN_RFID_ENABLE, LOW);
  }

  while (rfidSerial.available()) {
    char c = rfidSerial.read();
    if (c == 0x0A) {                       // start byte: begin a new packet
      rfidInPacket = true;
      rfidIndex = 0;
    } else if (!rfidInPacket) {
      // noise between packets: ignore
    } else if (c == 0x0D) {                // stop byte: packet complete?
      rfidInPacket = false;
      if (rfidIndex == 10) {
        rfidPacket[10] = '\0';
        onCardRead(rfidPacket);
      }
    } else if (rfidIndex < 10 && isHexChar(toupper(c))) {
      rfidPacket[rfidIndex++] = toupper(c);
    } else {
      rfidInPacket = false;                // wrong length or character: drop it
    }
  }
}

// ============================================================================
// XBee setup (Series 1 / 802.15.4)
// Every boot, the sketch gives its XBee the game's network settings using
// AT commands, so no XCTU is needed for the nodes. Nothing is saved to the
// XBee (no ATWR): the settings are simply applied again at every boot.
// ============================================================================

/** Waits for the XBee to answer "OK\r". */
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

/** Sends one AT command such as "ATMY2" and waits for OK. */
bool xbeeCommand(const char* cmd, const char* value) {
  xbee.print(cmd);
  if (value != nullptr) xbee.print(value);
  xbee.print('\r');
  return xbeeWaitOk(1000);
}

/** Channel, network ID, MAC mode + this node's address; everything we send goes to the PC (address 0). */
bool configureXBee(const char* myAddress) {
  delay(1100);                          // XBee needs 1 s of silence before "+++"
  while (xbee.available()) xbee.read(); // throw away anything left over
  xbee.print("+++");                    // enter command mode (no line ending)
  if (!xbeeWaitOk(2500)) return false;  // ...and 1 s of silence after, then "OK"
  bool ok = xbeeCommand("ATCH", "C")      // same radio channel as the PC's XBee
         && xbeeCommand("ATID", XBEE_PAN_ID)
         && xbeeCommand("ATMM", "0")      // 802.15.4 + MaxStream header with ACKs (lab kits vary)
         && xbeeCommand("ATA1", "0")      // don't wait to associate with a coordinator
         && xbeeCommand("ATMY", myAddress)
         && xbeeCommand("ATDH", "0")
         && xbeeCommand("ATDL", "0");   // destination = the PC's XBee (MY 0)
  xbeeCommand("ATCN", nullptr);         // leave command mode
  return ok;
}

// ============================================================================
// Setup and main loop
// ============================================================================

void setup() {
  pinMode(PIN_LED, OUTPUT);
  digitalWrite(PIN_LED, LOW);
  pinMode(PIN_RFID_ENABLE, OUTPUT);
  digitalWrite(PIN_RFID_ENABLE, HIGH);  // reader off until setup is done

  xbee.begin(9600);        // must match the XBee's BD setting
  rfidSerial.begin(2400);  // the Parallax reader's fixed speed

  const char* myAddress = (strcmp(STATION_NAME, "RIVER") == 0) ? "3" : "2";
  bool radioOk = configureXBee(myAddress);
  xbee.print('\n');                    // end any half line (e.g. "+++" when no XBee answered)
  sendLine("R", STATION_NAME);
  if (radioOk) debugLine(F("XBee setup OK"));
  else         debugLine(F("XBee setup FAILED (fine if testing over FTDI)"));

  // Boot signal on the LED: one long glow = XBee OK, three slow blinks = no XBee answer.
  // (delay() is fine here: it runs once, before the game loop starts.)
  if (radioOk) {
    digitalWrite(PIN_LED, HIGH); delay(800); digitalWrite(PIN_LED, LOW);
  } else {
    for (int i = 0; i < 3; i++) {
      digitalWrite(PIN_LED, HIGH); delay(400);
      digitalWrite(PIN_LED, LOW);  delay(400);
    }
  }

  digitalWrite(PIN_RFID_ENABLE, LOW);   // start reading (reader LED turns red)
}

void loop() {
  // Nothing here blocks, so a card read is never missed.
  readCommands();   // commands from Java (or typed in the Serial Monitor)
  pollRfid();       // card reads
  updateLed();      // read flash / fog blink
}
