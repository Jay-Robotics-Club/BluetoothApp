<p align="center"><img src="screenshots/logo.png" width="260" alt="Jay Robotics"></p>

# Jay Robotics BT Controller

Android app to control Arduino / ESP32 robots over Bluetooth — by **Jay Robotics**, Chennai.

## Download
**[⬇ Download the latest APK](../../releases/latest/download/JayRobotics_BT_Controller.apk)**

1. Open the link on your phone and download the APK
2. Allow **"Install unknown apps"** when asked
3. If Play Protect warns → **Install anyway**

Android 5.0 or newer.

## Features
| Tab | What it does |
|---|---|
| 🎤 Voice | Say "move forward" → sends `a`. Phrases and letters are editable. English, Tamil, Hindi |
| ⌨ Terminal | Send text, see what the robot sends back |
| ✈ Tilt | Tilt the phone like a plane to drive the robot |
| ✚ Keys | Arrow keys `a b c d`, release = `e` (stop), 6 extra buttons `f`–`k` |

**Connects to:** Classic Bluetooth (HC-05, HC-06, ESP32 BluetoothSerial) and BLE (HM-10, ESP32 BLE UART).

## Default letters
| Command | Letter |
|---|---|
| Forward | a |
| Backward | b |
| Left | c |
| Right | d |
| Stop | e |
| Extra 1–6 | f g h i j k |

All letters can be changed in ⚙ Settings.

## Arduino example (HC-05 on pins 10, 11)
```cpp
#include <SoftwareSerial.h>
SoftwareSerial bt(10, 11); // RX, TX

void setup() { bt.begin(9600); Serial.begin(9600); }

void loop() {
  if (bt.available()) {
    char c = bt.read();
    Serial.println(c);
    if (c == 'a') { /* forward  */ }
    if (c == 'b') { /* backward */ }
    if (c == 'c') { /* left     */ }
    if (c == 'd') { /* right    */ }
    if (c == 'e') { /* stop     */ }
  }
}
```

## Notes
- **HC-05/HC-06:** pair it in phone Bluetooth settings first (PIN `1234` or `0000`).
- **BLE:** keep phone Location ON while scanning.
- **Voice** uses Google speech services (internet or offline language pack).

## Build from source
Plain Java, no Android Studio needed. See `build.sh` (Ubuntu/Debian).

---
© Jay Robotics · Learn Robotics From Scratch · jayroboticsclub@gmail.com · +91 99404 71968
