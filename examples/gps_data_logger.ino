#include <Arduino.h>
#include <SD.h>
#include <SPI.h>
#include "GPSManager.h"

// SD Card Configuration
#define SD_CS_PIN 5
#define SD_MOSI_PIN 23
#define SD_MISO_PIN 19
#define SD_SCK_PIN 18

// GPS Manager
GPSManager gpsManager(16, -1, 9600); // RX: 16, TX: -1 (not connected), Baud: 9600

// File for logging
File dataFile;

// Logging interval (in milliseconds)
const unsigned long LOG_INTERVAL = 5000; // 5 seconds
unsigned long lastLogTime = 0;

void setup() {
  Serial.begin(115200);
  Serial.println("ESP32-S3 GPS Data Logger");
  Serial.println("========================");
  
  // Initialize SD Card
  SPI.begin(SD_SCK_PIN, SD_MISO_PIN, SD_MOSI_PIN, SD_CS_PIN);
  
  if (!SD.begin(SD_CS_PIN)) {
    Serial.println("SD Card initialization failed!");
    return;
  }
  Serial.println("SD Card initialized successfully");
  
  // Initialize GPS
  if (!gpsManager.begin()) {
    Serial.println("GPS initialization failed!");
    return;
  }
  Serial.println("GPS initialized successfully");
  
  // Create log file with timestamp
  String filename = "/gps_log_" + getTimestamp() + ".csv";
  dataFile = SD.open(filename, FILE_WRITE);
  
  if (dataFile) {
    // Write CSV header
    dataFile.println("Timestamp,Latitude,Longitude,Altitude,Speed,Satellites,Fix");
    dataFile.flush();
    Serial.println("Log file created: " + filename);
  } else {
    Serial.println("Error creating log file!");
  }
  
  Serial.println("Waiting for GPS fix...");
  Serial.println();
}

void loop() {
  // Update GPS data
  gpsManager.update();
  
  // Log data at specified interval
  if (millis() - lastLogTime >= LOG_INTERVAL) {
    logGPSData();
    lastLogTime = millis();
  }
  
  delay(100);
}

void logGPSData() {
  if (!dataFile) {
    Serial.println("Error: Log file not available");
    return;
  }
  
  // Get current timestamp
  String timestamp = getTimestamp();
  
  // Write data to CSV file
  dataFile.print(timestamp);
  dataFile.print(",");
  dataFile.print(gpsManager.getLatitude(), 6);
  dataFile.print(",");
  dataFile.print(gpsManager.getLongitude(), 6);
  dataFile.print(",");
  dataFile.print(gpsManager.getAltitude());
  dataFile.print(",");
  dataFile.print(gpsManager.getSpeed());
  dataFile.print(",");
  dataFile.print(gpsManager.getSatellites());
  dataFile.print(",");
  dataFile.println(gpsManager.hasFix() ? "1" : "0");
  
  // Flush data to ensure it's written to SD card
  dataFile.flush();
  
  // Print to Serial for monitoring
  Serial.println("=== GPS Data Logged ===");
  Serial.print("Time: ");
  Serial.println(timestamp);
  Serial.print("Location: ");
  Serial.println(gpsManager.getLocationString());
  Serial.print("Altitude: ");
  Serial.print(gpsManager.getAltitude());
  Serial.println(" meters");
  Serial.print("Speed: ");
  Serial.print(gpsManager.getSpeed());
  Serial.println(" knots");
  Serial.print("Satellites: ");
  Serial.println(gpsManager.getSatellites());
  Serial.print("Fix: ");
  Serial.println(gpsManager.hasFix() ? "Yes" : "No");
  Serial.println("======================");
  Serial.println();
}

String getTimestamp() {
  // Get current time from GPS or use millis() as fallback
  String timestamp = gpsManager.getTimestamp();
  
  if (timestamp.length() > 0) {
    // Add date if available (you might need to implement date parsing)
    return timestamp;
  } else {
    // Fallback to millis-based timestamp
    unsigned long seconds = millis() / 1000;
    unsigned long hours = seconds / 3600;
    unsigned long minutes = (seconds % 3600) / 60;
    unsigned long secs = seconds % 60;
    
    String timeStr = "";
    if (hours < 10) timeStr += "0";
    timeStr += String(hours) + ":";
    if (minutes < 10) timeStr += "0";
    timeStr += String(minutes) + ":";
    if (secs < 10) timeStr += "0";
    timeStr += String(secs);
    
    return timeStr;
  }
}

// Function to list all log files on SD card
void listLogFiles() {
  File root = SD.open("/");
  
  if (!root) {
    Serial.println("Failed to open directory");
    return;
  }
  
  if (!root.isDirectory()) {
    Serial.println("Not a directory");
    return;
  }
  
  Serial.println("Log files on SD card:");
  File file = root.openNextFile();
  
  while (file) {
    if (!file.isDirectory()) {
      Serial.print("  ");
      Serial.print(file.name());
      Serial.print("  ");
      Serial.print(file.size());
      Serial.println(" bytes");
    }
    file = root.openNextFile();
  }
  
  root.close();
}

// Function to read and display a specific log file
void readLogFile(const char* filename) {
  File file = SD.open(filename);
  
  if (!file) {
    Serial.println("Failed to open file for reading");
    return;
  }
  
  Serial.print("Reading file: ");
  Serial.println(filename);
  Serial.println("==================");
  
  while (file.available()) {
    Serial.write(file.read());
  }
  
  file.close();
  Serial.println("==================");
}
