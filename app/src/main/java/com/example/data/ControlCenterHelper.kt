package com.example.data

import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Immutable

/**
 * Snapshot of real Android device toggles displayed inside Aura's iPhone-style
 * blurred Glass Control & Notification Center (no root required).
 */
@Immutable
data class ControlCenterState(
    val wifiEnabled: Boolean = false,
    val wifiConnected: Boolean = false,
    val mobileDataConnected: Boolean = false,
    val bluetoothEnabled: Boolean = false,
    val airplaneModeOn: Boolean = false,
    val autoRotateOn: Boolean = false,
    val torchOn: Boolean = false,
    val hasTorch: Boolean = false,
    val ringerMode: Int = AudioManager.RINGER_MODE_NORMAL,
    val mediaVolume: Int = 5,
    val maxMediaVolume: Int = 15
) {
    val soundLabel: String
        get() = when (ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> "Silent"
            AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
            else -> "Sound"
        }

    val isSoundMuted: Boolean
        get() = ringerMode != AudioManager.RINGER_MODE_NORMAL
}

/**
 * Reads live system states and performs real Android actions without root access.
 * - Flashlight toggles directly via [CameraManager.setTorchMode]
 * - Media volume adjusts directly via [AudioManager.setStreamVolume]
 * - Ringer toggles between Normal & Vibrate (or opens the OS Volume panel)
 * - Wi-Fi / Mobile Data / Bluetooth / Airplane Mode open Android's official
 *   floating Settings Panels (API 29+) or system screens, since Android 10+
 *   restricts third-party apps from toggling radios silently without root.
 */
object ControlCenterHelper {

    fun readState(context: Context, currentTorchOn: Boolean = false): ControlCenterState {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeCaps = cm?.activeNetwork?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }
        val wifiConnected = activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val mobileConnected = activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true

        val wifiEnabled = wifiConnected || runCatching {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            wm?.isWifiEnabled == true
        }.getOrDefault(false)

        val bluetoothEnabled = runCatching {
            val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            bm?.adapter?.isEnabled == true
        }.getOrDefault(false)

        val airplaneOn = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
        }.getOrDefault(false)

        val autoRotate = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) != 0
        }.getOrDefault(false)

        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val ringerMode = runCatching { am?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL }
            .getOrDefault(AudioManager.RINGER_MODE_NORMAL)
        val maxVol = runCatching { am?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15 }
            .getOrDefault(15).coerceAtLeast(1)
        val curVol = runCatching { am?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0 }
            .getOrDefault(0).coerceIn(0, maxVol)

        val hasTorch = findTorchCameraId(context) != null

        return ControlCenterState(
            wifiEnabled = wifiEnabled,
            wifiConnected = wifiConnected,
            mobileDataConnected = mobileConnected,
            bluetoothEnabled = bluetoothEnabled,
            airplaneModeOn = airplaneOn,
            autoRotateOn = autoRotate,
            torchOn = currentTorchOn && hasTorch,
            hasTorch = hasTorch,
            ringerMode = ringerMode,
            mediaVolume = curVol,
            maxMediaVolume = maxVol
        )
    }

    fun toggleTorch(context: Context, enable: Boolean): Boolean {
        val camId = findTorchCameraId(context) ?: return false
        val camManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
        return runCatching {
            camManager.setTorchMode(camId, enable)
            true
        }.getOrDefault(false)
    }

    private fun findTorchCameraId(context: Context): String? {
        val camManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return null
        return runCatching {
            camManager.cameraIdList.firstOrNull { id ->
                val chars = camManager.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: camManager.cameraIdList.firstOrNull { id ->
                camManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
    }

    fun setMediaVolume(context: Context, volume: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val max = runCatching { am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(15)
        runCatching {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, volume.coerceIn(0, max), 0)
        }
    }

    fun cycleRingerMode(context: Context): Int {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return AudioManager.RINGER_MODE_NORMAL
        val next = when (am.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        return runCatching {
            am.ringerMode = next
            am.ringerMode
        }.getOrElse {
            openVolumePanel(context)
            am.ringerMode
        }
    }

    fun openInternetPanel(context: Context) {
        val panelIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(panelIntent) }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    fun openVolumePanel(context: Context) {
        val panelIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_VOLUME)
        } else {
            Intent(Settings.ACTION_SOUND_SETTINGS)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(panelIntent) }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    fun openBluetoothSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun openAirplaneSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun openDisplaySettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
