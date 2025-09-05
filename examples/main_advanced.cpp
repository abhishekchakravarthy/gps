#include <Arduino.h>
#include <Adafruit_GPS.h>
#include <HardwareSerial.h>
#include <Wire.h>
#include <LiquidCrystal_I2C.h>
#include <time.h>

// GPS Configuration
#define GPS_RX_PIN 16  // Connect GPS TX to ESP32-S3 RX (GPIO 16)
#define GPS_TX_PIN -1  // GPS RX not connected (set to -1)
#define GPS_BAUDRATE 9600

// LCD Configuration
#define LCD_I2C_ADDRESS 0x27  // Default I2C address for most LCD displays
#define LCD_COLUMNS 16
#define LCD_ROWS 2

// Battery Configuration
#define BATTERY_PIN 1  // ADC pin for battery voltage reading (GPIO 1)
#define BATTERY_VOLTAGE_DIVIDER 2.0  // Voltage divider ratio
#define BATTERY_FULL_VOLTAGE 4.2  // Full battery voltage
#define BATTERY_EMPTY_VOLTAGE 3.3  // Empty battery voltage

// Time Configuration
#define TIME_ZONE_OFFSET 0  // UTC offset in seconds (adjust for your timezone)
#define DAYLIGHT_SAVING_OFFSET 0  // DST offset in seconds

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
  GPS_INFO,
  TIME_BATTERY,
  COORDINATES
};

DisplayMode currentMode = GPS_INFO;
unsigned long lastModeChange = 0;
const unsigned long MODE_CHANGE_INTERVAL = 4000; // 4 seconds per mode

// Function declarations
void setupGPS();
void readGPS();
void printGPSData();
void printGPSRaw();
void setupTime();
String getCurrentTime();
String getCurrentDate();
float getBatteryVoltage();
int getBatteryPercentage();
String getBatteryStatus();
void updateLCD();
void displayGPSInfo();
void displayTimeBattery();
void displayCoordinates();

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
  
  // Initialize time
  setupTime();
  
  lcd.clear();
  lcd.setCursor(0, 0);
  lcd.print("GPS Ready!");
  lcd.setCursor(0, 1);
  lcd.print("Waiting for fix...");
  
  Serial.println("GPS initialization complete!");
  Serial.println("Time system initialized!");
  Serial.println("Waiting for GPS fix...");
  Serial.println();
}

void loop() {
  // Read GPS data
  readGPS();
  
  // Print GPS data every 3 seconds
  static unsigned long lastPrint = 0;
  if (millis() - lastPrint > 3000) {
    printGPSData();
    updateLCD();
    lastPrint = millis();
  }
  
  // Change display mode every 4 seconds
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
    Serial.print("GPS Time: ");
    Serial.println(currentGPS.timestamp);
  } else {
    Serial.println("Status: NO GPS FIX");
    Serial.print("Satellites visible: ");
    Serial.println(currentGPS.satellites);
  }
  
  // Print time and battery info
  Serial.print("Current Time: ");
  Serial.println(getCurrentTime());
  Serial.print("Current Date: ");
  Serial.println(getCurrentDate());
  Serial.print("Battery: ");
  Serial.print(getBatteryVoltage(), 2);
  Serial.print("V (");
  Serial.print(getBatteryPercentage());
  Serial.println("%)");
  
  Serial.println("================");
  Serial.println();
}

void updateLCD() {
  if (currentGPS.fix) {
    switch (currentMode) {
      case GPS_INFO:
        displayGPSInfo();
        break;
      case TIME_BATTERY:
        displayTimeBattery();
        break;
      case COORDINATES:
        displayCoordinates();
        break;
    }
  } else {
    lcd.clear();
    lcd.setCursor(0, 0);
    lcd.print("NO GPS FIX");
    lcd.setCursor(10, 0);
    lcd.print(getBatteryStatus());
    
    lcd.setCursor(0, 1);
    lcd.print("Sats:");
    lcd.print(currentGPS.satellites);
    lcd.print(" ");
    lcd.print(getCurrentTime());
  }
}

void displayGPSInfo() {
  lcd.clear();
  lcd.setCursor(0, 0);
  lcd.print("GPS FIX");
  lcd.setCursor(8, 0);
  lcd.print("S:");
  lcd.print(currentGPS.satellites);
  lcd.setCursor(12, 0);
  lcd.print(getBatteryStatus());
  
  lcd.setCursor(0, 1);
  lcd.print("ALT:");
  lcd.print((int)currentGPS.altitude);
  lcd.print("m SPD:");
  lcd.print(currentGPS.speed, 1);
}

void displayTimeBattery() {
  lcd.clear();
  lcd.setCursor(0, 0);
  lcd.print("TIME:");
  lcd.print(getCurrentTime());
  
  lcd.setCursor(0, 1);
  lcd.print("BAT:");
  lcd.print(getBatteryVoltage(), 1);
  lcd.print("V ");
  lcd.print(getBatteryPercentage());
  lcd.print("%");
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

void setupTime() {
  // Configure time
  configTime(TIME_ZONE_OFFSET, DAYLIGHT_SAVING_OFFSET, "pool.ntp.org", "time.nist.gov");
  
  Serial.println("Time system configured");
  Serial.println("Waiting for time sync...");
  
  // Wait for time to be set
  time_t now = 0;
  int retry = 0;
  while (now < 24 * 3600 && retry < 10) {
    Serial.print(".");
    delay(500);
    now = time(nullptr);
    retry++;
  }
  
  if (now > 24 * 3600) {
    Serial.println("Time synchronized!");
  } else {
    Serial.println("Time sync failed, using GPS time");
  }
}

String getCurrentTime() {
  time_t now = time(nullptr);
  struct tm timeinfo;
  
  if (getLocalTime(&timeinfo)) {
    char timeString[9];
    strftime(timeString, sizeof(timeString), "%H:%M:%S", &timeinfo);
    return String(timeString);
  } else {
    // Fallback to GPS time if available
    if (currentGPS.timestamp.length() > 0) {
      return currentGPS.timestamp;
    } else {
      return "00:00:00";
    }
  }
}

String getCurrentDate() {
  time_t now = time(nullptr);
  struct tm timeinfo;
  
  if (getLocalTime(&timeinfo)) {
    char dateString[11];
    strftime(dateString, sizeof(dateString), "%Y-%m-%d", &timeinfo);
    return String(dateString);
  } else {
    return "Unknown";
  }
}

float getBatteryVoltage() {
  // Read ADC value
  int adcValue = analogRead(BATTERY_PIN);
  
  // Convert to voltage (ESP32-S3 ADC reference is 3.3V, 12-bit resolution)
  float voltage = (adcValue * 3.3) / 4095.0;
  
  // Apply voltage divider correction
  voltage *= BATTERY_VOLTAGE_DIVIDER;
  
  return voltage;
}

int getBatteryPercentage() {
  float voltage = getBatteryVoltage();
  
  // Calculate percentage based on voltage range
  float percentage = ((voltage - BATTERY_EMPTY_VOLTAGE) / 
                     (BATTERY_FULL_VOLTAGE - BATTERY_EMPTY_VOLTAGE)) * 100.0;
  
  // Clamp to 0-100 range
  if (percentage < 0) percentage = 0;
  if (percentage > 100) percentage = 100;
  
  return (int)percentage;
}

String getBatteryStatus() {
  int percentage = getBatteryPercentage();
  
  if (percentage >= 80) {
    return "BAT";
  } else if (percentage >= 50) {
    return "BAT";
  } else if (percentage >= 20) {
    return "BAT";
  } else {
    return "BAT";
  }
}

void printGPSRaw() {
  // Uncomment this to see the raw NMEA sentences
  Serial.println(GPS.lastNMEA());
}
