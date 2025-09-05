#include <Arduino.h>
#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLEUtils.h>
#include <BLE2902.h>
#include <Wire.h>
#include <LiquidCrystal_I2C.h>
#include <Adafruit_GPS.h>

// BLE Configuration - MUST match Android app UUIDs
#define SERVICE_UUID "4fafc201-1fb5-459e-8fcc-c5c9c331914b"
#define CHARACTERISTIC_UUID "beb5483e-36e1-4688-b7f5-ea07361b26a8"
#define DEVICE_NAME "ESP32-GPS-Tracker"

// LCD Configuration (from commit 5d032119e247e80d2d15f8bff39ff7699660b239)
#define LCD_I2C_ADDRESS 0x27
#define LCD_COLUMNS 16
#define LCD_ROWS 2
#define SDA_PIN 25  // GPIO 25 (Pin 9) - LEFT SIDE
#define SCL_PIN 26  // GPIO 26 (Pin 10) - LEFT SIDE

// GPS Configuration (from commit 5d032119e247e80d2d15f8bff39ff7699660b239)
#define GPS_RX_PIN 27  // GPS TX → ESP32 RX (GPIO 27, Pin 11) - LEFT SIDE
#define GPS_TX_PIN -1  // Not used (RX-only connection)
#define GPS_BAUD_RATE 9600

// Create objects
LiquidCrystal_I2C lcd(LCD_I2C_ADDRESS, LCD_COLUMNS, LCD_ROWS);
HardwareSerial gpsSerial(2); // Use Serial2 for GPS
Adafruit_GPS GPS(&gpsSerial);

// BLE objects
BLEServer* pServer = NULL;
BLECharacteristic* pCharacteristic = NULL;
bool deviceConnected = false;
bool oldDeviceConnected = false;

// GPS variables
bool gpsInitialized = false;
bool gpsHasFix = false;
float gpsLatitude = 0.0;
float gpsLongitude = 0.0;
uint8_t gpsSatellites = 0;

// BLE Server Callbacks
class MyServerCallbacks: public BLEServerCallbacks {
    void onConnect(BLEServer* pServer) {
      deviceConnected = true;
      Serial.println("🎉 ANDROID APP CONNECTED TO ESP32!");
      Serial.println("📱 BLE Connection Established Successfully!");
      
      // Update LCD to show connection status
      lcd.clear();
      lcd.setCursor(0, 0);
      lcd.print("BLE: CONNECTED");
      lcd.setCursor(0, 1);
      if (gpsHasFix) {
        lcd.print("GPS: FIX");
      } else {
        lcd.print("GPS: NO FIX");
      }
    };

    void onDisconnect(BLEServer* pServer) {
      deviceConnected = false;
      Serial.println("❌ Android app disconnected from ESP32");
      
      // Update LCD to show disconnection status
      lcd.clear();
      lcd.setCursor(0, 0);
      lcd.print("BLE: WAITING");
      lcd.setCursor(0, 1);
      lcd.print("For Connection");
    }
};

// BLE Characteristic Callbacks
class MyCallbacks: public BLECharacteristicCallbacks {
    void onWrite(BLECharacteristic *pCharacteristic) {
      std::string rxValue = pCharacteristic->getValue();
      if (rxValue.length() > 0) {
        Serial.println("📨 Received from Android: " + String(rxValue.c_str()));
        
        // Echo back to Android
        String response = "ESP32 received: " + String(rxValue.c_str());
        pCharacteristic->setValue(response.c_str());
        pCharacteristic->notify();
        Serial.println("📤 Sent response: " + response);
      }
    }
};

void setup() {
  Serial.begin(115200);
  delay(2000);
  
  // Initialize I2C and LCD
  Wire.begin(SDA_PIN, SCL_PIN);
  lcd.init();
  lcd.backlight();
  lcd.clear();
  lcd.setCursor(0, 0);
  lcd.print("ESP32 BLE GPS");
  lcd.setCursor(0, 1);
  lcd.print("Initializing...");
  
  // Initialize GPS (from commit 5d032119e247e80d2d15f8bff39ff7699660b239)
  Serial.println("🔵 Initializing GPS...");
  gpsSerial.begin(GPS_BAUD_RATE, SERIAL_8N1, GPS_RX_PIN, GPS_TX_PIN);
  GPS.begin(GPS_BAUD_RATE);
  GPS.sendCommand(PMTK_SET_NMEA_OUTPUT_RMCGGA);
  GPS.sendCommand(PMTK_SET_NMEA_UPDATE_1HZ);
  GPS.sendCommand(PGCMD_ANTENNA);
  gpsInitialized = true;
  Serial.println("✅ GPS initialized");
  
  // Test GPS connection
  delay(2000);
  Serial.println("🔍 Testing GPS connection...");
  if (gpsSerial.available()) {
    Serial.println("✅ GPS module is responding");
  } else {
    Serial.println("❌ GPS module not responding - check connections!");
    Serial.println("   GPS TX (module) → ESP32 RX (GPIO 27, Pin 11)");
    Serial.println("   GPS VCC → 3.3V (Pin 1)");
    Serial.println("   GPS GND → GND (Pin 14)");
    Serial.println("   Note: GPS TX only connection (RX not used)");
  }
  
  Serial.println("==========================================");
  Serial.println("ESP32 BLE TEST FIRMWARE");
  Serial.println("==========================================");
  Serial.println("Device Name: " + String(DEVICE_NAME));
  Serial.println("Service UUID: " + String(SERVICE_UUID));
  Serial.println("Characteristic UUID: " + String(CHARACTERISTIC_UUID));
  Serial.println("==========================================");
  
  // Initialize BLE
  Serial.println("🔵 Initializing BLE...");
  BLEDevice::init(DEVICE_NAME);
  Serial.println("✅ BLE Device initialized");
  
  // Create BLE server
  Serial.println("🔵 Creating BLE server...");
  pServer = BLEDevice::createServer();
  pServer->setCallbacks(new MyServerCallbacks());
  Serial.println("✅ BLE server created");
  
  // Create BLE service
  Serial.println("🔵 Creating BLE service...");
  BLEService *pService = pServer->createService(SERVICE_UUID);
  Serial.println("✅ BLE service created");
  
  // Create BLE characteristic
  Serial.println("🔵 Creating BLE characteristic...");
  pCharacteristic = pService->createCharacteristic(
                      CHARACTERISTIC_UUID,
                      BLECharacteristic::PROPERTY_READ |
                      BLECharacteristic::PROPERTY_WRITE |
                      BLECharacteristic::PROPERTY_NOTIFY
                    );
  Serial.println("✅ BLE characteristic created");
  
  // Set characteristic callbacks
  Serial.println("🔵 Setting characteristic callbacks...");
  pCharacteristic->setCallbacks(new MyCallbacks());
  Serial.println("✅ Characteristic callbacks set");
  
  // Create descriptor for notifications
  Serial.println("🔵 Adding descriptor...");
  pCharacteristic->addDescriptor(new BLE2902());
  Serial.println("✅ Descriptor added");
  
  // Start the service
  Serial.println("🔵 Starting BLE service...");
  pService->start();
  Serial.println("✅ BLE service started");
  
  // Start advertising
  Serial.println("🔵 Starting BLE advertising...");
  BLEAdvertising *pAdvertising = BLEDevice::getAdvertising();
  pAdvertising->addServiceUUID(SERVICE_UUID);
  pAdvertising->setScanResponse(true);
  pAdvertising->setMinPreferred(0x06);
  pAdvertising->setMaxPreferred(0x12);
  BLEDevice::startAdvertising();
  Serial.println("✅ BLE advertising started");
  
  Serial.println("==========================================");
  Serial.println("🚀 ESP32 BLE Server Ready!");
  Serial.println("📱 Waiting for Android app connection...");
  Serial.println("==========================================");
  
  // Update LCD to show waiting status
  lcd.clear();
  lcd.setCursor(0, 0);
  lcd.print("BLE: WAITING");
  lcd.setCursor(0, 1);
  lcd.print("For Connection");
}

void loop() {
  // Process GPS data
  if (gpsInitialized) {
    // Read GPS data continuously
    while (gpsSerial.available()) {
      char c = GPS.read();
      
      // Check for new NMEA sentence
      if (GPS.newNMEAreceived()) {
        char* nmea = GPS.lastNMEA();
        Serial.println("📡 NMEA: " + String(nmea)); // Debug: show raw NMEA data
        
        if (GPS.parse(nmea)) {
          // Update GPS data
          gpsHasFix = GPS.fix;
          if (gpsHasFix) {
            gpsLatitude = GPS.latitude;
            gpsLongitude = GPS.longitude;
            gpsSatellites = GPS.satellites;
            Serial.println("🎯 GPS Fix acquired: " + String(gpsLatitude, 6) + "," + String(gpsLongitude, 6) + " (" + String(gpsSatellites) + " sats)");
            Serial.println("   HDOP: " + String(GPS.HDOP, 1) + " | Speed: " + String(GPS.speed, 1) + " km/h");
            
            // Send GPS coordinates to Android for plotting (only if not 0.0,0.0)
            if (deviceConnected && pCharacteristic != NULL) {
              if (gpsLatitude != 0.0 || gpsLongitude != 0.0) {
                // Convert from degrees+decimal minutes to decimal degrees
                float latDecimal = GPS.latitudeDegrees + (GPS.latitude / 60.0);
                float lonDecimal = GPS.longitudeDegrees + (GPS.longitude / 60.0);
                
                String gpsData = String(latDecimal, 6) + "," + String(lonDecimal, 6);
                pCharacteristic->setValue(gpsData.c_str());
                pCharacteristic->notify();
                Serial.println("📤 Sent GPS coordinates for plotting: " + gpsData);
                Serial.println("   Raw: " + String(gpsLatitude, 6) + "," + String(gpsLongitude, 6));
                Serial.println("   Converted: " + String(latDecimal, 6) + "," + String(lonDecimal, 6));
              } else {
                Serial.println("⚠️ GPS fix acquired but coordinates are 0.0,0.0 - not sending");
              }
            }
          } else {
            // Show GPS status even without fix
            static unsigned long lastGPSStatus = 0;
            if (millis() - lastGPSStatus >= 10000) { // Every 10 seconds
              Serial.println("🛰️ GPS Status: " + String(GPS.satellites) + " satellites visible, no fix yet");
              Serial.println("   Raw NMEA: " + String(nmea));
              lastGPSStatus = millis();
            }
          }
        } else {
          Serial.println("❌ GPS Parse Error: " + String(nmea));
        }
      }
    }
  }

  // Check for serial input from user
  if (Serial.available() > 0) {
    String userInput = Serial.readStringUntil('\n');
    userInput.trim(); // Remove whitespace
    
    if (userInput.length() > 0) {
      Serial.print("📝 User input: ");
      Serial.println(userInput);
      
      // Send user input to Android app if connected
      if (deviceConnected && pCharacteristic != NULL) {
        String message = "User says: " + userInput;
        pCharacteristic->setValue(message.c_str());
        pCharacteristic->notify();
        Serial.print("📤 Sent to Android: ");
        Serial.println(message);
      } else {
        Serial.println("❌ Not connected to Android app");
      }
    }
  }

  // Send GPS data every 5 seconds when connected (only real coordinates)
  if (deviceConnected) {
    static unsigned long lastSend = 0;
    if (millis() - lastSend >= 5000) {
      if (gpsHasFix && (gpsLatitude != 0.0 || gpsLongitude != 0.0)) {
        // Convert from degrees+decimal minutes to decimal degrees
        float latDecimal = GPS.latitudeDegrees + (GPS.latitude / 60.0);
        float lonDecimal = GPS.longitudeDegrees + (GPS.longitude / 60.0);
        
        String gpsData = String(latDecimal, 6) + "," + String(lonDecimal, 6);
        pCharacteristic->setValue(gpsData.c_str());
        pCharacteristic->notify();
        Serial.println("📡 Sent GPS data: " + gpsData + " (Fix: " + String(gpsSatellites) + " sats)");
      } else {
        Serial.println("📡 GPS Status: No fix or coordinates are 0.0,0.0 - not sending");
      }
      lastSend = millis();
    }
  }
  
  // Update LCD with GPS status every 2 seconds
  static unsigned long lastLCDUpdate = 0;
  if (millis() - lastLCDUpdate >= 2000) {
    if (deviceConnected) {
      lcd.clear();
      lcd.setCursor(0, 0);
      lcd.print("BLE: CONNECTED");
      lcd.setCursor(0, 1);
      if (gpsHasFix) {
        lcd.print("GPS: FIX (" + String(gpsSatellites) + "sats)");
      } else {
        lcd.print("GPS: NO FIX");
      }
    } else {
      lcd.clear();
      lcd.setCursor(0, 0);
      lcd.print("BLE: WAITING");
      lcd.setCursor(0, 1);
      if (gpsHasFix) {
        lcd.print("GPS: FIX (" + String(gpsSatellites) + "sats)");
      } else {
        lcd.print("GPS: NO FIX");
      }
    }
    lastLCDUpdate = millis();
  }
  
  // Handle disconnection
  if (!deviceConnected && oldDeviceConnected) {
    delay(500);
    pServer->startAdvertising();
    Serial.println("🔄 Restarting BLE advertising");
    oldDeviceConnected = deviceConnected;
  }
  
  // Handle connection
  if (deviceConnected && !oldDeviceConnected) {
    oldDeviceConnected = deviceConnected;
  }
  
  delay(100);
}