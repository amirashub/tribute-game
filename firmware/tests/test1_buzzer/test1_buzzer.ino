/*
 * TRIBUTE part test 1: passive buzzer module
 * Wiring (3 wires):  module S      -> LilyPad 4
 *                    module middle -> LilyPad +
 *                    module -      -> LilyPad -
 * A passive buzzer needs a tone signal, so this uses tone(), which also
 * lets each game sound have its own pitch.
 * Expected: the five game sounds, one after another, then a pause.
 * Serial Monitor: 9600 baud (shows which sound is playing).
 */
const uint8_t PIN_BUZZER = 4;

// Each step: {frequency in Hz, duration in ms}. Frequency 0 = silence.
struct Step { uint16_t hz; uint16_t ms; };

const Step HAZARD[]  = {{1200,150},{0,100},{900,150},{0,100},{1200,150},{0,100},{900,150}};
const Step CANNON[]  = {{220,700}};
const Step REFRESH[] = {{1047,80},{0,40},{1319,80},{0,40},{1568,80},{0,40},{2093,250}};
const Step GRANTED[] = {{1568,80},{0,50},{2093,200}};
const Step DENIED[]  = {{400,300},{0,120},{300,400}};

void play(const char* name, const Step* steps, uint8_t count) {
  Serial.println(name);
  for (uint8_t i = 0; i < count; i++) {
    if (steps[i].hz) tone(PIN_BUZZER, steps[i].hz);
    else             noTone(PIN_BUZZER);
    delay(steps[i].ms);
  }
  noTone(PIN_BUZZER);
  delay(600);
}

#define PLAY(name, arr) play(name, arr, sizeof(arr) / sizeof(arr[0]))

void setup() {
  Serial.begin(9600);
  Serial.println(F("Buzzer test: the five game sounds"));
}

void loop() {
  PLAY("Z,1 hazard warning", HAZARD);
  delay(1000);
  PLAY("Z,2 cannon (elimination)", CANNON);
  delay(1000);
  PLAY("Z,3 Cornucopia refresh", REFRESH);
  delay(1000);
  PLAY("Z,4 reload granted", GRANTED);
  delay(1000);
  PLAY("Z,5 denied", DENIED);
  delay(1500);
}
