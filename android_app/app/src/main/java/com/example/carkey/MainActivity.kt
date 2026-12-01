package com.example.carkey

import android.content.Context
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private lateinit var connectivityManager: ConnectivityManager
    private lateinit var tvStatus: TextView
    private lateinit var tvSubStatus: TextView
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var isConnected = false
    private var isConnecting = false

    private val WIFI_SSID = "BIMBIM"
    private val WIFI_PASS = "173257380"
    private val ESP_URL = "http://10.10.10.10"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        tvSubStatus = findViewById(R.id.tvSubStatus)
        val cardStatus: LinearLayout = findViewById(R.id.cardStatus)
        val btnUnlock: AppCompatButton = findViewById(R.id.btnUnlock)
        val btnLock: AppCompatButton = findViewById(R.id.btnLock)
        val btnStart: AppCompatButton = findViewById(R.id.btnStart)

        connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

        // Bấm vào thẻ trạng thái để kết nối lại thủ công nếu cần
        cardStatus.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                disconnectEspWifi()
                connectToEspWifi()
            }
        }

        // Gọi trực tiếp các đường dẫn gốc trên ESP32 (/ul, /l, /start)
        btnUnlock.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            sendCommand("/ul", "Đã gửi lệnh MỞ KHÓA")
        }

        btnLock.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            sendCommand("/l", "Đã gửi lệnh KHÓA")
        }

        btnStart.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            AlertDialog.Builder(this)
                .setTitle("Xác nhận khởi động")
                .setMessage("Bạn có chắc muốn đề nổ xe từ xa?")
                .setPositiveButton("Khởi động") { _, _ ->
                    sendCommand("/start", "Đang khởi động xe...")
                }
                .setNegativeButton("Hủy", null)
                .show()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            connectToEspWifi()
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun connectToEspWifi() {
        if (isConnecting || isConnected) return
        isConnecting = true

        updateStatus("●  Đang tìm Wi-Fi $WIFI_SSID...", "Chọn 'Kết nối' nếu bảng hệ thống hiện lên", "#FBBF24")

        val specifier = WifiNetworkSpecifier.Builder()
            .setSsid(WIFI_SSID)
            .setWpa2Passphrase(WIFI_PASS)
            .build()

        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(specifier)
            .build()

        networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                super.onAvailable(network)
                isConnected = true
                isConnecting = false
                connectivityManager.bindProcessToNetwork(network)
                runOnUiThread {
                    updateStatus("●  ĐÃ KẾT NỐI XE ($WIFI_SSID)", "Sẵn sàng điều khiển • 10.10.10.10", "#34D399")
                }
            }

            override fun onUnavailable() {
                super.onUnavailable()
                isConnected = false
                isConnecting = false
                runOnUiThread {
                    updateStatus("●  Không tìm thấy xe", "Chạm vào khung này để thử kết nối lại", "#F87171")
                }
            }

            override fun onLost(network: Network) {
                super.onLost(network)
                isConnected = false
                isConnecting = false
                connectivityManager.bindProcessToNetwork(null)
                runOnUiThread {
                    updateStatus("●  Mất kết nối với xe", "Chạm vào khung này để kết nối lại", "#94A3B8")
                }
            }
        }

        try {
            connectivityManager.requestNetwork(request, networkCallback!!)
        } catch (e: Exception) {
            isConnecting = false
            updateStatus("●  Lỗi yêu cầu Wi-Fi", "Kiểm tra quyền Vị trí của ứng dụng", "#F87171")
        }
    }

    private fun disconnectEspWifi() {
        isConnected = false
        isConnecting = false
        connectivityManager.bindProcessToNetwork(null)
        networkCallback?.let {
            try {
                connectivityManager.unregisterNetworkCallback(it)
            } catch (_: Exception) {}
            networkCallback = null
        }
    }

    private fun sendCommand(endpoint: String, successMsg: String) {
        thread {
            try {
                val url = URL("$ESP_URL$endpoint")
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                conn.instanceFollowRedirects = false // Không cần tải lại trang HTML sau khi ESP32 trả mã 302
                conn.connectTimeout = 2500
                conn.readTimeout = 2500

                val responseCode = conn.responseCode
                runOnUiThread {
                    // ESP32 trả về 302 (chuyển hướng) hoặc 200 (OK) đều là đã kích hoạt rơ-le thành công
                    if (responseCode == 200 || responseCode == 302) {
                        Toast.makeText(this, successMsg, Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "Lỗi phản hồi: $responseCode", Toast.LENGTH_SHORT).show()
                    }
                }
                conn.disconnect()
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Chưa kết nối được với ESP32! Chạm khung trạng thái để thử lại.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun updateStatus(title: String, subTitle: String, colorHex: String) {
        tvStatus.text = title
        tvStatus.setTextColor(Color.parseColor(colorHex))
        tvSubStatus.text = subTitle
    }

    override fun onDestroy() {
        super.onDestroy()
        disconnectEspWifi()
    }
}
