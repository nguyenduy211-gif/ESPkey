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
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private lateinit var connectivityManager: ConnectivityManager
    private lateinit var tvStatus: TextView
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private val WIFI_SSID = "BIMBIM"
    private val WIFI_PASS = "173257380"
    private val ESP_URL = "http://10.10.10.10"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        val btnUnlock: Button = findViewById(R.id.btnUnlock)
        val btnLock: Button = findViewById(R.id.btnLock)
        val btnStart: Button = findViewById(R.id.btnStart)

        connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

        btnUnlock.setOnClickListener { sendCommand("/api/ul", "Đã gửi lệnh MỞ KHÓA") }
        btnLock.setOnClickListener { sendCommand("/api/l", "Đã gửi lệnh KHÓA") }
        btnStart.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Xác nhận")
                .setMessage("Khởi động xe từ xa?")
                .setPositiveButton("Đúng") { _, _ -> sendCommand("/api/start", "Đang khởi động xe...") }
                .setNegativeButton("Hủy", null)
                .show()
        }
    }

    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            connectToEspWifi()
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun connectToEspWifi() {
        updateStatus("Đang kết nối tới $WIFI_SSID...", "#E67E22")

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
                connectivityManager.bindProcessToNetwork(network)
                runOnUiThread {
                    updateStatus("ĐÃ KẾT NỐI XE (BIMBIM)", "#27AE60")
                    // Bỏ dấu // ở dòng dưới nếu muốn tự động mở khóa ngay khi mở app:
                    // sendCommand("/api/ul", "Tự động mở khóa!")
                }
            }

            override fun onUnavailable() {
                super.onUnavailable()
                runOnUiThread {
                    updateStatus("Không tìm thấy xe hoặc bị từ chối", "#C0392B")
                }
            }

            override fun onLost(network: Network) {
                super.onLost(network)
                connectivityManager.bindProcessToNetwork(null)
                runOnUiThread {
                    updateStatus("Mất kết nối với xe", "#95A5A6")
                }
            }
        }

        connectivityManager.requestNetwork(request, networkCallback!!)
    }

    private fun sendCommand(endpoint: String, successMsg: String) {
        thread {
            try {
                val url = URL("$ESP_URL$endpoint")
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                conn.connectTimeout = 2000
                conn.readTimeout = 2000

                val responseCode = conn.responseCode
                runOnUiThread {
                    if (responseCode == 200) {
                        Toast.makeText(this, successMsg, Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "Lỗi phản hồi: $responseCode", Toast.LENGTH_SHORT).show()
                    }
                }
                conn.disconnect()
            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Chưa kết nối được với ESP32!", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun updateStatus(text: String, colorHex: String) {
        tvStatus.text = text
        tvStatus.setBackgroundColor(Color.parseColor(colorHex))
    }

    override fun onPause() {
        super.onPause()
        connectivityManager.bindProcessToNetwork(null)
        networkCallback?.let {
            try {
                connectivityManager.unregisterNetworkCallback(it)
            } catch (_: Exception) {}
        }
    }
}
