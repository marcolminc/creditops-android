package com.marcolminc.creditopsv2

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID

private const val RECEIPT_SERVICE_NAME = "CreditOps Receipt Transfer"
private const val RECEIPT_PROTOCOL = "CREDITOPS_RECEIPT_V1"
private const val MAX_RECEIPT_BYTES = 10L * 1024L * 1024L
private val RECEIPT_SERVICE_UUID: UUID = UUID.fromString("7d4e6a80-2b41-4d6f-9f27-4df8b15e59c8")

private data class BluetoothReceiptDevice(
    val name: String,
    val address: String,
    val bonded: Boolean
)

object BluetoothReceiptTransferLauncher {
    var visible by mutableStateOf(false)
        private set
    var receipt by mutableStateOf<RepaymentReceiptDto?>(null)
        private set

    fun openSend(receipt: RepaymentReceiptDto) {
        this.receipt = receipt
        visible = true
    }

    fun openReceive() {
        receipt = null
        visible = true
    }

    fun dismiss() {
        visible = false
        receipt = null
    }
}

@Composable
fun BluetoothReceiptTransferHost() {
    if (!BluetoothReceiptTransferLauncher.visible) return
    BluetoothReceiptTransferDialog(
        receipt = BluetoothReceiptTransferLauncher.receipt,
        onDismiss = BluetoothReceiptTransferLauncher::dismiss
    )
}

@Composable
private fun BluetoothReceiptTransferDialog(
    receipt: RepaymentReceiptDto?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val manager = remember { BluetoothReceiptTransferManager(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var selectedMode by rememberSaveable(receipt?.receiptNumber) {
        mutableStateOf(if (receipt == null) "receive" else "send")
    }
    var permissionsGranted by remember { mutableStateOf(manager.hasRequiredPermissions(selectedMode)) }
    var bluetoothEnabled by remember { mutableStateOf(manager.isEnabled()) }
    var scanning by remember { mutableStateOf(false) }
    var transferBusy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusError by remember { mutableStateOf(false) }
    var receivedFile by remember { mutableStateOf<File?>(null) }
    val devices = remember { mutableStateListOf<BluetoothReceiptDevice>() }

    fun refreshDevices() {
        devices.clear()
        devices.addAll(manager.bondedDevices())
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionsGranted = manager.hasRequiredPermissions(selectedMode)
        bluetoothEnabled = manager.isEnabled()
        if (permissionsGranted) refreshDevices()
    }

    val enableBluetoothLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        bluetoothEnabled = manager.isEnabled()
        if (bluetoothEnabled && permissionsGranted) refreshDevices()
    }

    val discoverableLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_CANCELED) {
            statusError = true
            statusMessage = "Receipt receiving was not started because discoverability was declined."
        } else {
            transferBusy = true
            statusError = false
            statusMessage = "Waiting for another CreditOps phone…"
            scope.launch {
                val outcome = manager.receiveReceipt()
                transferBusy = false
                outcome.onSuccess { file ->
                    receivedFile = file
                    statusError = false
                    statusMessage = "Receipt received successfully: ${file.name}"
                }.onFailure { error ->
                    statusError = true
                    statusMessage = error.message ?: "Receipt could not be received."
                }
            }
        }
    }

    DisposableEffect(selectedMode, permissionsGranted) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                when (intent?.action) {
                    BluetoothAdapter.ACTION_STATE_CHANGED -> {
                        bluetoothEnabled = manager.isEnabled()
                        if (bluetoothEnabled && permissionsGranted) refreshDevices()
                    }
                    BluetoothDevice.ACTION_FOUND -> {
                        val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        }
                        manager.toUiDevice(device)?.let { found ->
                            val existing = devices.indexOfFirst { it.address == found.address }
                            if (existing >= 0) devices[existing] = found else devices.add(found)
                        }
                    }
                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        scanning = false
                        if (devices.isEmpty()) {
                            statusError = false
                            statusMessage = "No nearby discoverable phones were found."
                        }
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
            manager.cancelDiscovery()
        }
    }

    LaunchedEffect(selectedMode) {
        permissionsGranted = manager.hasRequiredPermissions(selectedMode)
        bluetoothEnabled = manager.isEnabled()
        statusMessage = null
        statusError = false
        if (permissionsGranted) refreshDevices()
    }

    DisposableEffect(Unit) {
        onDispose { manager.close() }
    }

    Dialog(onDismissRequest = { if (!transferBusy) onDismiss() }) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.90f),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 12.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (bluetoothEnabled) Icons.Default.Bluetooth else Icons.Default.BluetoothDisabled,
                        contentDescription = null,
                        tint = if (bluetoothEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.size(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Bluetooth receipt transfer", fontWeight = FontWeight.ExtraBold)
                        Text(
                            if (bluetoothEnabled) "Bluetooth is on" else "Bluetooth is off",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss, enabled = !transferBusy) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                HorizontalDivider()

                if (receipt != null) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        BluetoothModeTab(
                            label = "Send",
                            selected = selectedMode == "send",
                            modifier = Modifier.weight(1f),
                            onClick = { if (!transferBusy) selectedMode = "send" }
                        )
                        BluetoothModeTab(
                            label = "Receive",
                            selected = selectedMode == "receive",
                            modifier = Modifier.weight(1f),
                            onClick = { if (!transferBusy) selectedMode = "receive" }
                        )
                    }
                    HorizontalDivider()
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        BluetoothStatusCard(
                            supported = manager.isSupported(),
                            permissionsGranted = permissionsGranted,
                            bluetoothEnabled = bluetoothEnabled
                        )
                    }

                    if (!manager.isSupported()) {
                        item {
                            BluetoothTransferMessage(
                                message = "This phone does not support Bluetooth.",
                                isError = true
                            )
                        }
                    } else if (!permissionsGranted) {
                        item {
                            Button(
                                onClick = {
                                    permissionLauncher.launch(manager.requiredPermissions(selectedMode))
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null)
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Allow nearby devices")
                            }
                        }
                    } else if (!bluetoothEnabled) {
                        item {
                            Button(
                                onClick = {
                                    enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.Bluetooth, contentDescription = null)
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Turn on Bluetooth")
                            }
                        }
                    } else if (selectedMode == "send") {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Send this receipt", fontWeight = FontWeight.ExtraBold)
                                Text(
                                    receipt?.receiptNumber ?: "Payment receipt",
                                    fontFamily = FontFamily.Monospace,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(
                                    onClick = {
                                        statusMessage = null
                                        statusError = false
                                        refreshDevices()
                                        scanning = manager.startDiscovery()
                                        if (!scanning) {
                                            statusError = true
                                            statusMessage = "Bluetooth scan could not start."
                                        }
                                    },
                                    enabled = !scanning && !transferBusy,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    if (scanning) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.Refresh, contentDescription = null)
                                    }
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text(if (scanning) "Scanning nearby phones…" else "Scan nearby phones")
                                }
                            }
                        }

                        item {
                            Text(
                                "Paired and nearby phones",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (devices.isEmpty()) {
                            item {
                                Text(
                                    "On the receiving phone, open Collections, tap the Bluetooth icon and start Receive mode.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(devices, key = { it.address }) { device ->
                                BluetoothDeviceCard(
                                    device = device,
                                    enabled = !transferBusy,
                                    onClick = {
                                        val currentReceipt = receipt
                                        if (currentReceipt != null) {
                                            transferBusy = true
                                            statusError = false
                                            statusMessage = if (device.bonded) {
                                                "Connecting to ${device.name}…"
                                            } else {
                                                "Connecting to ${device.name}. Android may ask both phones to confirm pairing."
                                            }
                                            scope.launch {
                                                val outcome = runCatching {
                                                    val file = RepaymentReceiptPrinter.createPdf(context, currentReceipt)
                                                    manager.sendReceipt(device.address, file)
                                                }
                                                transferBusy = false
                                                outcome.onSuccess {
                                                    statusError = false
                                                    statusMessage = "Receipt sent successfully to ${device.name}."
                                                }.onFailure { error ->
                                                    statusError = true
                                                    statusMessage = error.message ?: "Receipt could not be sent."
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    } else {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Receive a receipt", fontWeight = FontWeight.ExtraBold)
                                Text(
                                    "Keep this screen open. The sender will select this phone from the nearby-device list.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = {
                                        receivedFile = null
                                        statusMessage = null
                                        statusError = false
                                        val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                                            putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
                                        }
                                        discoverableLauncher.launch(intent)
                                    },
                                    enabled = !transferBusy,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    if (transferBusy) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    } else {
                                        Icon(Icons.Default.Download, contentDescription = null)
                                    }
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text(if (transferBusy) "Waiting for sender…" else "Start receiving")
                                }
                            }
                        }

                        receivedFile?.let { file ->
                            item {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            Spacer(modifier = Modifier.size(8.dp))
                                            Text("Receipt received", fontWeight = FontWeight.ExtraBold)
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(file.name, fontFamily = FontFamily.Monospace)
                                        Text(
                                            "Saved securely inside CreditOps (${file.length() / 1024L} KB).",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }

                    statusMessage?.let { message ->
                        item { BluetoothTransferMessage(message = message, isError = statusError) }
                    }
                }
            }
        }
    }
}

@Composable
private fun BluetoothModeTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(top = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            label,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(9.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .height(2.dp)
                .then(
                    if (selected) Modifier else Modifier
                )
        ) {
            if (selected) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.primary
                ) {}
            }
        }
    }
}

@Composable
private fun BluetoothStatusCard(
    supported: Boolean,
    permissionsGranted: Boolean,
    bluetoothEnabled: Boolean
) {
    val good = supported && permissionsGranted && bluetoothEnabled
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (good) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BluetoothStatusRow("Bluetooth hardware", if (supported) "Available" else "Unavailable", supported)
            BluetoothStatusRow("Nearby-device permission", if (permissionsGranted) "Allowed" else "Required", permissionsGranted)
            BluetoothStatusRow("Bluetooth radio", if (bluetoothEnabled) "On" else "Off", bluetoothEnabled)
        }
    }
}

@Composable
private fun BluetoothStatusRow(label: String, value: String, ready: Boolean) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (ready) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
            contentDescription = null,
            modifier = Modifier.size(17.dp),
            tint = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun BluetoothDeviceCard(
    device: BluetoothReceiptDevice,
    enabled: Boolean,
    onClick: () -> Unit
) {
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(modifier = Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                modifier = Modifier.size(38.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(modifier = Modifier.size(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(device.name, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (device.bonded) "Paired • ${device.address}" else "Nearby • Pairing confirmation may appear",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.Default.Send, contentDescription = "Send", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun BluetoothTransferMessage(message: String, isError: Boolean) {
    val tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = tint.copy(alpha = 0.10f)
    ) {
        Row(modifier = Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (isError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                contentDescription = null,
                tint = tint
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(message, style = MaterialTheme.typography.bodySmall, color = tint)
        }
    }
}

private class BluetoothReceiptTransferManager(private val context: Context) {
    private val adapter: BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    @Volatile private var serverSocket: BluetoothServerSocket? = null
    @Volatile private var activeSocket: BluetoothSocket? = null

    fun isSupported(): Boolean = adapter != null

    fun isEnabled(): Boolean = runCatching { adapter?.isEnabled == true }.getOrDefault(false)

    fun requiredPermissions(mode: String): Array<String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return if (mode == "receive") {
                arrayOf(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_ADVERTISE
                )
            } else {
                arrayOf(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN
                )
            }
        }
        return arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    fun hasRequiredPermissions(mode: String): Boolean = requiredPermissions(mode).all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    fun bondedDevices(): List<BluetoothReceiptDevice> {
        if (!isEnabled()) return emptyList()
        return runCatching {
            adapter?.bondedDevices.orEmpty()
                .mapNotNull(::toUiDevice)
                .sortedBy { it.name.lowercase() }
        }.getOrDefault(emptyList())
    }

    fun toUiDevice(device: BluetoothDevice?): BluetoothReceiptDevice? {
        device ?: return null
        return runCatching {
            BluetoothReceiptDevice(
                name = device.name?.takeIf { it.isNotBlank() } ?: "Android phone",
                address = device.address,
                bonded = device.bondState == BluetoothDevice.BOND_BONDED
            )
        }.getOrNull()
    }

    fun startDiscovery(): Boolean {
        val current = adapter ?: return false
        return runCatching {
            if (current.isDiscovering) current.cancelDiscovery()
            current.startDiscovery()
        }.getOrDefault(false)
    }

    fun cancelDiscovery() {
        runCatching {
            val current = adapter ?: return
            if (current.isDiscovering) current.cancelDiscovery()
        }
    }

    suspend fun sendReceipt(address: String, file: File) = withContext(Dispatchers.IO) {
        require(file.exists() && file.length() > 0L) { "Receipt PDF is empty or unavailable." }
        require(file.length() <= MAX_RECEIPT_BYTES) { "Receipt PDF is too large to transfer." }
        val current = adapter ?: error("Bluetooth is not supported on this phone.")
        cancelDiscovery()
        val device = current.getRemoteDevice(address)
        val socket = device.createRfcommSocketToServiceRecord(RECEIPT_SERVICE_UUID)
        activeSocket = socket
        try {
            socket.connect()
            DataOutputStream(BufferedOutputStream(socket.outputStream)).use { output ->
                output.writeUTF(RECEIPT_PROTOCOL)
                output.writeUTF(file.name)
                output.writeLong(file.length())
                FileInputStream(file).use { input -> input.copyTo(output) }
                output.flush()
            }
        } catch (error: IOException) {
            throw IOException(
                "Bluetooth transfer failed. Confirm pairing on both phones and keep Receive mode open.",
                error
            )
        } finally {
            runCatching { socket.close() }
            activeSocket = null
        }
    }

    suspend fun receiveReceipt(): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val current = adapter ?: error("Bluetooth is not supported on this phone.")
            val listener = current.listenUsingRfcommWithServiceRecord(RECEIPT_SERVICE_NAME, RECEIPT_SERVICE_UUID)
            serverSocket = listener
            val socket = listener.accept()
            activeSocket = socket
            runCatching { listener.close() }
            serverSocket = null

            try {
                DataInputStream(BufferedInputStream(socket.inputStream)).use { input ->
                    val protocol = input.readUTF()
                    require(protocol == RECEIPT_PROTOCOL) { "The incoming file is not a CreditOps receipt." }
                    val requestedName = input.readUTF()
                    val size = input.readLong()
                    require(size in 1..MAX_RECEIPT_BYTES) { "The incoming receipt size is invalid." }

                    val safeName = requestedName
                        .replace(Regex("[^A-Za-z0-9._-]"), "_")
                        .let { if (it.endsWith(".pdf", true)) it else "$it.pdf" }
                    val directory = File(context.filesDir, "received_receipts").apply { mkdirs() }
                    val outputFile = uniqueReceiptFile(directory, safeName)

                    FileOutputStream(outputFile).use { output ->
                        var remaining = size
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (remaining > 0L) {
                            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                            if (read < 0) throw IOException("Bluetooth connection ended before the receipt finished.")
                            output.write(buffer, 0, read)
                            remaining -= read
                        }
                        output.flush()
                    }
                    outputFile
                }
            } finally {
                runCatching { socket.close() }
                activeSocket = null
            }
        }.recoverCatching { error ->
            if (error is IOException) throw error
            throw IOException(error.message ?: "Receipt could not be received.", error)
        }
    }

    fun close() {
        cancelDiscovery()
        runCatching { serverSocket?.close() }
        runCatching { activeSocket?.close() }
        serverSocket = null
        activeSocket = null
    }

    private fun uniqueReceiptFile(directory: File, requestedName: String): File {
        var candidate = File(directory, requestedName)
        if (!candidate.exists()) return candidate
        val base = requestedName.substringBeforeLast('.', requestedName)
        val extension = requestedName.substringAfterLast('.', "pdf")
        var index = 2
        while (candidate.exists()) {
            candidate = File(directory, "${base}_$index.$extension")
            index++
        }
        return candidate
    }
}
