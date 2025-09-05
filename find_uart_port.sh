#!/bin/bash

echo "=== ESP32-S3 UART Port Detection ==="
echo

echo "1. Checking for USB serial devices..."
if ls /dev/ttyUSB* 2>/dev/null; then
    echo "Found USB serial devices!"
else
    echo "No USB serial devices found."
fi

echo
echo "2. Checking for ACM devices..."
if ls /dev/ttyACM* 2>/dev/null; then
    echo "Found ACM devices!"
else
    echo "No ACM devices found."
fi

echo
echo "3. Available serial ports:"
ls /dev/ttyS* 2>/dev/null | head -10

echo
echo "4. USB devices:"
lsusb | grep -i serial

echo
echo "=== Instructions ==="
echo "1. Connect your ESP32-S3 via UART"
echo "2. Run this script again"
echo "3. Look for new devices in the output"
echo "4. Update platformio.ini with the correct port"




