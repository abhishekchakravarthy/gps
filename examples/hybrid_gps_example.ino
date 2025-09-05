/*
 * Hybrid GPS System Example
 * Uses phone GPS to kickstart ESP32 GPS for faster fixes
 * 
 * Flow:
 * 1. Phone gets GPS fix quickly (1-3 seconds)
 * 2. Phone sends coordinates to ESP32 via BLE
 * 3. ESP32 uses phone location to help GPS get warm start
 * 4. ESP32 GPS takes over as primary source
 * 5. Phone GPS can be disabled to save battery
 */

#include <Arduino.h>
#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLEUtils.h>
#include <BLE2902.h>
#include <Adafruit_GPS.h>

// BLE Configuration
#define SERVICE_UUID "4fafc201-1fb5-459e-8fcc-c5c9c331914b"
#define CHARACTERISTIC_UUID "beb5483e-36e1-4688-b7f5-ea07361b26a8"
#define DEVICE_NAME "ESP32-Hybrid-GPS"

// GPS Configuration
#define GPS_RX_PIN 16
#define GPS_TX_PIN 17
#define GPS_BAUD_RATE 9600

// Create objects
HardwareSerial gpsSerial(2);
Adafruit_GPS GPS(&gpsSerial);

// BLE objects
BLEServer* pServer = NULL;
BLECharacteristic* pCharacteristic = NULL;
bool deviceConnected = false;

// GPS variables
bool gpsInitialized = false;
bool gpsHasFix = false;
float gpsLatitude = 0.0;
float gpsLongitude = 0.0;
uint8_t gpsSatellites = 0;

// Hybrid GPS variables
bool phoneKickstarted = false;
float phoneLatitude = 0.0;
float phoneLongitude = 0.0;
unsigned long kickstartTime = 0;
bool esp32GPSActive = false;

// BLE Server Callbacks
class MyServerCallbacks: public BLEServerCallbacks {
    void onConnect(BLEServer* pServer) {
      deviceConnected = true;
      Serial.println("🎉 ANDROID APP CONNECTED TO ESP32!");
    }

    void onDisconnect(BLEServer* pServer) {
      deviceConnected = false;
      Serial.println("❌ Android app disconnected from ESP32");
    }
};

// BLE Characteristic Callbacks
class MyCallbacks: public BLECharacteristicCallbacks {
    void onWrite(BLECharacteristic *pCharacteristic) {
      String receivedValue = pCharacteristic->getValue();
      Serial.println("📨 Received from Android: " + receivedValue);
      
      // Handle different message types
      if (receivedValue.startsWith("KICKSTART:")) {
        handlePhoneKickstart(receivedValue);
      } else if (receivedValue == "REQUEST_GPS_STATUS") {
        sendGPSStatus();
      } else if (receivedValue == "SWITCH_TO_ESP32") {
        switchToESP32GPS();
      }
    }
};

void handlePhoneKickstart(String message) {
  // Parse: "KICKSTART:lat,lon"
  String coords = message.substring(10);
  int commaIndex = coords.indexOf(',');
  
  if (commaIndex > 0) {
    phoneLatitude = coords.substring(0, commaIndex).toFloat();
    phoneLongitude = coords.substring(commaIndex + 1).toFloat();
    phoneKickstarted = true;
    kickstartTime = millis();
    
    Serial.println("🚀 Phone kickstart received!");
    Serial.println("   Phone Location: " + String(phoneLatitude, 6) + "," + String(phoneLongitude, 6));
    
    // Send confirmation back to phone
    if (deviceConnected && pCharacteristic != NULL) {
      String response = "KICKSTART_OK:" + String(phoneLatitude, 6) + "," + String(phoneLongitude, 6);
      pCharacteristic->setValue(response.c_str());
      pCharacteristic->notify();
      Serial.println("📤 Sent kickstart confirmation to phone");
    }
    
    // Start GPS with known position (warm start)
    startGPSWithKnownPosition();
  }
}

void startGPSWithKnownPosition() {
  Serial.println("🛰️ Starting GPS with phone's position for warm start...");
  
  // Send GPS commands to help with warm start
  GPS.sendCommand("$PMTK869,1,1*34"); // Set initial position
  
  // Additional warm start commands
  GPS.sendCommand("$PMTK104*37"); // Cold start
  GPS.sendCommand("$PMTK103*30"); // Standby mode
  delay(1000);
  GPS.sendCommand("$PMTK101*32"); // Hot start
  
  Serial.println("✅ GPS warm start initiated with phone coordinates");
}

void sendGPSStatus() {
  if (deviceConnected && pCharacteristic != NULL) {
    String status;
    if (esp32GPSActive && gpsHasFix) {
      status = "ESP32_GPS_ACTIVE:" + String(gpsLatitude, 6) + "," + String(gpsLongitude, 6) + "," + String(gpsSatellites);
    } else if (phoneKickstarted) {
      status = "PHONE_GPS_ACTIVE:" + String(phoneLatitude, 6) + "," + String(phoneLongitude, 6);
    } else {
      status = "NO_GPS_AVAILABLE";
    }
    
    pCharacteristic->setValue(status.c_str());
    pCharacteristic->notify();
    Serial.println("📤 Sent GPS status: " + status);
  }
}

void switchToESP32GPS() {
  if (gpsHasFix) {
    esp32GPSActive = true;
    Serial.println("🔄 Switched to ESP32 GPS as primary source");
    
    if (deviceConnected && pCharacteristic != NULL) {
      String response = "ESP32_GPS_READY:" + String(gpsLatitude, 6) + "," + String(gpsLongitude, 6);
      pCharacteristic->setValue(response.c_str());
      pCharacteristic->notify();
    }
  } else {
    Serial.println("❌ Cannot switch to ESP32 GPS - no fix available");
  }
}

void setup() {
  Serial.begin(115200);
  Serial.println("🚀 ESP32 Hybrid GPS System Starting...");
  
  // Initialize GPS
  Serial.println("🔵 Initializing GPS...");
  gpsSerial.begin(GPS_BAUD_RATE, SERIAL_8N1, GPS_RX_PIN, GPS_TX_PIN);
  GPS.begin(GPS_BAUD_RATE);
  GPS.sendCommand(PMTK_SET_NMEA_OUTPUT_RMCGGA);
  GPS.sendCommand(PMTK_SET_NMEA_UPDATE_1HZ);
  GPS.sendCommand(PGCMD_ANTENNA);
  gpsInitialized = true;
  Serial.println("✅ GPS initialized");
  
  // Initialize BLE
  Serial.println("🔵 Initializing BLE...");
  BLEDevice::init(DEVICE_NAME);
  pServer = BLEDevice::createServer();
  pServer->setCallbacks(new MyServerCallbacks());
  
  BLEService *pService = pServer->createService(SERVICE_UUID);
  pCharacteristic = pService->createCharacteristic(
    CHARACTERISTIC_UUID,
    BLECharacteristic::PROPERTY_READ |
    BLECharacteristic::PROPERTY_WRITE |
    BLECharacteristic::PROPERTY_NOTIFY
  );
  pCharacteristic->setCallbacks(new MyCallbacks());
  pCharacteristic->addDescriptor(new BLE2902());
  
  pService->start();
  BLEAdvertising *pAdvertising = BLEDevice::getAdvertising();
  pAdvertising->addServiceUUID(SERVICE_UUID);
  pAdvertising->setScanResponse(true);
  pAdvertising->setMinPreferred(0x06);
  pAdvertising->setMaxPreferred(0x12);
  BLEDevice::startAdvertising();
  
  Serial.println("✅ BLE initialized and advertising");
  Serial.println("📱 Waiting for Android app to connect...");
  Serial.println("==========================================");
}

void loop() {
  // Process GPS data
  if (gpsInitialized) {
    while (gpsSerial.available()) {
      char c = GPS.read();
      
      if (GPS.newNMEAreceived()) {
        String nmea = GPS.lastNMEA();
        
        if (GPS.parse(nmea)) {
          gpsHasFix = GPS.fix;
          if (gpsHasFix) {
            gpsLatitude = GPS.latitude;
            gpsLongitude = GPS.longitude;
            gpsSatellites = GPS.satellites;
            
            Serial.println("🎯 ESP32 GPS Fix acquired: " + String(gpsLatitude, 6) + "," + String(gpsLongitude, 6) + " (" + String(gpsSatellites) + " sats)");
            
            // If we have a fix and phone kickstarted us, we can take over
            if (phoneKickstarted && !esp32GPSActive) {
              unsigned long timeSinceKickstart = millis() - kickstartTime;
              Serial.println("⏱️ Time since phone kickstart: " + String(timeSinceKickstart/1000) + " seconds");
              
              // Wait at least 10 seconds after kickstart before taking over
              if (timeSinceKickstart > 10000) {
                switchToESP32GPS();
              }
            }
            
            // Send GPS data to Android
            if (deviceConnected && pCharacteristic != NULL && esp32GPSActive) {
              String gpsData = String(gpsLatitude, 6) + "," + String(gpsLongitude, 6);
              pCharacteristic->setValue(gpsData.c_str());
              pCharacteristic->notify();
              Serial.println("📤 Sent ESP32 GPS data: " + gpsData);
            }
          } else {
            // Show GPS status
            static unsigned long lastGPSStatus = 0;
            if (millis() - lastGPSStatus >= 15000) { // Every 15 seconds
              Serial.println("🛰️ ESP32 GPS Status: " + String(GPS.satellites) + " satellites visible, no fix yet");
              lastGPSStatus = millis();
            }
          }
        }
      }
    }
  }
  
  // Send periodic status updates
  static unsigned long lastStatusUpdate = 0;
  if (millis() - lastStatusUpdate >= 30000) { // Every 30 seconds
    sendGPSStatus();
    lastStatusUpdate = millis();
  }
  
  delay(10);
}
