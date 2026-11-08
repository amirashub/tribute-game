/*
 * TRIBUTE part test 3b: RFID reader diagnostics (same wiring as test 3)
 *   reader VCC -> +, GND -> -, SOUT -> 2, /ENABLE -> 3
 * Prints, once a second:
 *   - every raw byte the reader sent, in hex (a good card read looks like
 *     0A 30 46 30 31 ... 0D: 12 bytes starting with 0A and ending with 0D)
 *   - how many times the SOUT wire changed level (0 = no signal at all)
 * Serial Monitor: 9600 baud.
 */
#include <SoftwareSerial.h>

const uint8_t PIN_RFID_SOUT   = 2;
const uint8_t PIN_RFID_ENABLE = 3;
SoftwareSerial rfid(PIN_RFID_SOUT, 7);   // pin 7 unused

volatile unsigned long edges = 0;
void countEdge() { edges++; }

void setup() {
  Serial.begin(9600);
  pinMode(PIN_RFID_ENABLE, OUTPUT);
  digitalWrite(PIN_RFID_ENABLE, LOW);   // reader on
  Serial.println(F("RFID diagnostics: hold a card on the reader"));
}

void loop() {
  // Phase 1 (0.5 s): count raw signal changes on SOUT
  pinMode(PIN_RFID_SOUT, INPUT);
  edges = 0;
  attachInterrupt(digitalPinToInterrupt(PIN_RFID_SOUT), countEdge, CHANGE);
  delay(500);
  detachInterrupt(digitalPinToInterrupt(PIN_RFID_SOUT));
  unsigned long e = edges;

  // Phase 2 (0.5 s): read bytes at 2400 baud and print them in hex
  rfid.begin(2400);
  unsigned long start = millis();
  int count = 0;
  Serial.print(F("SOUT changes: "));
  Serial.print(e);
  Serial.print(F("   pin now: "));
  Serial.print(digitalRead(PIN_RFID_SOUT) ? F("HIGH") : F("LOW"));
  Serial.print(F("   bytes: "));
  while (millis() - start < 500) {
    while (rfid.available()) {
      byte b = rfid.read();
      if (b < 0x10) Serial.print('0');
      Serial.print(b, HEX);
      Serial.print(' ');
      count++;
    }
  }
  if (count == 0) Serial.print(F("(none)"));
  Serial.println();
  rfid.end();
}
