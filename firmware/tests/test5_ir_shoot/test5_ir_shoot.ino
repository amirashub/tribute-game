/*
 * TRIBUTE part test 5: IR "gun" (shooter board)
 * Library: IRremote by Arduino-IRremote (Library Manager, version 4.x)
 *
 * Wiring, quick version (short range, 3 parts):
 *   IR LED long leg (+)  -> LilyPad 3
 *   IR LED short leg (-) -> 100 ohm resistor -> LilyPad -
 *   Push button          -> LilyPad 7 and LilyPad -   (the trigger)
 *
 * Wiring, full-range version (what the gun will use):
 *   LilyPad 3 -> 1k resistor -> NPN base (middle leg)
 *   NPN emitter -> LilyPad -
 *   NPN collector -> IR LED short leg (-)
 *   IR LED long leg (+) -> 47 ohm resistor -> LilyPad +
 *
 * No button wired? Press the LilyPad's own RESET button: the sketch fires
 * one shot every time it starts, so each RESET press = one shot.
 *
 * Press the button: it fires one coded shot, exactly like the game:
 * NEC protocol, address 0x5A, command 1 (= "shot from POD1").
 * No button? Type f in the Serial Monitor and press Send.
 * Tip: point a phone camera at the IR LED and fire: most cameras show a
 * faint purple flash, which proves the LED works.
 * Serial Monitor: 9600 baud, "Newline".
 */
#include <IRremote.hpp>   // sends on pin 3 on this board

const uint8_t PIN_TRIGGER = 7;
const uint8_t IR_ADDRESS  = 0x5A;   // "Tribute" - the same in every shot
const uint8_t SHOOTER_ID  = 1;      // POD1

bool lastPressed = false;
unsigned long lastShot = 0;

void fire() {
  IrSender.sendNEC(IR_ADDRESS, SHOOTER_ID, 0);   // 0 = no repeats
  Serial.print(F("BANG - sent address 0x5A, command "));
  Serial.println(SHOOTER_ID);
}

void setup() {
  Serial.begin(9600);
  pinMode(PIN_TRIGGER, INPUT_PULLUP);   // button pulls the pin LOW when pressed
  IrSender.begin(3);                    // IR LED on pin 3
  Serial.println(F("IR shooter ready: press the trigger, RESET, or send f"));
  delay(500);   // let the IR LED and receiver settle
  fire();       // one shot at every start-up, so RESET works as a trigger
}

void loop() {
  bool pressed = digitalRead(PIN_TRIGGER) == LOW;
  if (pressed && !lastPressed && millis() - lastShot > 300) {   // one shot per press
    lastShot = millis();
    fire();
  }
  lastPressed = pressed;

  while (Serial.available()) {
    if (Serial.read() == 'f') fire();
  }
}
