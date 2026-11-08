/*
 * TRIBUTE part test 4: XBee link to the PC
 * Wiring (4 wires, same as Lab 8):
 *                    LilyPad XBee VCC -> LilyPad +
 *                    LilyPad XBee GND -> LilyPad -
 *                    LilyPad XBee TX  -> LilyPad 10
 *                    LilyPad XBee RX  -> LilyPad 11
 * On the PC: PC XBee in the red Explorer, then run the Java app with
 *            --xbee <Explorer port> CORNUCOPIA
 * Expected:  Serial Monitor says "XBee setup: OK", and the Java console
 *            shows "CORNUCOPIA is ready" every few seconds. Anything Java
 *            sends back (e.g. S,180 when a match starts) appears here.
 * Serial Monitor: 9600 baud.
 */
#include <SoftwareSerial.h>

SoftwareSerial xbee(10, 11);   // RX, TX (Lab 8 wiring)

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

bool xbeeCommand(const char* cmd) {
  xbee.print(cmd);
  xbee.print('\r');
  bool ok = xbeeWaitOk(1000);
  Serial.print(cmd); Serial.println(ok ? F("  OK") : F("  no answer"));
  return ok;
}

void setup() {
  Serial.begin(9600);
  xbee.begin(9600);
  Serial.println(F("XBee test: configuring as CORNUCOPIA (MY 1)..."));
  delay(1100);
  xbee.print("+++");
  bool ok = xbeeWaitOk(2500);
  Serial.println(ok ? F("+++  OK") : F("+++  no answer: check the 4 wires and that the XBee is seated"));
  if (ok) {
    ok = xbeeCommand("ATCHC") && xbeeCommand("ATID1170") && xbeeCommand("ATMM0")
      && xbeeCommand("ATA10") && xbeeCommand("ATMY1") && xbeeCommand("ATDH0") && xbeeCommand("ATDL0");
    xbeeCommand("ATCN");
  }
  Serial.println(ok ? F("XBee setup: OK") : F("XBee setup: FAILED"));
}

void loop() {
  static unsigned long lastSend = 0;
  if (millis() - lastSend > 3000) {      // announce ourselves every 3 s
    lastSend = millis();
    xbee.print("R,CORNUCOPIA\n");
    Serial.println(F("-> R,CORNUCOPIA"));
  }
  while (xbee.available()) {             // show anything Java sends
    Serial.write(xbee.read());
  }
}
