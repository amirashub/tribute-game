/*
 * TRIBUTE part test 2: servo needle
 * Wiring (3 wires):  servo orange (signal) -> LilyPad 5
 *                    servo red   (power)   -> LilyPad +
 *                    servo brown (ground)  -> LilyPad -
 * Expected: the servo moves to 0, 90 and 180 degrees, one second each.
 * If it spins round and round instead, it is a continuous-rotation servo
 * (like the FS90R), not a positional one: the needle needs a positional SG90.
 * Serial Monitor: 9600 baud.
 */
#include <Servo.h>

const uint8_t PIN_SERVO = 5;
Servo needle;

void setup() {
  Serial.begin(9600);
  needle.attach(PIN_SERVO);
  Serial.println(F("Servo test: 0 -> 90 -> 180 degrees"));
}

void loop() {
  const int angles[] = {0, 90, 180, 90};
  for (int a : angles) {
    Serial.print(F("angle ")); Serial.println(a);
    needle.write(a);
    delay(1000);
  }
}
