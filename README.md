# ESP32 GPS Tracker with BLE Communication

A complete GPS tracking system with ESP32 microcontroller and Android app, featuring bidirectional BLE communication, LCD status display, and real-time GPS data transmission.

## 🚀 Features

### ESP32 Features
- **BLE Server**: Advertises as "ESP32-GPS-Tracker"
- **LCD Display**: Shows BLE connection status in real-time
- **Serial Input**: Send custom messages from serial monitor to Android app
- **GPS Integration**: Ready for GPS module integration
- **Automatic Test Data**: Sends periodic test messages every 5 seconds

### Android App Features
- **BLE Client**: Connects to ESP32-GPS-Tracker
- **Device Filtering**: Automatically filters for ESP32 devices
- **Toast Notifications**: Shows received messages from ESP32
- **Test Button**: Send test messages to ESP32
- **Real-time Communication**: Bidirectional BLE communication

## 📋 System Requirements

### Hardware
- ESP32 Development Board
- I2C LCD Display (16x2)
- GPS Module (optional, for future GPS functionality)
- Android device with Bluetooth LE support

### Software
- PlatformIO (for ESP32 development)
- Android Studio (for Android app development)
- Arduino Framework (ESP32)

## 🔧 Installation & Setup

### ESP32 Setup
1. Clone the repository
2. Open in PlatformIO
3. Install dependencies (automatically handled by platformio.ini)
4. Flash to ESP32: `pio run --target upload`

### Android App Setup
1. Open `gps-app/` in Android Studio
2. Build and install: `./gradlew assembleDebug`
3. Install on device: `adb install app/build/outputs/apk/debug/app-debug.apk`

## 🎯 Usage

### Basic Operation
1. **Power on ESP32**: LCD shows "BLE: WAITING"
2. **Open Android App**: GPSMapper
3. **Scan for Devices**: Tap "Scan for BLE Devices"
4. **Connect**: Select "ESP32-GPS-Tracker"
5. **LCD Updates**: Shows "BLE: CONNECTED" + "Android App"

### Testing Communication

#### Android → ESP32
- Tap "Test BLE Connection" button in Android app
- ESP32 will echo back the message

#### ESP32 → Android
- **Automatic**: ESP32 sends test data every 5 seconds
- **Manual**: Type in ESP32 serial monitor and press Enter
- Android app shows toast notifications for all received messages

## 📁 Project Structure

```
esp_gps/
├── src/                    # ESP32 source code
│   └── main.cpp           # Main ESP32 firmware
├── include/               # ESP32 header files
├── examples/              # Example Arduino sketches
├── gps-app/               # Android application
│   ├── app/src/main/java/ # Android source code
│   └── app/src/main/res/  # Android resources
├── platformio.ini         # PlatformIO configuration
├── .gitignore            # Git ignore rules
└── README.md             # This file
```

## 🔌 BLE Configuration

### UUIDs (MUST match between ESP32 and Android)
- **Service UUID**: `4fafc201-1fb5-459e-8fcc-c5c9c331914b`
- **Characteristic UUID**: `beb5483e-36e1-4688-b7f5-ea07361b26a8`
- **Device Name**: `ESP32-GPS-Tracker`

### LCD Configuration
- **I2C Address**: `0x27`
- **Size**: 16x2 characters
- **Pins**: SDA=25, SCL=26

## 🐛 Debugging

### ESP32 Serial Monitor
```bash
pio device monitor --baud 115200
```

### Android Logs
```bash
adb logcat -s "GPSMapper" "BLEManager" "MainActivity"
```

### Common Issues
1. **Connection fails**: Check device name matches exactly
2. **No messages received**: Verify UUIDs match
3. **LCD not working**: Check I2C connections and address

## 📊 Communication Flow

```
ESP32 Serial Monitor → ESP32 → BLE → Android App → Toast Message
Android App → BLE → ESP32 → Serial Monitor (echo)
ESP32 (automatic) → BLE → Android App → Toast Message
```

## 🛠️ Development

### Adding GPS Functionality
The system is ready for GPS integration. Simply add GPS module code to `main.cpp` and send GPS coordinates in the format: `"lat,lon"`

### Customizing Messages
- Modify message format in ESP32 `loop()` function
- Update Android message parsing in `MainActivity.kt`

## 📝 License

This project is open source. Feel free to modify and distribute.

## 🤝 Contributing

1. Fork the repository
2. Create a feature branch
3. Make your changes
4. Test thoroughly
5. Submit a pull request

## 📞 Support

For issues and questions, please check the debugging section or create an issue in the repository.

---

**Status**: ✅ Fully functional bidirectional BLE communication system
**Last Updated**: January 2025
