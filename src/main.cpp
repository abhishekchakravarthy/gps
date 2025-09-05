#include <Arduino.h>
#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLEUtils.h>
#include <BLE2902.h>
#include <Wire.h>
#include <LiquidCrystal_I2C.h>

// BLE Configuration - MUST match Android app UUIDs
#define SERVICE_UUID "4fafc201-1fb5-459e-8fcc-c5c9c331914b"
#define CHARACTERISTIC_UUID "beb5483e-36e1-4688-b7f5-ea07361b26a8"
#define DEVICE_NAME "ESP32-GPS-Tracker"

// LCD Configuration
#define LCD_I2C_ADDRESS 0x27
#define LCD_COLUMNS 16
#define LCD_ROWS 2
#define SDA_PIN 25
#define SCL_PIN 26

// Create objects
LiquidCrystal_I2C lcd(LCD_I2C_ADDRESS, LCD_COLUMNS, LCD_ROWS);

// BLE objects
BLEServer* pServer = NULL;
BLECharacteristic* pCharacteristic = NULL;
bool deviceConnected = false;
bool oldDeviceConnected = false;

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
      lcd.print("Android App");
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

  // Send test data every 5 seconds when connected
  if (deviceConnected) {
    static unsigned long lastSend = 0;
    if (millis() - lastSend >= 5000) {
      String testData = "Test data from ESP32: " + String(millis());
      pCharacteristic->setValue(testData.c_str());
      pCharacteristic->notify();
      Serial.println("📤 Sent test data: " + testData);
      lastSend = millis();
    }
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