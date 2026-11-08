/*
 * TRIBUTE part test 3: Parallax 125 kHz RFID reader
 * Wiring (4 wires):  reader VCC     -> LilyPad +
 *                    reader GND     -> LilyPad -
 *                    reader SOUT    -> LilyPad 2   (test only: the game sketch uses RX)
 *                    reader /ENABLE -> LilyPad 3
 * Expected: the reader's LED turns red. Tap a card: its 10-character ID
 * appears in the Serial Monitor. Write down which ID goes on which weapon.
 * Serial Monitor: 9600 baud.
 */
#include <SoftwareSerial.h>

const uint8_t PIN_RFID_SOUT   = 2;
const uint8_t PIN_RFID_ENABLE = 3;
const uint8_t PIN_UNUSED_TX   = 7;   // SoftwareSerial needs a TX pin; leave it unconnected

SoftwareSerial rfid(PIN_RFID_SOUT, PIN_UNUSED_TX);

char id[11];
uint8_t idx = 0;
bool inPacket = false;
char lastId[11] = "";
unsigned long lastTime = 0;

void setup() {
  Serial.begin(9600);
  rfid.begin(2400);                     // the reader's fixed speed
  pinMode(PIN_RFID_ENABLE, OUTPUT);
  digitalWrite(PIN_RFID_ENABLE, LOW);   // LOW = reader on (LED red)
  Serial.println(F("RFID test: tap a card"));
}

void loop() {
  while (rfid.available()) {
    char c = rfid.read();
    if (c == 0x0A) {                    // start byte
      inPacket = true;
      idx = 0;
    } else if (inPacket && c == 0x0D) { // stop byte
      inPacket = false;
      if (idx == 10) {
        id[10] = '\0';
        bool repeat = strcmp(id, lastId) == 0 && millis() - lastTime < 2000;
        if (!repeat) {
          Serial.print(F("Card ID: "));
          Serial.println(id);
          strcpy(lastId, id);
        }
        lastTime = millis();
      }
    } else if (inPacket && idx < 10) {
      id[idx++] = c;
    } else {
      inPacket = false;
    }
  }
}
