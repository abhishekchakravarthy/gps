#include <Arduino.h>
#include <WiFi.h>
#include <WebServer.h>
#include "GPSManager.h"

// WiFi Configuration
const char* ssid = "YOUR_WIFI_SSID";
const char* password = "YOUR_WIFI_PASSWORD";

// Web Server
WebServer server(80);

// GPS Manager
GPSManager gpsManager(16, -1, 9600); // RX: 16, TX: -1 (not connected), Baud: 9600

// HTML Page
const char index_html[] PROGMEM = R"rawliteral(
<!DOCTYPE HTML>
<html>
<head>
  <title>ESP32-S3 GPS Tracker</title>
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <style>
    body { font-family: Arial; text-align: center; margin: 0px auto; padding: 20px; }
    .card { background-color: white; box-shadow: 2px 2px 12px 1px rgba(140,140,140,.5); }
    .card-header { background-color: #4CAF50; color: white; padding: 10px; }
    .card-body { padding: 20px; }
    .gps-data { font-size: 18px; margin: 10px 0; }
    .status { font-weight: bold; }
    .fix { color: green; }
    .no-fix { color: red; }
    .refresh-btn { background-color: #4CAF50; color: white; padding: 10px 20px; border: none; cursor: pointer; margin: 10px; }
    .refresh-btn:hover { background-color: #45a049; }
  </style>
</head>
<body>
  <div class="card">
    <div class="card-header">
      <h2>ESP32-S3 GPS Tracker</h2>
    </div>
    <div class="card-body">
      <div class="gps-data">
        <div class="status" id="status">Status: Checking...</div>
        <div id="location">Location: --</div>
        <div id="altitude">Altitude: --</div>
        <div id="speed">Speed: --</div>
        <div id="satellites">Satellites: --</div>
        <div id="timestamp">Time: --</div>
      </div>
      <button class="refresh-btn" onclick="updateGPS()">Refresh GPS Data</button>
      <button class="refresh-btn" onclick="location.reload()">Reload Page</button>
    </div>
  </div>
  <script>
    function updateGPS() {
      fetch('/gps-data')
        .then(response => response.json())
        .then(data => {
          document.getElementById('status').innerHTML = 'Status: ' + (data.fix ? '<span class="fix">GPS FIX</span>' : '<span class="no-fix">NO GPS FIX</span>');
          document.getElementById('location').innerHTML = 'Location: ' + data.location;
          document.getElementById('altitude').innerHTML = 'Altitude: ' + data.altitude + ' meters';
          document.getElementById('speed').innerHTML = 'Speed: ' + data.speed + ' knots';
          document.getElementById('satellites').innerHTML = 'Satellites: ' + data.satellites;
          document.getElementById('timestamp').innerHTML = 'Time: ' + data.timestamp;
        })
        .catch(error => {
          console.error('Error:', error);
          document.getElementById('status').innerHTML = 'Status: <span class="no-fix">Error</span>';
        });
    }
    
    // Auto-refresh every 5 seconds
    setInterval(updateGPS, 5000);
    
    // Initial load
    updateGPS();
  </script>
</body>
</html>
)rawliteral";

void setup() {
  Serial.begin(115200);
  
  // Initialize GPS
  if (!gpsManager.begin()) {
    Serial.println("GPS initialization failed!");
    return;
  }
  
  // Connect to WiFi
  WiFi.begin(ssid, password);
  Serial.print("Connecting to WiFi");
  
  while (WiFi.status() != WL_CONNECTED) {
    delay(500);
    Serial.print(".");
  }
  
  Serial.println();
  Serial.print("Connected to WiFi. IP address: ");
  Serial.println(WiFi.localIP());
  
  // Setup web server routes
  server.on("/", HTTP_GET, handleRoot);
  server.on("/gps-data", HTTP_GET, handleGPSData);
  
  // Start server
  server.begin();
  Serial.println("HTTP server started");
}

void loop() {
  // Update GPS data
  gpsManager.update();
  
  // Handle web server clients
  server.handleClient();
  
  delay(100);
}

void handleRoot() {
  server.send(200, "text/html", index_html);
}

void handleGPSData() {
  // Create JSON response
  StaticJsonDocument<512> doc;
  
  doc["fix"] = gpsManager.hasFix();
  doc["location"] = gpsManager.getLocationString();
  doc["altitude"] = gpsManager.getAltitude();
  doc["speed"] = gpsManager.getSpeed();
  doc["satellites"] = gpsManager.getSatellites();
  doc["timestamp"] = gpsManager.getTimestamp();
  
  String response;
  serializeJson(doc, response);
  
  server.send(200, "application/json", response);
}
