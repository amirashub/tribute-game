/*
 * TRIBUTE part test 7: RGB LED (the armband's HP light)
 * Wiring (4 wires + 3 resistors):
 *   LED red leg   -> 100 ohm -> LilyPad 9
 *   LED green leg -> 100 ohm -> LilyPad 6
 *   LED blue leg  -> 100 ohm -> LilyPad 5
 *   LED longest leg (common) -> LilyPad -   (common cathode)
 *                            or LilyPad +   (common anode: set COMMON_ANODE below to true)
 * Expected: green, yellow, red, blinking red, then off: the HP colours.
 * If the colours look inverted (on when they should be off), your LED is
 * common anode: move the long leg to + and set COMMON_ANODE to true.
 * Serial Monitor: 9600 baud.
 */
const uint8_t PIN_R = 9, PIN_G = 6, PIN_B = 5;
const bool COMMON_ANODE = false;

void colour(uint8_t r, uint8_t g, uint8_t b) {
  if (COMMON_ANODE) { r = 255 - r; g = 255 - g; b = 255 - b; }
  analogWrite(PIN_R, r);
  analogWrite(PIN_G, g);
  analogWrite(PIN_B, b);
}

void show(const __FlashStringHelper* name, uint8_t r, uint8_t g, uint8_t b) {
  Serial.println(name);
  colour(r, g, b);
  delay(1500);
}

void setup() {
  Serial.begin(9600);
  pinMode(PIN_R, OUTPUT); pinMode(PIN_G, OUTPUT); pinMode(PIN_B, OUTPUT);
  Serial.println(F("RGB test: HP colours"));
}

void loop() {
  show(F("green  (HP above 60%)"), 0, 255, 0);
  show(F("yellow (HP 30-60%)"), 255, 120, 0);
  show(F("red    (HP 15-30%)"), 255, 0, 0);
  Serial.println(F("blinking red (HP below 15%)"));
  for (int i = 0; i < 6; i++) { colour(255, 0, 0); delay(150); colour(0, 0, 0); delay(150); }
  show(F("off    (eliminated)"), 0, 0, 0);
}
