package com.example.android.blesamplecg

import android.Manifest
import android.app.Dialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.DialogFragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

const val PREFKEY_FIRST_LAUNCH = "PREFKEY_FIRST_LAUNCH"

class MainActivity : AppCompatActivity() {
    private lateinit var sharedPref: SharedPreferences
    private lateinit var bluetoothAdapter: BluetoothAdapter
    private var bluetoothLeScanner: BluetoothLeScanner? = null
    private lateinit var deviceAdapter: DeviceAdapter
    private var bluetoothGatt: BluetoothGatt? = null
    private lateinit var txtDeviceInfo: TextView

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            super.onScanResult(callbackType, result)
            result.device?.let { device ->
                runOnUiThread {
                    deviceAdapter.addDevice(device)
                }
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            runOnUiThread {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    txtDeviceInfo.text = "接続成功: ${gatt.device.name ?: "Unknown"}"
                    if (ActivityCompat.checkSelfPermission(this@MainActivity, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
                        return@runOnUiThread
                    gatt.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    txtDeviceInfo.text = "切断されました"
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            runOnUiThread {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    val info = StringBuilder("発見サービス:\n")
                    for (service in gatt.services) {
                        info.append("Service: ${service.uuid}\n")
                        for (chara in service.characteristics) {
                            info.append("  Characteristic: ${chara.uuid}\n")
                        }
                    }
                    txtDeviceInfo.text = info.toString()
                }
            }
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val value = characteristic.value?.decodeToString()
                runOnUiThread {
                    txtDeviceInfo.append("\nRead: $value")
                }
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic
        ) {
            val value = characteristic.value?.decodeToString()
            runOnUiThread {
                txtDeviceInfo.append("\nNotify: $value")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        sharedPref = getPreferences(MODE_PRIVATE)

        val checkOK = checkPermissions()
        if(checkOK) {
            /* ★★★ここに開始処理 */
        }

        val bluetoothManager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothAdapter = bluetoothManager.adapter
        bluetoothLeScanner = bluetoothAdapter.bluetoothLeScanner

        txtDeviceInfo = findViewById(R.id.txtDeviceInfo)
        val recycler = findViewById<RecyclerView>(R.id.recyclerDevices)
        recycler.layoutManager = LinearLayoutManager(this)

        deviceAdapter = DeviceAdapter(mutableListOf()) { device ->
            connectToDevice(device)
        }
        recycler.adapter = deviceAdapter

        findViewById<Button>(R.id.btnScan).setOnClickListener {
            startScan()
        }
    }

    private fun startScan() {
        deviceAdapter = DeviceAdapter(mutableListOf()) { device ->
            connectToDevice(device)
        }
        findViewById<RecyclerView>(R.id.recyclerDevices).adapter = deviceAdapter

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED)
            return
        bluetoothLeScanner?.startScan(null, settings, scanCallback)
        txtDeviceInfo.text = "スキャン中..."
    }

    private fun connectToDevice(device: BluetoothDevice) {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
            return
        bluetoothGatt = device.connectGatt(this, false, gattCallback)
        txtDeviceInfo.text = "接続中: ${device.name ?: "Unknown"}"
    }

    /* 権限(s)チェック */
    private fun checkPermissions(): Boolean {
        /* 複数の権限チェック */
        val permissions = arrayOf(Manifest.permission.BLUETOOTH_ADVERTISE,
                                  Manifest.permission.BLUETOOTH_SCAN,
                                  Manifest.permission.BLUETOOTH_CONNECT,
                                  Manifest.permission.ACCESS_FINE_LOCATION )
        /* 未許可権限を取得 */
        val deniedPermissions: MutableList<String> = ArrayList()
        for (permission in permissions) {
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED)
                deniedPermissions.add(permission)
        }

        /* 未許可権限チェック */
        if(deniedPermissions.isEmpty())
            return true  /* 権限付与済 何もする必要ない */

        val fstLaunch = sharedPref.getBoolean(PREFKEY_FIRST_LAUNCH, true)
        if(fstLaunch) {
            /* 未許可権限があれば許可要求 */
            permissionLauncher.launch(deniedPermissions.toTypedArray())
            sharedPref.edit(commit=true) { putBoolean(PREFKEY_FIRST_LAUNCH, false)}
        }
        else {
            val rationaleNeeded = deniedPermissions.any { permission ->
                ActivityCompat.shouldShowRequestPermissionRationale(this, permission)
            }

            if(rationaleNeeded) {
                /* 以前に拒否った */
                permissionLauncher.launch(deniedPermissions.toTypedArray())
            }
            else {
                /* 以前に"非表示にした"ならアラートダイアログ → Shutdown */
                PermissionDialogFragment.show(this, R.string.wording_permission_2times)
            }
        }
        return false
    }

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            isGranted: Map<String, Boolean> ->
        Log.d("aaaaa", "isGranted=$isGranted")
        /* 権限チェック */
        if (isGranted.all { it.value == true }) {
            /* ★★★ここに開始処理 */
            return@registerForActivityResult    /* 全て許可済 問題なし */
        }
        else {
            /* ひとつでも権限不足ありならアラートダイアログ→Shutdown */
            PermissionDialogFragment.show(this, R.string.wording_permission)
        }
    }
}

class DeviceAdapter(
    private val devices: MutableList<BluetoothDevice>,
    private val onClick: (BluetoothDevice) -> Unit
) : RecyclerView.Adapter<DeviceAdapter.ViewHolder>() {
    private lateinit var context: Context

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val txtName: TextView = view.findViewById(android.R.id.text1)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        context = parent.context
        val view = LayoutInflater.from(parent.context)
            .inflate(android.R.layout.simple_list_item_1, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
            return
        val device = devices[position]
        holder.txtName.text = "${device.name ?: "Unknown"} (${device.address})"
        holder.itemView.setOnClickListener { onClick(device) }
    }

    override fun getItemCount(): Int = devices.size

    fun addDevice(device: BluetoothDevice) {
        if (!devices.any { it.address == device.address }) {
            devices.add(device)
            notifyItemInserted(devices.size - 1)
        }
    }
}

class PermissionDialogFragment(@StringRes private val redid: Int) : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val activity = requireActivity()
        return AlertDialog.Builder(activity)
            .setTitle(activity.getString(R.string.req_permission))
            .setMessage(activity.getString(redid, activity.getString(R.string.app_name)))
            .setPositiveButton("OK") { _, _ ->
                activity.finish()
            }
            .create()
    }

    companion object {
        fun show(activity: AppCompatActivity, @StringRes redid: Int) {
            val fragment = PermissionDialogFragment(redid)
            fragment.show(activity.supportFragmentManager, "PermissionDialog")
        }
    }
}
