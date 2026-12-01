// MÃ ĐIỀU KHIỂN KHÓA XE ESP32 + KEYPAD TTP223 (5 NÚT) + WEB + API ANDROID
// LED ở chân 18, KEY_5 ở chân 14 (hoặc 15 tùy đấu nối)

#include <WiFi.h>
#include <WebServer.h>

// --- CẤU HÌNH WIFI AP ---
const char* ssid = "BIMBIM";
const char* password = "173257380";
IPAddress localIP(10, 10, 10, 10);

// --- CẤU HÌNH CHÂN GPIO ---
const int RELAY_UL_PIN = 26;   // SSR Unlock
const int RELAY_L_PIN  = 25;   // SSR Lock
const int ENGINE_PIN   = 27;   // Đọc trạng thái động cơ

// Keypad TTP223 (5 nút)
const int KEY_1 = 5;   // Nút 1
const int KEY_2 = 17;  // Nút 2
const int KEY_3 = 32;  // Nút 3
const int KEY_4 = 33;  // Nút 4
const int KEY_5 = 14;  // Nút 5
const int LED_INDICATOR = 18;  // LED báo nhập (chân 18)

// --- MẬT KHẨU (6 số) ---
const String UNLOCK_CODE = "143225";  // Mở khóa
const String LOCK_CODE   = "111444";  // Khóa

// --- THỜI GIAN ---
const unsigned long ENGINE_OFF_TIMEOUT = 30000;
const unsigned long RELAY_PULSE = 300;
const unsigned long START_PULSE_INTERVAL = 800;
const unsigned long KEY_DEBOUNCE = 200;
const unsigned long INPUT_TIMEOUT = 10000;

// Thời gian LED
const unsigned long LED_ON_TIME = 100;
const unsigned long LED_BLINK_ON = 100;
const unsigned long LED_BLINK_OFF = 100;

// --- BIẾN TRẠNG THÁI ---
WebServer server(80);
unsigned long lastEngineOnTime = 0;
bool engineWasOn = false;
bool waitingForLock = false;

String inputCode = "";
unsigned long lastKeyPress = 0;

bool keyPressed[5] = {false, false, false, false, false};
unsigned long lastDebounce[5] = {0, 0, 0, 0, 0};

unsigned long ledStartTime = 0;
bool ledOn = false;
bool blinking = false;
int blinkCount = 0;

void pulseRelay(int pin) {
    digitalWrite(pin, LOW);
    Serial.printf("-> Kích hoạt relay %d (0.3s)\n", pin);
    delay(RELAY_PULSE);
    digitalWrite(pin, HIGH);
}

void executeStartSequence() {
    Serial.println("Khởi động từ xa...");
    for (int i = 0; i < 3; i++) {
        pulseRelay(RELAY_L_PIN);
        if (i < 2) delay(START_PULSE_INTERVAL);
    }
}

void checkEngineStatus() {
    unsigned long currentTime = millis();
    bool engineOn = (digitalRead(ENGINE_PIN) == LOW);

    if (engineOn) {
        lastEngineOnTime = currentTime;
        engineWasOn = true;
        waitingForLock = false;
    }
    else if (engineWasOn && !waitingForLock) {
        waitingForLock = true;
        Serial.println("Động cơ tắt. Đợi 30s để tự động khóa...");
    }
   
    if (waitingForLock && (currentTime - lastEngineOnTime >= ENGINE_OFF_TIMEOUT)) {
        Serial.println("Hết 30s -> TỰ ĐỘNG KHÓA");
        pulseRelay(RELAY_L_PIN);
        engineWasOn = false;
        waitingForLock = false;
    }
}

void updateLED() {
    unsigned long now = millis();

    if (blinking) {
        if (blinkCount < 3) {
            if (digitalRead(LED_INDICATOR) == HIGH) {
                if (now - ledStartTime >= LED_BLINK_ON) {
                    digitalWrite(LED_INDICATOR, LOW);
                    ledStartTime = now;
                }
            } else {
                if (now - ledStartTime >= LED_BLINK_OFF) {
                    digitalWrite(LED_INDICATOR, HIGH);
                    ledStartTime = now;
                    blinkCount++;
                }
            }
        } else {
            digitalWrite(LED_INDICATOR, LOW);
            blinking = false;
            blinkCount = 0;
        }
    }
    else if (ledOn) {
        if (now - ledStartTime >= LED_ON_TIME) {
            digitalWrite(LED_INDICATOR, LOW);
            ledOn = false;
        }
    }
}

void flashLED() {
    digitalWrite(LED_INDICATOR, HIGH);
    ledStartTime = millis();
    ledOn = true;
    blinking = false;
}

void startBlink() {
    digitalWrite(LED_INDICATOR, HIGH);
    ledStartTime = millis();
    blinking = true;
    blinkCount = 1;
}

void checkPassword() {
    if (inputCode == UNLOCK_CODE) {
        Serial.println("MẬT KHẨU MỞ KHÓA ĐÚNG!");
        pulseRelay(RELAY_UL_PIN);
    }
    else if (inputCode == LOCK_CODE) {
        Serial.println("MẬT KHẨU KHÓA ĐÚNG!");
        pulseRelay(RELAY_L_PIN);
    }
    else {
        Serial.println("SAI MẬT KHẨU: " + inputCode);
        startBlink();
    }
    inputCode = "";
}

void readKeypad() {
    unsigned long now = millis();
   
    int keys[5] = {
        digitalRead(KEY_1),
        digitalRead(KEY_2),
        digitalRead(KEY_3),
        digitalRead(KEY_4),
        digitalRead(KEY_5)
    };
    char keyChars[5] = {'1', '2', '3', '4', '5'};

    for (int i = 0; i < 5; i++) {
        if (keys[i] == LOW && !keyPressed[i] && (now - lastDebounce[i] > KEY_DEBOUNCE)) {
            keyPressed[i] = true;
            lastDebounce[i] = now;
            lastKeyPress = now;

            if (inputCode.length() < 6) {
                inputCode += keyChars[i];
                flashLED();
                Serial.print("Nhập: "); Serial.println(inputCode);

                if (inputCode.length() == 6) {
                    checkPassword();
                }
            }
            delay(50);
        }
        else if (keys[i] == HIGH && keyPressed[i]) {
            keyPressed[i] = false;
        }
    }

    if (inputCode.length() > 0 && (now - lastKeyPress > INPUT_TIMEOUT)) {
        Serial.println("Timeout nhập -> Xóa");
        inputCode = "";
    }
}

// --- WEB & API HANDLERS ---
void handleUnlock() { pulseRelay(RELAY_UL_PIN); server.sendHeader("Location", "/"); server.send(302); }
void handleLock()   { pulseRelay(RELAY_L_PIN);  server.sendHeader("Location", "/"); server.send(302); }
void handleStart()  { executeStartSequence();   server.sendHeader("Location", "/"); server.send(302); }

void handleApiUnlock() { pulseRelay(RELAY_UL_PIN); server.send(200, "text/plain", "UNLOCKED"); }
void handleApiLock()   { pulseRelay(RELAY_L_PIN);  server.send(200, "text/plain", "LOCKED"); }
void handleApiStart()  { executeStartSequence();   server.send(200, "text/plain", "STARTED"); }

void handleRoot() {
    unsigned long remainingTime = 0;
    String statusText = "Đã tắt/Sẵn sàng";
    String statusColor = "#95a5a6";

    if (waitingForLock) {
        remainingTime = (ENGINE_OFF_TIMEOUT - (millis() - lastEngineOnTime)) / 1000;
        statusText = "CHỜ KHÓA (" + String(remainingTime) + "s)";
        statusColor = "#f1c40f";
    } else if (engineWasOn && digitalRead(ENGINE_PIN) == LOW) {
        statusText = "ĐANG CHẠY";
        statusColor = "#1abc9c";
    }

    String html = R"raw(
<!DOCTYPE html>
<html>
<head>
    <meta charset="UTF-8">
    <meta name='viewport' content='width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no'>
    <meta http-equiv='refresh' content='5'>
    <title>Khóa Xe ESP32</title>
    <style>
        body, html { font-family: 'Arial', sans-serif; text-align: center; margin: 0; padding: 0; height: 100%; background-color: #d5e0e9; color: #333; overflow: hidden; }
        .container { width: 100%; height: 100%; margin: auto; background-color: #f0f4f7; padding: 5px; display: flex; flex-direction: column; box-sizing: border-box; }
        h1 { color: #2980b9; margin: 5px 0; font-size: 1.4em; flex-shrink: 0; }
        .status-box { padding: 10px; margin-bottom: 10px; border-radius: 8px; font-size: 1.1em; font-weight: bold; color: white; box-shadow: 0 2px 4px rgba(0,0,0,0.2); flex-shrink: 0; }
        .btn-group { display: flex; flex-direction: column; gap: 10px; flex-grow: 1; margin-bottom: 5px; }
        .btn { display: flex; justify-content: center; align-items: center; flex-grow: 1; font-size: 30px; font-weight: bold; text-decoration: none; color: white; border-radius: 12px; border: none; cursor: pointer; box-shadow: 0 6px 0 rgba(0,0,0,0.15); }
        .btn:active { transform: translateY(6px); box-shadow: 0 0 0 rgba(0,0,0,0.15); }
        .btn-unlock { background-color: #27ae60; }
        .btn-lock { background-color: #c0392b; }
        .btn-start { background-color: #2980b9; }
    </style>
    <script>
        function confirmStart() { return confirm("BẠN CÓ CHẮC MUỐN KHỞI ĐỘNG XE TỪ XA KHÔNG?"); }
    </script>
</head>
<body>
    <div class="container">
        <h1>Khóa Xe</h1>
        <div class="status-box" style="background-color: )raw" + statusColor + R"raw(" >
            TRẠNG THÁI: )raw" + statusText + R"raw(
        </div>
        <div class="btn-group">
            <a href="/ul" class="btn btn-unlock">MỞ KHÓA</a>
            <a href="/l" class="btn btn-lock">KHÓA</a>
            <a href="/start" class="btn btn-start" onclick="return confirmStart()">KHỞI ĐỘNG</a>
        </div>
    </div>
</body>
</html>
)raw";

    server.send(200, "text/html", html);
}

void setup() {
    Serial.begin(115200);

    pinMode(RELAY_UL_PIN, OUTPUT);
    pinMode(RELAY_L_PIN, OUTPUT);
    digitalWrite(RELAY_UL_PIN, HIGH);
    digitalWrite(RELAY_L_PIN, HIGH);

    pinMode(ENGINE_PIN, INPUT_PULLUP);

    pinMode(KEY_1, INPUT);
    pinMode(KEY_2, INPUT);
    pinMode(KEY_3, INPUT);
    pinMode(KEY_4, INPUT);
    pinMode(KEY_5, INPUT);
    pinMode(LED_INDICATOR, OUTPUT);
    digitalWrite(LED_INDICATOR, LOW);

    IPAddress gateway(10, 10, 10, 10);
    IPAddress subnet(255, 255, 255, 0);
    WiFi.softAPConfig(localIP, gateway, subnet);
    WiFi.softAP(ssid, password);
    Serial.print("AP IP: "); Serial.println(WiFi.softAPIP());

    server.on("/", handleRoot);
    server.on("/ul", handleUnlock);
    server.on("/l", handleLock);
    server.on("/start", handleStart);
    
    server.on("/api/ul", handleApiUnlock);
    server.on("/api/l", handleApiLock);
    server.on("/api/start", handleApiStart);
    
    server.begin();
    Serial.println("Web server started");
}

void loop() {
    server.handleClient();
    checkEngineStatus();
    readKeypad();
    updateLED();
    delay(10);
}
