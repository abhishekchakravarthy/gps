#include <Arduino.h>
#include <Adafruit_GPS.h>
#include <HardwareSerial.h>
#include <Wire.h>
#include <LiquidCrystal_I2C.h>

// GPS Configuration
#define GPS_RX_PIN 16  // Connect GPS TX to ESP32-S3 RX (GPIO 16)
#define GPS_TX_PIN -1  // GPS RX not connected (set to -1)
#define GPS_BAUDRATE 9600

// LCD Configuration
#define LCD_I2C_ADDRESS 0x27  // Default I2C address for most LCD displays
#define LCD_COLUMNS 16
#define LCD_ROWS 2

// Create GPS object using Hardware Serial
HardwareSerial GPSSerial(1); // Use UART1
Adafruit_GPS GPS(&GPSSerial);

// Create LCD object
LiquidCrystal_I2C lcd(LCD_I2C_ADDRESS, LCD_COLUMNS, LCD_ROWS);

// GPS data structure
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

// Display modes
enum DisplayMode {
  COORDINATES,
  ALTITUDE_SPEED,
  TIME_SATELLITES
};

DisplayMode currentMode = COORDINATES;
unsigned long lastModeChange = 0;
const unsigned long MODE_CHANGE_INTERVAL = 3000; // 3 seconds per mode

// Function declarations
void setupGPS();
void readGPS();
void printGPSData();
void printGPSRaw();
void updateLCD();
void displayCoordinates();
void displayAltitudeSpeed();
void displayTimeSatellites();

void setup() {
  // Initialize Serial Monitor
  Serial.begin(115200);
  Serial.println("ESP32-S3 GPS Reader with LCD");
  Serial.println("============================");
  
  // Initialize I2C for LCD with custom pins
  Wire.begin(17, 18); // SDA: GPIO 17, SCL: GPIO 18
  
  // Initialize LCD
  lcd.init();
  lcd.backlight();
  lcd.clear();
  lcd.setCursor(0, 0);
  lcd.print("ESP32-S3 GPS");
  lcd.setCursor(0, 1);
  lcd.print("Initializing...");
  
  delay(2000);
  
  // Initialize GPS
  setupGPS();
  
  lcd.clear();
  lcd.setCursor(0, 0);
  lcd.print("GPS Ready!");
  lcd.setCursor(0, 1);
  lcd.print("Waiting for fix...");
  
  Serial.println("GPS initialization complete!");
  Serial.println("Waiting for GPS fix...");
  Serial.println();
}

void loop() {
  // Read GPS data
  readGPS();
  
  // Print GPS data every 2 seconds
  static unsigned long lastPrint = 0;
  if (millis() - lastPrint > 2000) {
    printGPSData();
    updateLCD();
    lastPrint = millis();
  }
  
  // Change display mode every 3 seconds
  if (millis() - lastModeChange > MODE_CHANGE_INTERVAL) {
    currentMode = (DisplayMode)((currentMode + 1) % 3);
    lastModeChange = millis();
  }
  
  // Small delay to prevent overwhelming the system
  delay(100);
}

void setupGPS() {
  // Initialize GPS serial communication (RX only)
  GPSSerial.begin(GPS_BAUDRATE, SERIAL_8N1, GPS_RX_PIN, -1);
  
  // Configure GPS
  GPS.begin(GPS_BAUDRATE);
  
  // Set GPS update rate to 1Hz
  GPS.sendCommand(PMTK_SET_NMEA_UPDATE_1HZ);
  
  // Enable RMC (recommended minimum) and GGA (fix data) including altitude
  GPS.sendCommand(PMTK_SET_NMEA_OUTPUT_RMCGGA);
  
  // Enable "minimum sentences" (not quite minimum, as we need RMC and GGA for fix)
  GPS.sendCommand(PMTK_SET_NMEA_OUTPUT_RMCGGA);
  
  // Set the update rate
  GPS.sendCommand(PMTK_SET_NMEA_UPDATE_1HZ);
  
  // Request a hot start
  GPS.sendCommand(PMTK_SET_NMEA_OUTPUT_RMCGGA);
  
  Serial.println("GPS module configured");
}

void readGPS() {
  // Read a sentence from GPS
  char c = GPS.read();
  
  // If a sentence is received, we can check the checksum, parse it...
  if (GPS.newNMEAreceived()) {
    // A tricky thing here is if we print the NMEA sentence, or data
    // we end up not listening and catching other sentences!
    // So be very wary if this OUTPUT is necessary for debugging
    // printGPSRaw();
    
    // this also sets the newNMEAreceived() flag to false
    if (!GPS.parse(GPS.lastNMEA())) {
      // This also sets the newNMEAreceived() flag to false
      return; // we can fail to parse a sentence in which case we should just wait for another
    }
    
    // Update GPS data structure
    currentGPS.latitude = GPS.latitude;
    currentGPS.longitude = GPS.longitude;
    currentGPS.altitude = GPS.altitude;
    currentGPS.speed = GPS.speed;
    currentGPS.satellites = GPS.satellites;
    currentGPS.fix = GPS.fix;
    
    // Create timestamp
    if (GPS.hour < 10) currentGPS.timestamp += "0";
    currentGPS.timestamp += String(GPS.hour) + ":";
    if (GPS.minute < 10) currentGPS.timestamp += "0";
    currentGPS.timestamp += String(GPS.minute) + ":";
    if (GPS.seconds < 10) currentGPS.timestamp += "0";
    currentGPS.timestamp += String(GPS.seconds);
  }
}

void printGPSData() {
  Serial.println("=== GPS Data ===");
  
  if (currentGPS.fix) {
    Serial.println("Status: GPS FIX");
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
    Serial.println("Status: NO GPS FIX");
    Serial.print("Satellites visible: ");
    Serial.println(currentGPS.satellites);
  }
  
  Serial.println("================");
  Serial.println();
}

void updateLCD() {
  if (currentGPS.fix) {
    switch (currentMode) {
      case COORDINATES:
        displayCoordinates();
        break;
      case ALTITUDE_SPEED:
        displayAltitudeSpeed();
        break;
      case TIME_SATELLITES:
        displayTimeSatellites();
        break;
    }
  } else {
    lcd.clear();
    lcd.setCursor(0, 0);
    lcd.print("NO GPS FIX");
    lcd.setCursor(0, 1);
    lcd.print("Sats:");
    lcd.print(currentGPS.satellites);
    lcd.print(" Searching...");
  }
}

void displayCoordinates() {
  lcd.clear();
  lcd.setCursor(0, 0);
  lcd.print("LAT:");
  lcd.print(String(currentGPS.latitude, 4));
  
  lcd.setCursor(0, 1);
  lcd.print("LON:");
  lcd.print(String(currentGPS.longitude, 4));
}

void displayAltitudeSpeed() {
  lcd.clear();
  lcd.setCursor(0, 0);
  lcd.print("ALT:");
  lcd.print((int)currentGPS.altitude);
  lcd.print("m");
  
  lcd.setCursor(0, 1);
  lcd.print("SPD:");
  lcd.print(currentGPS.speed, 1);
  lcd.print("kts");
}

void displayTimeSatellites() {
  lcd.clear();
  lcd.setCursor(0, 0);
  lcd.print("TIME:");
  lcd.print(currentGPS.timestamp);
  
  lcd.setCursor(0, 1);
  lcd.print("SATS:");
  lcd.print(currentGPS.satellites);
}

void printGPSRaw() {
  // Uncomment this to see the raw NMEA sentences
  Serial.println(GPS.lastNMEA());
}
