# ESP32 Smart Car Key & Android Auto-Connect App

Dự án điều khiển khóa xe từ xa sử dụng **ESP32** (Wi-Fi AP + Keypad TTP223 5 nút) kết hợp ứng dụng **Android (Kotlin)** tự động ưu tiên kết nối trực tiếp Wi-Fi `BIMBIM` mà không bị xung đột 4G/5G.

## Cấu trúc thư mục

* `esp32_firmware/esp32_firmware.ino`: Mã nguồn nạp cho ESP32 (đã bổ sung các endpoint `/api/ul`, `/api/l`, `/api/start`).
* `android_app/`: Dự án Android Studio hoàn chỉnh (Kotlin, minSdk 29 - Android 10+).

## Hướng dẫn sử dụng

1. **Nạp code ESP32:** Mở file `esp32_firmware/esp32_firmware.ino` bằng Arduino IDE và nạp vào ESP32.
2. **Mở dự án Android:**
   * Mở **Android Studio** -> chọn **Open** -> trỏ tới thư mục `android_app`.
   * Đợi Android Studio tải Gradle và đồng bộ dự án (Sync).
   * Cắm điện thoại Android và nhấn **Run** (hoặc vào **Build -> Build Bundle(s) / APK(s) -> Build APK(s)** để lấy file `.apk`).
