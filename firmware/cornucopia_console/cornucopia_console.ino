/* TRIBUTE - Cornucopia + Gamemaker Console node
 *  What this node does
 *  1. Cornucopia: reads a weapon's RFID card and reports it to Java
 *     as "T,<id>". Java decides whether a reload is granted.
 *  2. Console:    drives the buzzer when Java tells it to.
 *
 *  Message protocol
 *  Node -> Java :  R,CORNUCOPIA     node booted and is ready
 *                  T,<id>           a card was read (10 hex characters)
 *  Java -> Node :  Z,<pattern>      play buzzer pattern (see table below)
 *                  P                ping; node answers with R,CORNUCOPIA
 */

#include <SoftwareSerial.h>

// Pin map
// Reader SOUT -> RX (D0, the RXI pin on the FTDI header), 2400 baud
const uint8_t PIN_XBEE_RX     = 10;  // XBee TX / DOUT -> D10  (as in Lab 8)
const uint8_t PIN_XBEE_TX     = 11;  // D11 -> XBee RX / DIN   (as in Lab 8)
const uint8_t PIN_RFID_ENABLE = 3;   // D3 -> reader /ENABLE (LOW = reading)
const uint8_t PIN_BUZZER      = 4;   // passive buzzer module S pin (middle pin to +)

// Tunable settings
const char*         NODE_NAME            = "CORNUCOPIA";
const char*         XBEE_MY              = "1";    // this node's XBee address
const unsigned long SAME_TAG_COOLDOWN_MS = 2000;   // ignore re-taps of the same card
const unsigned long READER_PAUSE_MS      = 300;    // reader off after each read
const bool          DEBUG                = true;   // echo activity to the Serial Monitor (2400 baud)

// ZigBee network (must match the PC's XBee: ID 1170, MY 0, API mode)
// Addresses: 1 CORNUCOPIA, 2 CAVE, 3 RIVER, 4 POD1, 5 POD2
const char* XBEE_PAN_ID = "1170";   // group 70's lab network ID

// Hardware objects
SoftwareSerial xbee(PIN_XBEE_RX, PIN_XBEE_TX);   // the radio (Lab 8 wiring)
#define rfidSerial Serial                        // the reader, on the hardware RX pin

// Works out how many steps a buzzer pattern has.
#define LEN(a) (sizeof(a) / sizeof((a)[0]))

// Buzzer patterns (passive buzzer module, driven with tone())
// Each step is {frequency in Hz, duration in ms}; frequency 0 = silence.
// Played without delay() so RFID and the radio keep working meanwhile.
struct Step { uint16_t hz; uint16_t ms; };

const Step P_CHIRP[]   = {{2000, 60}};                                       // card read
const Step P_HAZARD[]  = {{1200,150},{0,100},{900,150},{0,100},{1200,150},{0,100},{900,150}}; // Z,1
const Step P_CANNON[]  = {{220, 700}};                                       // Z,2
const Step P_REFRESH[] = {{1047,80},{0,40},{1319,80},{0,40},{1568,80},{0,40},{2093,250}};      // Z,3
const Step P_GRANTED[] = {{1568,80},{0,50},{2093,200}};                      // Z,4
const Step P_DENIED[]  = {{400,300},{0,120},{300,400}};                      // Z,5

// The buzzer pattern that is playing now (null when silent).
const Step*   patSteps     = nullptr;  // pattern currently playing
// How many steps it has.
uint8_t       patLen       = 0;
// Which step is playing.
uint8_t       patIdx       = 0;
// When that step began.
unsigned long patStepStart = 0;

// RFID state
// A Parallax reader sends 12 bytes per card: 0x0A, 10 ID characters, 0x0D.
// The card ID being built: 10 characters plus an end marker.
char          rfidPacket[11];          // the 10 ID characters + '\0'
// How many ID characters have arrived so far.
uint8_t       rfidIndex   = 0;
// True between the start byte and the stop byte of a card.
bool          rfidInPacket = false;
// The last card read. Used to ignore the same card tapped twice in a row.
char          lastUid[11] = "";
// When that card was read.
unsigned long lastUidTime = 0;
// The reader is switched off for a moment after every read, until this time.
unsigned long readerOffUntil = 0;      // reader paused after a read until this time

// Incoming command line buffer
// The command from Java that is being received, one character at a time.
char    cmdLine[32];
// How many characters of it have arrived.
uint8_t cmdLen = 0;

// Buzzer
// Sound (or silence) for one step of the current pattern. 
void startStep() {
  if (patSteps[patIdx].hz) tone(PIN_BUZZER, patSteps[patIdx].hz);
  else                     noTone(PIN_BUZZER);
  patStepStart = millis();
}

// Start a pattern, replacing whatever was playing. 
void playPattern(const Step* steps, uint8_t len) {
  patSteps = steps;
  patLen   = len;
  patIdx   = 0;
  startStep();
}

// Called every loop: moves to the next step when the current one's time is up. 
void updateBuzzer() {
  if (patSteps == nullptr) return;
  if (millis() - patStepStart < patSteps[patIdx].ms) return;

  patIdx++;
  if (patIdx >= patLen) {          // pattern finished
    patSteps = nullptr;
    noTone(PIN_BUZZER);
    return;
  }
  startStep();
}

// Map the number in a "Z,<n>" command to a pattern. 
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

// Outgoing messages
// Send one protocol line to Java, e.g. sendLine("T", "0F0184F07A").
void sendLine(const char* type, const char* value) {
  xbee.print(type);
  if (value != nullptr) {
    xbee.print(',');
    xbee.print(value);
  }
  xbee.print('\n');  // '\n' only, no '\r', keeps Java parsing simple

  if (DEBUG) {       // echo to the Serial Monitor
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

// Act on one complete command line such as "S,90" or "Z,2".
void handleCommand(const char* cmd) {
  if (DEBUG) { Serial.print(F("<- ")); Serial.println(cmd); }
  if (cmd[0] == 'P' && cmd[1] == '\0') {   // ping
    sendLine("R", NODE_NAME);
    return;
  }
  if (cmd[0] == '\0' || cmd[1] != ',') return;  // malformed: ignore

  // Turn the text after the comma into a number.
  int value = atoi(cmd + 2);
  switch (cmd[0]) {
    case 'S': break;   // needle command from Java: no servo in this build, ignored
    case 'Z': playByCode(value);                      break;
    default:  break;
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
    // Local proof that the reader works, with no Java and no Serial Monitor:
    // a short chirp on every accepted card. Harmless to leave in.
    tone(PIN_BUZZER, 2200, 120);
    sendLine("T", id);
    playPattern(P_CHIRP, LEN(P_CHIRP));  // instant local "got it" feedback
    strcpy(lastUid, id);
  }
  lastUidTime = millis();

  // The reader keeps sending while the card stays on it. Switch it off
  // briefly so one tap gives one read.
  digitalWrite(PIN_RFID_ENABLE, HIGH);
  readerOffUntil = millis() + READER_PAUSE_MS;
}

// Called every loop: assembles the reader's 12-byte packets.
void pollRfid() {
  // Turn the reader back on after its pause
  // The reader's pause is over: switch it back on.
  if (readerOffUntil != 0 && (long)(millis() - readerOffUntil) >= 0) {
    readerOffUntil = 0;
    digitalWrite(PIN_RFID_ENABLE, LOW);
  }

  // Read the card bytes as they arrive.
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

// XBee setup (Series 1 / 802.15.4)
// Every boot, the sketch gives its XBee the game's network settings using
// AT commands, so no XCTU is needed for the nodes. Nothing is saved to the
// XBee (no ATWR): the settings are simply applied again at every boot.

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

// Sends one AT command such as "ATMY2" and waits for OK.
bool xbeeCommand(const char* cmd, const char* value) {
  xbee.print(cmd);
  if (value != nullptr) xbee.print(value);
  xbee.print('\r');
  return xbeeWaitOk(1000);
}

// Channel, network ID, MAC mode + this node's address; everything we send goes to the PC (address 0).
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

// Setup and main loop

void setup() {
  pinMode(PIN_BUZZER, OUTPUT);
  pinMode(PIN_RFID_ENABLE, OUTPUT);
  digitalWrite(PIN_RFID_ENABLE, HIGH);  // reader off until setup is done

  xbee.begin(9600);        // must match the XBee's BD setting (as in Lab 8)
  rfidSerial.begin(2400);  // the Parallax reader's fixed speed (also the Serial Monitor speed)

  // Set up the radio, then say hello to Java with R,CORNUCOPIA.
  bool radioOk = configureXBee(XBEE_MY);
  sendLine("R", NODE_NAME);
  if (radioOk) debugLine(F("XBee setup OK"));
  else         debugLine(F("XBee setup FAILED - check XBee wiring (10/11) and power"));

  digitalWrite(PIN_RFID_ENABLE, LOW);   // start reading (reader LED turns red)

  // Boot sound: happy = XBee configured, two long buzzes = no XBee answer
  if (radioOk) playPattern(P_GRANTED, LEN(P_GRANTED));
  else         playPattern(P_DENIED,  LEN(P_DENIED));
}

void loop() {
  // Nothing here blocks, so all four jobs share the processor smoothly.
  readCommands();   // commands from Java (or typed in the Serial Monitor)
  pollRfid();       // card reads
  updateBuzzer();   // advance buzzer pattern
}
