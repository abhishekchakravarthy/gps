/*
 * ESP32 BLE GPS Server - Simple Example
 * 
 * This example creates a BLE server that:
 * 1. Reads GPS data from a GPS module
 * 2. Advertises as "ESP32-GPS-Tracker"
 * 3. Sends GPS coordinates via BLE to connected Android app
 * 
 * Hardware Connections:
 * - GPS TX -> ESP32 GPIO 27 (RX)
 * - GPS VCC -> 3.3V
 * - GPS GND -> GND
 * 
 * Android App:
 * - Use the existing GPSMapper app
 * - Click "GPS Source" button
 * - Select "ESP32-GPS-Tracker" from the list
 * - The app will receive GPS coordinates automatically
 */

#include <Arduino.h>
#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLEUtils.h>
#include <BLE2902.h>
#include <Adafruit_GPS.h>
#include <HardwareSerial.h>

// GPS Configuration
#define GPS_RX_PIN 27  // GPIO 27 for GPS RX
#define GPS_BAUD 9600

// BLE Configuration - MUST match Android app UUIDs
#define SERVICE_UUID "4fafc201-1fb5-459e-8fcc-c5c9c331914b"
#define CHARACTERISTIC_UUID "beb5483e-36e1-4688-b7f5-ea07361b26a8"
#define DEVICE_NAME "ESP32-GPS-Tracker"

// Create GPS objects
HardwareSerial GPSSerial(1);
Adafruit_GPS GPS(&GPSSerial);

// BLE objects
BLEServer* pServer = NULL;
BLECharacteristic* pCharacteristic = NULL;
bool deviceConnected = false;
bool oldDeviceConnected = false;

// GPS data
struct GPSData {
  float latitude;
  float longitude;
  float altitude;
  float speed;
  int satellites;
  bool fix;
  String timestamp;
};

GPSData currentGPS;

// BLE Server Callbacks
class MyServerCallbacks: public BLEServerCallbacks {
    void onConnect(BLEServer* pServer) {
      deviceConnected = true;
      Serial.println("✅ Android app connected to BLE");
    };

    void onDisconnect(BLEServer* pServer) {
      deviceConnected = false;
      Serial.println("❌ Android app disconnected from BLE");
    }
};

// BLE Characteristic Callbacks
class MyCallbacks: public BLECharacteristicCallbacks {
    void onWrite(BLECharacteristic *pCharacteristic) {
      std::string rxValue = pCharacteristic->getValue();
      if (rxValue.length() > 0) {
        Serial.println("📱 Received from Android: " + String(rxValue.c_str()));
      }
    }
};

void setup() {
  Serial.begin(115200);
  Serial.println("🚀 Starting ESP32 BLE GPS Server...");
  
  // Initialize GPS
  setupGPS();
  
  // Initialize BLE
  setupBLE();
  
  Serial.println("✅ ESP32 BLE GPS Server Ready!");
  Serial.println("📱 Device Name: " + String(DEVICE_NAME));
  Serial.println("🔗 Service UUID: " + String(SERVICE_UUID));
  Serial.println("📡 Characteristic UUID: " + String(CHARACTERISTIC_UUID));
  Serial.println("🌍 Waiting for GPS fix and Android connection...");
}

void loop() {
  // Read GPS data
  readGPS();
  
  // Send GPS data via BLE if connected
  if (deviceConnected) {
    sendGPSData();
  }
  
  // Handle BLE disconnection
  if (!deviceConnected && oldDeviceConnected) {
    delay(500); // give the bluetooth stack the chance to get things ready
    pServer->startAdvertising(); // restart advertising
    Serial.println("🔄 Restarting BLE advertising");
    oldDeviceConnected = deviceConnected;
  }
  
  // Handle BLE connection
  if (deviceConnected && !oldDeviceConnected) {
    oldDeviceConnected = deviceConnected;
  }
  
  delay(1000); // Send data every second
}

void setupGPS() {
  Serial.println("🌍 Initializing GPS...");
  
  // Initialize GPS serial communication (RX only)
  GPSSerial.begin(GPS_BAUD, SERIAL_8N1, GPS_RX_PIN, -1);
  
  // Configure GPS
  GPS.begin(GPS_BAUD);
  
  // Set GPS update rate to 1Hz
  GPS.sendCommand(PMTK_SET_NMEA_UPDATE_1HZ);
  
  // Enable RMC (recommended minimum) and GGA (fix data) including altitude
  GPS.sendCommand(PMTK_SET_NMEA_OUTPUT_RMCGGA);
  
  // Request a hot start
  GPS.sendCommand(PMTK_SET_NMEA_OUTPUT_RMCGGA);
  
  Serial.println("✅ GPS initialized successfully!");
}

void setupBLE() {
  Serial.println("📡 Initializing BLE...");
  
  // Initialize BLE device
  BLEDevice::init(DEVICE_NAME);
  
  // Create BLE server
  pServer = BLEDevice::createServer();
  pServer->setCallbacks(new MyServerCallbacks());
  
  // Create BLE service
  BLEService *pService = pServer->createService(SERVICE_UUID);
  
  // Create BLE characteristic
  pCharacteristic = pService->createCharacteristic(
                      CHARACTERISTIC_UUID,
                      BLECharacteristic::PROPERTY_READ |
                      BLECharacteristic::PROPERTY_WRITE |
                      BLECharacteristic::PROPERTY_NOTIFY
                    );
  
  // Set characteristic callbacks
  pCharacteristic->setCallbacks(new MyCallbacks());
  
  // Create descriptor for notifications
  pCharacteristic->addDescriptor(new BLE2902());
  
  // Start the service
  pService->start();
  
  // Start advertising
  BLEAdvertising *pAdvertising = BLEDevice::getAdvertising();
  pAdvertising->addServiceUUID(SERVICE_UUID);
  pAdvertising->setScanResponse(true);
  pAdvertising->setMinPreferred(0x06);  // functions that help with iPhone connections issue
  pAdvertising->setMaxPreferred(0x12);
  BLEDevice::startAdvertising();
  
  Serial.println("✅ BLE initialized successfully!");
  Serial.println("🔍 Waiting for Android app to connect...");
}

void readGPS() {
  // Read a sentence from GPS
  char c = GPS.read();
  
  // If a sentence is received, parse it
  if (GPS.newNMEAreceived()) {
    if (!GPS.parse(GPS.lastNMEA())) {
      return; // Failed to parse
    }
    
    // Update GPS data structure
    currentGPS.latitude = GPS.latitude;
    currentGPS.longitude = GPS.longitude;
    currentGPS.altitude = GPS.altitude;
    currentGPS.speed = GPS.speed;
    currentGPS.satellites = GPS.satellites;
    currentGPS.fix = GPS.fix;
    
    // Create timestamp
    currentGPS.timestamp = "";
    if (GPS.hour < 10) currentGPS.timestamp += "0";
    currentGPS.timestamp += String(GPS.hour) + ":";
    if (GPS.minute < 10) currentGPS.timestamp += "0";
    currentGPS.timestamp += String(GPS.minute) + ":";
    if (GPS.seconds < 10) currentGPS.timestamp += "0";
    currentGPS.timestamp += String(GPS.seconds);
    
    // Print GPS data to serial
    printGPSData();
  }
}

void sendGPSData() {
  if (currentGPS.fix) {
    // Format GPS data as "latitude,longitude" (matches Android app expectation)
    String gpsData = String(currentGPS.latitude, 6) + "," + String(currentGPS.longitude, 6);
    
    // Send via BLE
    pCharacteristic->setValue(gpsData.c_str());
    pCharacteristic->notify();
    
    Serial.println("📤 Sent GPS data: " + gpsData);
  } else {
    // Send "no fix" message
    String noFixData = "0.0,0.0";
    pCharacteristic->setValue(noFixData.c_str());
    pCharacteristic->notify();
    
    Serial.println("❌ No GPS fix - sent: " + noFixData);
  }
}

void printGPSData() {
  Serial.println("=== GPS Data ===");
  
  if (currentGPS.fix) {
    Serial.println("Status: ✅ GPS FIX");
    Serial.print("Location: ");
    Serial.print(currentGPS.latitude, 6);
    Serial.print(", ");
    Serial.println(currentGPS.longitude, 6);
    Serial.print("Altitude: ");
    Serial.print(currentGPS.altitude);
    Serial.println(" meters");
    Serial.print("Speed: ");
    Serial.print(currentGPS.speed);
    Serial.println(" knots");
    Serial.print("Satellites: ");
    Serial.println(currentGPS.satellites);
    Serial.print("Time: ");
    Serial.println(currentGPS.timestamp);
  } else {
    Serial.println("Status: ❌ NO GPS FIX");
    Serial.print("Satellites visible: ");
    Serial.println(currentGPS.satellites);
  }
  
  Serial.println("================");
}

