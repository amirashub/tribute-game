/*
 * ============================================================================
 *  TRIBUTE - Cornucopia + Gamemaker Console node
 * ============================================================================
 *  Board : Arduino Uno R3 (ATmega328P, 5V, 16 MHz)
 *  Radio : XBee ZigBee (S2/S2C) in AT (transparent) mode, router role,
 *          DH/DL = 0 so everything we print goes to the PC coordinator.
 *
 *  What this node does
 *  -------------------
 *  1. Cornucopia: reads a Tribute's RFID tag and reports it to Java
 *     as "T,<uid>". Java decides whether a weapon is granted.
 *  2. Console:    drives the countdown needle (servo) and the buzzer when
 *     Java tells it to.
 *
 *  Message protocol (text lines ending in '\n')
 *  --------------------------------------------
 *  Node -> Java :  R,CORNUCOPIA     node booted and is ready
 *                  T,<uid>          a tag was scanned, uid in hex
 *  Java -> Node :  S,<angle>        move needle to 0..180 (180 = full time)
 *                  Z,<pattern>      play buzzer pattern (see table below)
 *                  P                ping; node answers with R,CORNUCOPIA
 *
 *  The same commands can be typed into the Arduino Serial Monitor
 *  (9600 baud, "Newline") to test the node without Java or XBee.
 *
 *  Libraries: MFRC522 (GithubCommunity), Servo, SoftwareSerial, SPI
 * ============================================================================
 */

#include <SPI.h>
#include <MFRC522.h>
#include <Servo.h>
#include <SoftwareSerial.h>

// ----------------------------------------------------------------------------
// Pin map (see wiring table in the build reference)
// ----------------------------------------------------------------------------
const uint8_t PIN_XBEE_RX  = 2;   // XBee DOUT  -> Uno D2
const uint8_t PIN_XBEE_TX  = 3;   // Uno D3 -> 1k/2k divider -> XBee DIN
const uint8_t PIN_BUZZER   = 4;   // active buzzer signal
const uint8_t PIN_SERVO    = 5;   // servo signal (orange wire)
const uint8_t PIN_RFID_RST = 7;   // RC522 RST
const uint8_t PIN_RFID_SS  = 10;  // RC522 SDA/SS (D11-D13 are SPI)

// ----------------------------------------------------------------------------
// Tunable settings
// ----------------------------------------------------------------------------
const char*         NODE_NAME            = "CORNUCOPIA";
const unsigned long RFID_POLL_MS         = 50;    // how often we look for a tag
const unsigned long SAME_TAG_COOLDOWN_MS = 2000;  // ignore re-taps of same tag
const unsigned long SERVO_STEP_MS        = 15;    // needle speed (ms per degree)
const bool          DEBUG                = true;  // echo activity to USB serial

// ----------------------------------------------------------------------------
// Hardware objects
// ----------------------------------------------------------------------------
SoftwareSerial xbee(PIN_XBEE_RX, PIN_XBEE_TX);
MFRC522        rfid(PIN_RFID_SS, PIN_RFID_RST);
Servo          needle;

#define LEN(a) (sizeof(a) / sizeof((a)[0]))

// ----------------------------------------------------------------------------
// Buzzer patterns
// Each array lists durations in ms, alternating ON, OFF, ON, OFF ...
// starting with ON. Played without delay() so RFID keeps working meanwhile.
// ----------------------------------------------------------------------------
const uint16_t P_CHIRP[]   = {60};                                  // tag read
const uint16_t P_HAZARD[]  = {150, 100, 150, 100, 150, 100, 150};   // Z,1
const uint16_t P_CANNON[]  = {900};                                 // Z,2
const uint16_t P_REFRESH[] = {80, 80, 80, 80, 80, 80, 300};         // Z,3
const uint16_t P_GRANTED[] = {80, 60, 200};                         // Z,4
const uint16_t P_DENIED[]  = {400, 150, 400};                       // Z,5

const uint16_t* patSteps     = nullptr;  // pattern currently playing
uint8_t         patLen       = 0;
uint8_t         patIdx       = 0;
unsigned long   patStepStart = 0;

// ----------------------------------------------------------------------------
// Needle (servo) state - we move one degree at a time for a smooth sweep
// ----------------------------------------------------------------------------
int           servoPos      = 180;
int           servoTarget   = 180;
unsigned long lastServoStep = 0;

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
// Buzzer
// ============================================================================

/** Start a pattern, replacing whatever was playing. */
void playPattern(const uint16_t* steps, uint8_t len) {
  patSteps     = steps;
  patLen       = len;
  patIdx       = 0;
  patStepStart = millis();
  digitalWrite(PIN_BUZZER, HIGH);  // every pattern starts with an ON step
}

/** Called every loop: advances to the next ON/OFF step when its time is up. */
void updateBuzzer() {
  if (patSteps == nullptr) return;
  if (millis() - patStepStart < patSteps[patIdx]) return;

  patIdx++;
  if (patIdx >= patLen) {          // pattern finished
    patSteps = nullptr;
    digitalWrite(PIN_BUZZER, LOW);
    return;
  }
  patStepStart = millis();
  digitalWrite(PIN_BUZZER, (patIdx % 2 == 0) ? HIGH : LOW);  // even = ON
}

/** Map the number in a "Z,<n>" command to a pattern. */
void playByCode(int code) {
  switch (code) {
    case 1: playPattern(P_HAZARD,  LEN(P_HAZARD));  break;
    case 2: playPattern(P_CANNON,  LEN(P_CANNON));  break;
    case 3: playPattern(P_REFRESH, LEN(P_REFRESH)); break;
    case 4: playPattern(P_GRANTED, LEN(P_GRANTED)); break;
    case 5: playPattern(P_DENIED,  LEN(P_DENIED));  break;
    default: break;                                 // unknown code: ignore
  }
}

// ============================================================================
// Needle
// ============================================================================

/** Called every loop: nudges the servo one degree toward its target. */
void updateServo() {
  if (servoPos == servoTarget) return;
  if (millis() - lastServoStep < SERVO_STEP_MS) return;
  lastServoStep = millis();
  servoPos += (servoTarget > servoPos) ? 1 : -1;
  needle.write(servoPos);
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

/** Act on one complete command line such as "S,90" or "Z,2". */
void handleCommand(const char* cmd) {
  if (DEBUG) { Serial.print(F("<- ")); Serial.println(cmd); }

  if (cmd[0] == 'P' && cmd[1] == '\0') {   // ping
    sendLine("R", NODE_NAME);
    return;
  }
  if (cmd[0] == '\0' || cmd[1] != ',') return;  // malformed: ignore

  int value = atoi(cmd + 2);
  switch (cmd[0]) {
    case 'S': servoTarget = constrain(value, 0, 180); break;
    case 'Z': playByCode(value);                      break;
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
    playPattern(P_CHIRP, LEN(P_CHIRP));  // instant local "got it" feedback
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
  pinMode(PIN_BUZZER, OUTPUT);
  digitalWrite(PIN_BUZZER, LOW);

  Serial.begin(9600);   // USB, for debugging and manual test commands
  xbee.begin(9600);     // must match the XBee's BD setting

  SPI.begin();
  rfid.PCD_Init();

  // Wiring check: a healthy RC522 reports version 0x91 or 0x92.
  byte version = rfid.PCD_ReadRegister(MFRC522::VersionReg);
  if (DEBUG) {
    Serial.print(F("RC522 version: 0x"));
    Serial.println(version, HEX);
  }
  bool readerOk = (version != 0x00 && version != 0xFF);

  needle.attach(PIN_SERVO);
  needle.write(servoPos);

  delay(500);                       // let the XBee finish joining
  sendLine("R", NODE_NAME);

  if (readerOk) playPattern(P_GRANTED, LEN(P_GRANTED));  // happy boot sound
  else          playPattern(P_DENIED,  LEN(P_DENIED));   // check RC522 wiring
}

void loop() {
  // Nothing here blocks, so all four jobs share the processor smoothly.
  readLines(xbee, xbeeIn);    // commands from Java
  readLines(Serial, usbIn);   // commands typed in Serial Monitor (testing)
  pollRfid();                 // tag scans
  updateBuzzer();             // advance buzzer pattern
  updateServo();              // advance needle sweep
}
