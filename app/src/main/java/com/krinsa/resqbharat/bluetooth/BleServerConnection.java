package com.krinsa.resqbharat.bluetooth;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattServer;
import android.bluetooth.BluetoothGattServerCallback;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.le.AdvertiseCallback;
import android.bluetooth.le.AdvertiseData;
import android.bluetooth.le.AdvertiseSettings;
import android.bluetooth.le.BluetoothLeAdvertiser;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.util.Log;

import androidx.core.app.ActivityCompat;

import com.krinsa.resqbharat.manager.BleCoroutineServerManager;
import com.krinsa.resqbharat.manager.BluetoothPermissionManager;
import com.krinsa.resqbharat.manager.PeerManager;
import com.krinsa.resqbharat.storage.UserDataManager;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BleServerConnection {
    private static final String TAG = "BleServerConn";
    private final BluetoothLeAdvertiser advertiser;
    private final BluetoothPermissionManager permissionManager;
    private final BluetoothAdapter adapter;
    private final BluetoothManager manager;
    private final PeerManager peerManager;
    private final BleCoroutineServerManager coroutineManager;
    private final ExecutorService executor;
    private final Handler mainHandler;

    private AdvertiseSettings settings;
    private AdvertiseData data;
    private AdvertiseData scanResponse;
    private BluetoothGattServer gattServer;
    private BluetoothGattService service;
    private BluetoothGattCharacteristic deviceInfoCharacteristic;
    private BluetoothGattCharacteristic rxCharacteristic;
    private BluetoothGattCharacteristic txCharacteristic;
    private BluetoothGattDescriptor cccd;

    private Context context;
    private AdvertiseCallback callback;
    private BluetoothGattServerCallback serverCallback;
    private Listener listener;

    private boolean isStart = false;
    private int negotiatedMtu = 23;

    public BleServerConnection(Context context, PeerManager peerManager, Listener listener){
        this.context = context;
        this.peerManager = peerManager;
        this.listener = listener;
        manager = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        adapter = manager.getAdapter();
        advertiser = adapter != null ? adapter.getBluetoothLeAdvertiser() : null;
        permissionManager = new BluetoothPermissionManager(context);
        coroutineManager = new BleCoroutineServerManager();
        executor = Executors.newSingleThreadExecutor();
        mainHandler = new Handler(Looper.getMainLooper());
    }

    public interface Listener {
        void onDeviceConnected(BluetoothDevice device);
        void onDeviceDisconnected(BluetoothDevice device);
        void onSubscribedDevice(BluetoothDevice device);
        void onMessageReceived(BluetoothDevice device, byte[] value);
    }

    public boolean start(){
        if(isStart) return true;
        if(!permissionManager.hasRequiredPermissions()) return false;
        if(!adapter.isEnabled()) return false;
        if(advertiser == null) return false;
        isStart = true;
        //Server coroutine step by step 1. gatt server ready 2. advertiser
        setupGattServer();
        if (gattServer == null) {
            isStart = false;
            Log.e(TAG, "Failed to open GATT server");
            return false;
        }

        mainHandler.postDelayed(() -> {
            if(isStart) {
                startAdvertising();
            }
        }, 300L);
        return true;
    }

    private String addr(BluetoothDevice device){
        return device.getAddress() != null ? device.getAddress() : null;
    }

    private void setupGattServer(){
        serverCallback = new BluetoothGattServerCallback() {
            @Override
            public void onMtuChanged(BluetoothDevice device, int mtu) {
                super.onMtuChanged(device, mtu);
                negotiatedMtu = mtu;
            }

            @Override
            public void onConnectionStateChange(BluetoothDevice device, int status, int newState) {
                super.onConnectionStateChange(device, status, newState);
                if(!isStart) return;
                if(listener == null) return;
                if(newState == BluetoothGatt.STATE_CONNECTED) {
                    if(status == BluetoothGatt.GATT_SUCCESS && isStart){
                        coroutineManager.onPeerConnected(device);
                        listener.onDeviceConnected(device);
                    }
                } else if (newState == BluetoothGatt.STATE_DISCONNECTED) {
                    if(status == BluetoothGatt.GATT_SUCCESS){
                        coroutineManager.onPeerDisconnected(addr(device));
                        listener.onDeviceDisconnected(device);
                    }
                }
            }

            @Override
            public void onCharacteristicWriteRequest(BluetoothDevice device, int requestId, BluetoothGattCharacteristic characteristic, boolean preparedWrite, boolean responseNeeded, int offset, byte[] value) {
                super.onCharacteristicWriteRequest(device, requestId, characteristic, preparedWrite, responseNeeded, offset, value);
                if(!isStart || listener == null) return;
                if (Build.VERSION.SDK_INT >= 31 && ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return;
                if(!GattUUIDs.RX_UUID.equals(characteristic.getUuid())){
                    if(responseNeeded){
                        gattServer.sendResponse(device, requestId, BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED, offset, null);
                    }
                } else {
                    if(responseNeeded){
                        gattServer.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, null);
                    }
                    listener.onMessageReceived(device, value);
                }
            }

            @Override
            public void onDescriptorWriteRequest(BluetoothDevice device, int requestId, BluetoothGattDescriptor descriptor, boolean preparedWrite, boolean responseNeeded, int offset, byte[] value) {
                super.onDescriptorWriteRequest(device, requestId, descriptor, preparedWrite, responseNeeded, offset, value);
                if(!isStart || listener == null) return;
                if (Build.VERSION.SDK_INT >= 31 && ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return;
                if(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE.equals(value)){
                    listener.onSubscribedDevice(device);
                }
                if(responseNeeded){
                    gattServer.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null);
                }
            }

            @Override
            public void onServiceAdded(int status, BluetoothGattService service) {
                super.onServiceAdded(status, service);
                if(!isStart) return;
                if(status != BluetoothGatt.GATT_SUCCESS) {
                    Log.e(TAG, "Server: failed to add service: " + service.getUuid() + " status: " + status);
                }
            }

            @Override
            public void onNotificationSent(BluetoothDevice device, int status) {
                super.onNotificationSent(device, status);
            }
        };

        if(!isStart) return;
        gattServer = manager.openGattServer(context, serverCallback);
        coroutineManager.attachServer(gattServer);

        service = new BluetoothGattService(GattUUIDs.SERVICE_UUID, BluetoothGattService.SERVICE_TYPE_PRIMARY);
        deviceInfoCharacteristic = new BluetoothGattCharacteristic(GattUUIDs.DEVICE_INFO_UUID, BluetoothGattCharacteristic.PROPERTY_READ, BluetoothGattCharacteristic.PERMISSION_READ);
        rxCharacteristic = new BluetoothGattCharacteristic(GattUUIDs.RX_UUID, BluetoothGattCharacteristic.PROPERTY_WRITE, BluetoothGattCharacteristic.PERMISSION_WRITE);
        txCharacteristic = new BluetoothGattCharacteristic(GattUUIDs.TX_UUID, BluetoothGattCharacteristic.PROPERTY_NOTIFY, BluetoothGattCharacteristic.PERMISSION_READ);
        cccd = new BluetoothGattDescriptor(GattUUIDs.CCCD_UUID, BluetoothGattDescriptor.PERMISSION_READ | BluetoothGattDescriptor.PERMISSION_WRITE);

        txCharacteristic.addDescriptor(cccd);
        service.addCharacteristic(deviceInfoCharacteristic);
        service.addCharacteristic(rxCharacteristic);
        service.addCharacteristic(txCharacteristic);

        if (Build.VERSION.SDK_INT >= 31 && ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            Log.d(TAG, "Bluetooth Connect Permission not granted");
            return;
        }

        gattServer.addService(service);
        Log.i(TAG, "Gatt server setup complete");
    }

    public BluetoothGattServer getGattServer(){ return gattServer; }

    public BluetoothGattCharacteristic getCharacteristic(){ return txCharacteristic; }

    private void startAdvertising(){
        String myDeviceId = UserDataManager.getUserDeviceId(context);
        if(!permissionManager.hasRequiredPermissions()) return;
        if(advertiser == null) return;
        if(myDeviceId == null || !myDeviceId.matches("[A-Za-z0-9]{8}")) return;
        if(!isStart) return;

        settings = new AdvertiseSettings.Builder()
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
                .setConnectable(true)
                .setTimeout(0)
                .build();

        data = new AdvertiseData.Builder()
                .addServiceUuid(new ParcelUuid(GattUUIDs.RESQBHARAT_UUID))
                .setIncludeDeviceName(false)
                .build();

        scanResponse = new AdvertiseData.Builder()
                .addServiceData(new ParcelUuid(GattUUIDs.RESQBHARAT_UUID), myDeviceId.getBytes(StandardCharsets.US_ASCII))
                .setIncludeDeviceName(false)
                .setIncludeTxPowerLevel(false)
                .build();

        callback = new AdvertiseCallback() {
            @Override
            public void onStartFailure(int errorCode) {
                super.onStartFailure(errorCode);
                Log.e(TAG, "Advertiser failed: " + errorCode);
            }

            @Override
            public void onStartSuccess(AdvertiseSettings settingsInEffect) {
                super.onStartSuccess(settingsInEffect);
                Log.w(TAG, "Advertiser started");
            }
        };
        advertiser.startAdvertising(settings, data, scanResponse, callback);
    }

    public void stopAdvertising(){
        if(!permissionManager.hasRequiredPermissions() || advertiser == null) return;
        try {
            advertiser.stopAdvertising(callback);
        } catch (SecurityException e){
            Log.e(TAG, "Error stopping advertiser: " + e.getMessage());
        }
    }

    public void stopServer(){
        if(gattServer == null) return;
        try {
            for (BluetoothDevice device : manager.getConnectedDevices(BluetoothProfile.GATT)) {
                gattServer.cancelConnection(device);
            }
            gattServer.clearServices();
            gattServer.close();
            gattServer = null;
        } catch (SecurityException e){
            Log.e(TAG, "Error for disconnection client.");
        }
    }
}