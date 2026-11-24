/*
 * TRIBUTE part test 6: IR receiver (target board)
 * Library: IRremote by Arduino-IRremote (Library Manager, version 4.x)
 *
 * Wiring (3 wires). With the receiver's bump facing you, the pins are
 * usually OUT, GND, VCC from left to right, but check your part:
 *   receiver OUT -> LilyPad 2
 *   receiver GND -> LilyPad -
 *   receiver VCC -> LilyPad +
 *
 * Every Tribute shot that hits prints "HIT by POD1" and flashes the
 * LilyPad's own LED (pin 13). Other IR (a TV remote) prints "not a
 * Tribute shot", which is useful too: it proves the receiver works.
 * Serial Monitor: 9600 baud.
 */
#include <IRremote.hpp>

const uint8_t PIN_IR_IN  = 2;
const uint8_t PIN_LED    = 13;     // the LilyPad's built-in LED
const uint8_t IR_ADDRESS = 0x5A;
unsigned long hits = 0;

void setup() {
  Serial.begin(9600);
  pinMode(PIN_LED, OUTPUT);
  IrReceiver.begin(PIN_IR_IN, DISABLE_LED_FEEDBACK);
  Serial.println(F("IR target ready: shoot me"));
}

void loop() {
  if (IrReceiver.decode()) {
    IRData& d = IrReceiver.decodedIRData;
    if (d.protocol == NEC && d.address == IR_ADDRESS && !(d.flags & IRDATA_FLAGS_IS_REPEAT)) {
      hits++;
      Serial.print(F("HIT by POD"));
      Serial.print(d.command);
      Serial.print(F("   (total hits: "));
      Serial.print(hits);
      Serial.println(F(")"));
      digitalWrite(PIN_LED, HIGH);
      delay(150);
      digitalWrite(PIN_LED, LOW);
    } else if (d.protocol != UNKNOWN) {
      Serial.print(F("IR seen but not a Tribute shot: "));
      Serial.println(getProtocolString(d.protocol));
    }
    IrReceiver.resume();   // ready for the next shot
  }
}
