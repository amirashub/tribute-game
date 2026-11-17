/*
 * TRIBUTE part test 9: can the node RECEIVE from Java?
 *
 * Everything so far has tested the node TALKING to Java. This one tests the
 * other direction: Java -> node.
 *
 * Wiring: the XBee board only (+ , - , tx -> 10 , rx -> 11) and the LED
 *         (- -> - , R -> 6). No reader needed.
 *
 * What it does
 *   - Says "R,CAVE" over the radio every 3 seconds, so Java keeps noticing it.
 *   - Lights the LED for 1 second every time ANY character arrives from Java.
 *   - Prints what arrived to the Serial Monitor at 9600 (when the FTDI is in).
 *
 * How to test
 *   1. Upload, then run on battery with the Explorer in the Mac.
 *   2. Run Java with:  --xbee <Explorer port> CAVE
 *   3. Java answers every "R,CAVE" with a command, so the LED should blink
 *      about every 3 seconds.
 *      LED blinking  = the node receives fine; the problem is elsewhere.
 *      LED never on  = Java's commands are not reaching this node.
 */
#include <SoftwareSerial.h>

const char* NODE = "CAVE";     // CORNUCOPIA, CAVE, RIVER, POD1 or POD2
const uint8_t PIN_LED = 6;

SoftwareSerial xbee(10, 11);   // RX, TX (Lab 8 wiring)

const char* addressOf(const char* node) {
  if (strcmp(node, "CORNUCOPIA") == 0) return "1";
  if (strcmp(node, "CAVE") == 0)       return "2";
  if (strcmp(node, "RIVER") == 0)      return "3";
  if (strcmp(node, "POD1") == 0)       return "4";
  if (strcmp(node, "POD2") == 0)       return "5";
  return "6";
}

bool xbeeWaitOk(unsigned long timeoutMs) {
  unsigned long start = millis();
  char last[3] = {0, 0, 0};
  while (millis() - start < timeoutMs) {
    if (xbee.available()) {
      last[0] = last[1]; last[1] = last[2]; last[2] = xbee.read();
      if (last[0] == 'O' && last[1] == 'K' && last[2] == '\r') return true;
    }
  }
  return false;
}

bool xbeeCommand(const char* cmd, const char* value = "") {
  xbee.print(cmd);
  xbee.print(value);
  xbee.print('\r');
  bool ok = xbeeWaitOk(1000);
  Serial.print(cmd); Serial.print(value); Serial.println(ok ? F("  OK") : F("  no answer"));
  return ok;
}

void setup() {
  pinMode(PIN_LED, OUTPUT);
  digitalWrite(PIN_LED, LOW);

  Serial.begin(9600);
  xbee.begin(9600);

  Serial.print(F("Receive test as ")); Serial.println(NODE);
  delay(1100);
  xbee.print("+++");
  bool ok = xbeeWaitOk(2500);
  Serial.println(ok ? F("+++  OK") : F("+++  no answer"));
  if (ok) {
    ok = xbeeCommand("ATCH", "C") && xbeeCommand("ATID", "1170") && xbeeCommand("ATMM", "0")
      && xbeeCommand("ATA1", "0") && xbeeCommand("ATMY", addressOf(NODE))
      && xbeeCommand("ATDH", "0") && xbeeCommand("ATDL", "0");
    xbeeCommand("ATCN");
  }
  Serial.println(ok ? F("XBee setup: OK") : F("XBee setup: FAILED"));
}

void loop() {
  static unsigned long lastSend = 0;
  static unsigned long ledOffAt = 0;

  // Announce ourselves every 3 s so Java keeps answering
  if (millis() - lastSend > 3000) {
    lastSend = millis();
    xbee.print("R,"); xbee.print(NODE); xbee.print('\n');
    Serial.print(F("-> R,")); Serial.println(NODE);
  }

  // ANY character from Java lights the LED for a second
  while (xbee.available()) {
    char c = xbee.read();
    digitalWrite(PIN_LED, HIGH);
    ledOffAt = millis() + 1000;
    Serial.print(F("<- "));
    if (c >= 32 && c < 127) Serial.println(c);
    else { Serial.print(F("byte ")); Serial.println((int)c); }
  }

  if (ledOffAt != 0 && (long)(millis() - ledOffAt) >= 0) {
    ledOffAt = 0;
    digitalWrite(PIN_LED, LOW);
  }
}
