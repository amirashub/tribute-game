/*
 * ============================================================================
 *  TRIBUTE - Zone Station node (Cave, River)
 * ============================================================================
 *  Board : LilyPad Arduino (3V from 2xAA) or Arduino Uno R3
 *  Radio : XBee ZigBee (S2/S2C) in AT (transparent) mode, router role,
 *          DH/DL = 0 so everything we print goes to the PC coordinator.
 *
 *  One sketch for both stations. Before uploading, set STATION_NAME
 *  below to "CAVE" or "RIVER". Nothing else changes.
 *
 *  What this node does
 *  -------------------
 *  Reads a weapon's RFID tag and reports it to Java as "T,<uid>".
 *  Java applies the zone's effect (Cave: ranged immunity, River: healing)
 *  and gives feedback through the player's own pod.
 *  A white LED flashes on every read, and blinks continuously while
 *  Java says this station is covered by the Poison fog hazard.
 *
 *  Message protocol (text lines ending in '\n')
 *  --------------------------------------------
 *  Node -> Java :  R,<STATION_NAME>   node booted and is ready
 *                  T,<uid>            a tag was scanned, uid in hex
 *  Java -> Node :  G,1 / G,0          Poison fog on / off (LED blinks)
 *                  P                  ping; node answers with R,<STATION_NAME>
 *
 *  The same commands can be typed into the Arduino Serial Monitor
 *  (9600 baud, "Newline") to test the node without Java or XBee.
 *
 *  Libraries: MFRC522 (GithubCommunity), SoftwareSerial, SPI
 * ============================================================================
 */

#include <SPI.h>
#include <MFRC522.h>
#include <SoftwareSerial.h>

// ----------------------------------------------------------------------------
// Which station is this? Change before uploading to each board.
// ----------------------------------------------------------------------------
const char* STATION_NAME = "CAVE";   // "CAVE" or "RIVER"

// ----------------------------------------------------------------------------
// Pin map (same RFID and XBee wiring as the Cornucopia)
// ----------------------------------------------------------------------------
const uint8_t PIN_XBEE_RX  = 2;   // XBee DOUT  -> D2
const uint8_t PIN_XBEE_TX  = 3;   // D3 -> XBee DIN (via 1k/2k divider on a 5V Uno only)
const uint8_t PIN_LED      = 6;   // LilyPad LED (built-in resistor)
const uint8_t PIN_RFID_RST = 7;   // RC522 RST
const uint8_t PIN_RFID_SS  = 10;  // RC522 SDA/SS (D11-D13 are SPI)

// ----------------------------------------------------------------------------
// Tunable settings
// ----------------------------------------------------------------------------
const unsigned long RFID_POLL_MS         = 50;    // how often we look for a tag
const unsigned long SAME_TAG_COOLDOWN_MS = 2000;  // ignore re-taps of same tag
const unsigned long READ_FLASH_MS        = 300;   // LED flash after a good read
const unsigned long FOG_BLINK_MS         = 250;   // LED blink speed during fog
const bool          DEBUG                = true;  // echo activity to USB serial

// ----------------------------------------------------------------------------
// Hardware objects
// ----------------------------------------------------------------------------
SoftwareSerial xbee(PIN_XBEE_RX, PIN_XBEE_TX);
MFRC522        rfid(PIN_RFID_SS, PIN_RFID_RST);

// ----------------------------------------------------------------------------
// LED state
// ----------------------------------------------------------------------------
bool          fogActive     = false;  // set by Java with G,1 / G,0
unsigned long flashUntil    = 0;      // LED stays on until this time after a read
unsigned long lastFogToggle = 0;
bool          fogBlinkOn    = false;

// ----------------------------------------------------------------------------
// RFID state
// ----------------------------------------------------------------------------
char          lastUid[21] = "";
unsigned long lastUidTime = 0;
unsigned long lastPoll    = 0;

// ----------------------------------------------------------------------------
// Incoming line buffers (one for XBee, one for USB test commands)
// ----------------------------------------------------------------------------
struct LineBuffer {
  char    data[32];
  uint8_t len;
};
LineBuffer xbeeIn = {{0}, 0};
LineBuffer usbIn  = {{0}, 0};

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

/** Send one protocol line to Java (and echo it to USB when debugging). */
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

// ============================================================================
// Incoming commands
// ============================================================================

/** Act on one complete command line such as "G,1". */
void handleCommand(const char* cmd) {
  if (DEBUG) { Serial.print(F("<- ")); Serial.println(cmd); }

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

/** Collect characters from a stream until '\n', then run the command. */
void readLines(Stream& in, LineBuffer& buf) {
  while (in.available()) {
    char c = in.read();
    if (c == '\r') continue;
    if (c == '\n') {
      buf.data[buf.len] = '\0';
      if (buf.len > 0) handleCommand(buf.data);
      buf.len = 0;
    } else if (buf.len < sizeof(buf.data) - 1) {
      buf.data[buf.len++] = c;
    } else {
      buf.len = 0;  // line too long: drop it rather than overflow
    }
  }
}

// ============================================================================
// RFID
// ============================================================================

/** Convert the tag UID bytes to an uppercase hex string, e.g. "04A2B91C". */
void uidToHex(const MFRC522::Uid& uid, char* out) {
  static const char HEX_DIGITS[] = "0123456789ABCDEF";
  uint8_t n = 0;
  for (byte i = 0; i < uid.size && i < 10; i++) {
    out[n++] = HEX_DIGITS[uid.uidByte[i] >> 4];
    out[n++] = HEX_DIGITS[uid.uidByte[i] & 0x0F];
  }
  out[n] = '\0';
}

/** Look for a tag; if a new one is present, report it to Java. */
void pollRfid() {
  if (millis() - lastPoll < RFID_POLL_MS) return;
  lastPoll = millis();

  if (!rfid.PICC_IsNewCardPresent()) return;
  if (!rfid.PICC_ReadCardSerial())   return;

  char uid[21];
  uidToHex(rfid.uid, uid);

  bool sameTag   = strcmp(uid, lastUid) == 0;
  bool tooRecent = millis() - lastUidTime < SAME_TAG_COOLDOWN_MS;

  if (!(sameTag && tooRecent)) {
    sendLine("T", uid);
    flashLed();                 // instant local "got it" feedback
    strcpy(lastUid, uid);
  }
  lastUidTime = millis();

  // Put the tag to sleep so it is not re-read until it leaves the field.
  rfid.PICC_HaltA();
  rfid.PCD_StopCrypto1();
}

// ============================================================================
// Setup and main loop
// ============================================================================

void setup() {
  pinMode(PIN_LED, OUTPUT);
  digitalWrite(PIN_LED, LOW);

  Serial.begin(9600);   // USB, for debugging and manual test commands
  xbee.begin(9600);     // must match the XBee's BD setting

  SPI.begin();
  rfid.PCD_Init();

  // Wiring check: a healthy RC522 reports version 0x91 or 0x92.
  byte version = rfid.PCD_ReadRegister(MFRC522::VersionReg);
  bool readerOk = (version != 0x00 && version != 0xFF);
  if (DEBUG) {
    Serial.print(STATION_NAME);
    Serial.print(F(" - RC522 version: 0x"));
    Serial.println(version, HEX);
  }

  // Boot signal on the LED: one long glow = OK, five fast blinks = check wiring.
  if (readerOk) {
    digitalWrite(PIN_LED, HIGH); delay(800); digitalWrite(PIN_LED, LOW);
  } else {
    for (int i = 0; i < 5; i++) {
      digitalWrite(PIN_LED, HIGH); delay(100);
      digitalWrite(PIN_LED, LOW);  delay(100);
    }
  }
  // (delay() is fine here: it runs once, before the game loop starts.)

  sendLine("R", STATION_NAME);
}

void loop() {
  // Nothing here blocks, so a tap is never missed.
  readLines(xbee, xbeeIn);    // commands from Java
  readLines(Serial, usbIn);   // commands typed in Serial Monitor (testing)
  pollRfid();                 // tag scans
  updateLed();                // read flash / fog blink
}
