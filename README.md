# ESP32 GPS with LCD Display Project

## 🚀 Features
- **GPS Location Reading** using NEO-6M/NEO-8M module
- **I2C LCD Display** (LCD1602 with I2C backpack)
- **Real-time Data Display** on 16x2 character LCD
- **Time and Battery Status** monitoring
- **Multiple Display Modes** with cycling information

## 🔧 Hardware Requirements

### ESP32 Board
- **ESP32 (38 Pin) WiFi + Bluetooth NodeMCU-32 Development Board**
- **Operating Voltage:** 3.3V
- **Flash Memory:** 4MB
- **SRAM:** 520KB
- **Clock Speed:** 240MHz

### GPS Module
- **NEO-6M or NEO-8M GPS Module**
- **Operating Voltage:** 3.3V
- **Communication:** UART (Serial)
- **Update Rate:** 1Hz
- **Accuracy:** 2.5m

### LCD Display
- **Model:** LCD1602 with I2C Interface
- **Interface:** I2C (2-wire communication)
- **Address:** 0x27 (default)
- **Display:** 16x2 characters
- **Character Color:** White
- **Backlight:** Blue
- **Supply Voltage:** 5V (important!)
- **Dimensions:** 80 x 36 x 18 mm

### Power Supply
- **USB Power:** 5V from computer or USB adapter
- **External Power:** 5V regulated power supply
- **Current:** Minimum 500mA recommended

## 🔌 Wiring Diagram

### ESP32 NodeMCU-32 Pinout
```
ESP32 NodeMCU-32 (38 Pins)
┌─────────────────────────────────────┐
│  USB-C  │ 3V3 │ GND │ 5V │ GND │  │
│          │     │     │    │     │  │
│  EN     │ 3V3 │ GND │ 5V │ GND │  │
│          │     │     │    │     │  │
│  VP     │ VN   │ 34  │ 35 │ 32 │  │
│          │      │     │    │    │  │
│  25     │ 26   │ 27  │ 14 │ 12 │  │
│          │      │     │    │    │  │
│  13     │ 15   │ 2   │ 4  │ 16 │  │
│          │      │     │    │    │  │
│  17     │ 5    │ 18  │ 19 │ 21 │  │
│          │      │     │    │    │  │
│  22     │ 23   │ 33  │ 36 │ 39 │  │
│          │      │     │    │    │  │
└─────────────────────────────────────┘
```

### LCD1602 I2C Wiring (CONFIRMED WORKING PINS)
```
ESP32 NodeMCU-32    LCD1602 I2C Module
┌─────────────────┐    ┌─────────────────┐
│                 │    │                 │
│  5V (Pin 19) ──┼────┤ VCC (5V)        │
│                 │    │                 │
│  GND (Pin 14) ─┼────┤ GND             │
│                 │    │                 │
│  GPIO 25 ──────┼────┤ SDA             │
│  (Pin 9)       │    │                 │
│                 │    │                 │
│  GPIO 26 ──────┼────┤ SCL             │
│  (Pin 10)      │    │                 │
└─────────────────┘    └─────────────────┘
```

### GPS Module Wiring (LEFT SIDE - Better Voltage Access)
```
ESP32 NodeMCU-32    NEO-6M/NEO-8M GPS
┌─────────────────┐    ┌─────────────────┐
│                 │    │                 │
│  3.3V (Pin 1) ─┼────┤ VCC (3.3V)      │
│                 │    │                 │
│  GND (Pin 14) ─┼────┤ GND             │
│                 │    │                 │
│  GPIO 27 ──────┼────┤ TX (GPS → ESP32)│
│  (Pin 11)      │    │                 │
│                 │    │                 │
│  (RX only)      │    │ RX (not used)   │
│                 │    │                 │
└─────────────────┘    └─────────────────┘
```

## ⚡ Power Requirements

### LCD Module
- **MUST use 5V power** (not 3.3V)
- **Connect to 5V (Pin 19)** on ESP32 - **NOW ACCESSIBLE!**
- **Current draw:** ~20-50mA

### GPS Module
- **Use 3.3V power** (not 5V)
- **Connect to 3.3V (Pin 1)** on ESP32 - **NOW ACCESSIBLE!**
- **Current draw:** ~25mA

### ESP32 Board
- **USB power:** 5V, 500mA minimum
- **External power:** 5V regulated, 1A recommended

## 🔧 Software Setup

### 1. Install PlatformIO
```bash
# Install PlatformIO Core
pip install platformio

# Or install PlatformIO IDE extension in VS Code
```

### 2. Clone/Download Project
```bash
git clone <repository-url>
cd esp_gps
```

### 3. Install Dependencies
```bash
pio lib install
```

### 4. Build and Upload
```bash
# Build the project
pio run

# Upload to ESP32
pio run --target upload

# Monitor serial output
pio device monitor
```

## 📱 LCD Display Features

### Display Modes
1. **GPS Data Mode**
   - Line 1: Latitude/Longitude
   - Line 2: Speed, Altitude, Satellites

2. **Time Mode**
   - Line 1: Current date and time
   - Line 2: GPS time sync status

3. **Battery Mode**
   - Line 1: Battery voltage
   - Line 2: Battery percentage and status

4. **System Status Mode**
   - Line 1: ESP32 uptime
   - Line 2: Memory usage and status

### LCD Configuration
- **I2C Address:** 0x27 (configurable)
- **I2C Pins:** GPIO 25 (SDA, Pin 9), GPIO 26 (SCL, Pin 10) - **LEFT SIDE**
- **Contrast:** Adjustable via potentiometer on LCD module
- **Backlight:** Blue LED, always on

## 🚀 Usage

### Basic Operation
1. **Power on** the ESP32 via USB
2. **Wait for initialization** (LCD will show "GPS Starting...")
3. **Connect GPS antenna** for location data
4. **Monitor data** on both LCD and Serial Monitor

### Serial Monitor Commands
```
Available Commands:
- 'gps' - Show GPS data
- 'time' - Show time information
- 'battery' - Show battery status
- 'status' - Show system status
- 'help' - Show this help
```

## 🔍 Troubleshooting

### LCD Issues
- **No text visible:** Adjust contrast potentiometer
- **Backlight not working:** Check 5V power connection (Pin 19)
- **Garbled text:** Check I2C address and connections
- **No display:** Verify I2C pins (GPIO 25/26, Pins 9/10)

### GPS Issues
- **No GPS data:** Check antenna connection
- **Poor signal:** Move to outdoor/open area
- **Wrong coordinates:** Wait for GPS fix (can take 1-5 minutes)

### Power Issues
- **ESP32 not starting:** Check USB cable and power supply
- **LCD not working:** Ensure 5V power connection (Pin 19)
- **GPS not responding:** Verify 3.3V power connection (Pin 1)

### I2C Communication Issues
- **LCD not detected:** Run I2C scanner to find address
- **Wrong pins:** Verify SDA (GPIO 25, Pin 9) and SCL (GPIO 26, Pin 10)
- **Bus errors:** Check for loose connections

## 📁 Project Structure
```
esp_gps/
├── platformio.ini          # PlatformIO configuration
├── src/
│   └── main.cpp            # Main application code
├── examples/                # Example programs
│   ├── gps_webserver.ino   # Web server example
│   ├── gps_data_logger.ino # Data logging example
│   └── main_advanced.cpp   # Advanced features example
├── lib/                     # Custom libraries
├── include/                 # Header files
└── README.md               # This file
```

## 🎯 Configuration Options

### I2C Pins (LEFT SIDE - Better Voltage Access)
```cpp
#define SDA_PIN 25  // GPIO 25 (Pin 9) - LEFT SIDE
#define SCL_PIN 26  // GPIO 26 (Pin 10) - LEFT SIDE
```

### LCD Address (if different from 0x27)
```cpp
#define LCD_I2C_ADDRESS 0x27  // Change if your LCD uses different address
```

### GPS Pins (LEFT SIDE - Better Voltage Access)
```cpp
#define GPS_RX_PIN 27  // GPS TX → ESP32 RX (GPIO 27, Pin 11) - LEFT SIDE
#define GPS_TX_PIN -1  // Not used (RX-only connection)
```

## 📊 Performance

### ESP32 Capabilities
- **CPU:** 240MHz dual-core
- **Memory:** 520KB SRAM
- **Flash:** 4MB
- **WiFi:** 802.11 b/g/n
- **Bluetooth:** Classic and BLE

### GPS Performance
- **Fix Time:** 1-5 minutes (cold start)
- **Accuracy:** 2.5m (outdoor)
- **Update Rate:** 1Hz
- **Satellites:** Up to 22 tracked

### LCD Performance
- **Refresh Rate:** 1Hz (configurable)
- **Response Time:** <100ms
- **Viewing Angle:** 160°
- **Operating Temperature:** -20°C to +70°C

## 🔒 Safety Notes

### Power Safety
- **Never exceed 5V** on any pin
- **Use proper power supply** with adequate current
- **Check connections** before powering on

### GPS Safety
- **GPS modules get hot** during operation (normal)
- **Allow time for GPS fix** (1-5 minutes)
- **Outdoor use recommended** for best signal

### LCD Safety
- **Handle LCD carefully** - glass is fragile
- **Don't touch LCD surface** with fingers
- **Keep away from moisture** and extreme temperatures

## 📞 Support

### Common Issues
1. **LCD contrast adjustment** - Most common issue
2. **I2C address conflicts** - Use I2C scanner
3. **Power supply issues** - Ensure adequate current
4. **GPS signal problems** - Move to outdoor area

### Getting Help
- Check this README first
- Review wiring connections
- Test with simple examples
- Check serial monitor output
- Verify power connections

---

**Happy GPS tracking with your ESP32! 🚀**
# gps
