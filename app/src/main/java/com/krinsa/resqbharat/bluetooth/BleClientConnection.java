package com.krinsa.resqbharat.bluetooth;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.ParcelUuid;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;

import com.krinsa.resqbharat.manager.BleCoroutineClientManager;
import com.krinsa.resqbharat.manager.BluetoothPermissionManager;
import com.krinsa.resqbharat.manager.PeerManager;
import com.krinsa.resqbharat.models.Peer;
import com.krinsa.resqbharat.storage.UserDataManager;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class BleClientConnection {
    private static final String TAG = "BleClientCon";

    private final BluetoothLeScanner scanner;
    private final PeerManager peerManager;
    private final BluetoothPermissionManager permissionManager;
    private final BleCoroutineClientManager coroutingeManager;

    private BluetoothGattCharacteristic deviceInfoCharacteristics;
    private BluetoothGattCharacteristic rxCharacteristics;
    private BluetoothGattCharacteristic txCharacteristics;
    private BluetoothGatt gatt;

    private Listener listener;
    private ScanCallback scanCallback;
    private Context context;

    private boolean isScanning = false;
    private List<String> deviceList = new ArrayList<>();

    public BleClientConnection(Context context, PeerManager peerManager, Listener listener){
        this.peerManager = peerManager;
        this.context = context;
        this.listener = listener;
        BluetoothManager manager = (BluetoothManager) context.getSystemService(context.BLUETOOTH_SERVICE);
        BluetoothAdapter adapter = manager.getAdapter();
        scanner = adapter != null ? adapter.getBluetoothLeScanner() : null;
        permissionManager = new BluetoothPermissionManager(context);
        coroutingeManager = new BleCoroutineClientManager();
    }

    public interface Listener{
        void onDeviceDiscovered(BluetoothDevice device, String peerDeviceId);
        void onFragmentReceived(BluetoothGatt gatt, byte[] value);
        void onDescriptorWriteComplete(BluetoothGatt gatt);
        void onDeviceDisconnected(BluetoothGatt gatt);
    }

    public void startScanning(){
        if(!permissionManager.hasRequiredPermissions() || scanner == null){
            Log.e(TAG, "Scanner is unavailable");
            return;
        }

        if(isScanning){ return; }

        ScanFilter filter = new ScanFilter.Builder()
                .setServiceUuid(
                        new ParcelUuid(GattUUIDs.RESQBHARAT_UUID)
                )
                .build();

        ScanSettings settings = new ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
                .setReportDelay(0)
                .build();

        scanCallback = new ScanCallback() {
            @Override
            public void onScanResult(int callbackType, ScanResult result) {
                super.onScanResult(callbackType, result);
                handleScanResult(result);
            }

            @Override
            public void onScanFailed(int errorCode) {
                super.onScanFailed(errorCode);
                stopScanning();
            }
        };

        scanner.startScan(Collections.singletonList(filter), settings, scanCallback);
        isScanning = true;
    }

    private void handleScanResult(ScanResult result) {
        BluetoothDevice device = result.getDevice();
        String macAddress = device.getAddress();
        int rssi = result.getRssi();
        byte[] peerDeviceIdByte = null;

        if(result.getScanRecord() != null){
            peerDeviceIdByte = result.getScanRecord().getServiceData(
                    new ParcelUuid(GattUUIDs.RESQBHARAT_UUID)
            );
        }

        if(peerDeviceIdByte == null){ return; }
        String peerDeviceId = new String(peerDeviceIdByte, StandardCharsets.US_ASCII);
        if(peerDeviceId == null || !peerDeviceId.matches("[A-Za-z0-9]{8}")){ return; }

        peerManager.updatePeer(peerDeviceId, rssi, device);
        Log.i(TAG, "Address: " + macAddress + " Device Id: " + peerDeviceId + " RSSI: " + rssi);

        if(deviceList.contains(peerDeviceId)){ return; }
        if(!shouldInitiateConnecction(UserDataManager.getUserDeviceId(context), peerDeviceId)) return;
        if(listener != null){
            listener.onDeviceDiscovered(device, peerDeviceId);
        }
        deviceList.add(peerDeviceId);
        Log.i(TAG, "Connection to peer started");
        connectToPeer(device, peerDeviceId);
    }

    private boolean shouldInitiateConnecction(String myDeviceId, String peerDeviceId){
        if(myDeviceId == null || peerDeviceId == null) return false;
        if(!myDeviceId.matches("[A-Za-z0-9]{8}") || !peerDeviceId.matches("[A-Za-z0-9]{8}")) return false;
        if(myDeviceId.equals(peerDeviceId)) return false;
        return myDeviceId.compareTo(peerDeviceId) < 0;
    }

    private String addr(BluetoothGatt gatt){
        return gatt != null && gatt.getDevice() != null ? gatt.getDevice().getAddress() : null;
    }

    private void connectToPeer(BluetoothDevice device, String peerDeviceId) {
        boolean isConnected = peerManager.isConnected(peerDeviceId);
        if(isConnected) return;

        BluetoothGattCallback gattCallback = new BluetoothGattCallback() {
            @Override
            public void onMtuChanged(BluetoothGatt gatt, int mtu, int status) {
                super.onMtuChanged(gatt, mtu, status);
                String address = addr(gatt);
                if(address != null){ coroutingeManager.onOperationFinished(address); }
                if(status == BluetoothGatt.GATT_SUCCESS){ Log.i(TAG, "Mtu negotiated: " + mtu); }
                else { Log.i(TAG, "Mtu negotiation failed"); }
                if (Build.VERSION.SDK_INT >= 31 && ActivityCompat.checkSelfPermission(context.getApplicationContext(), Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return;
                Log.w(TAG, "Service Discovering started");
                gatt.discoverServices();
            }

            @Override
            public void onConnectionStateChange(BluetoothGatt gatt, int status, int newState) {
                super.onConnectionStateChange(gatt, status, newState);
                String address = addr(gatt);
                if(address == null) return;
                if(!permissionManager.hasRequiredPermissions()) return;
                if(newState == BluetoothGatt.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS){
                    coroutingeManager.onDeviceConnected(gatt);
                    try {
                        coroutingeManager.enqueue(address, g -> g.requestMtu(517), 300L);
                    } catch (SecurityException e){
                        Log.w(TAG, e.getMessage());
                    }
                } else if (newState == BluetoothGatt.STATE_DISCONNECTED) {
                    if(status != BluetoothGatt.GATT_SUCCESS) {
                        Log.w(TAG, "Gatt disconnected abnormally");
                    }
                    coroutingeManager.onDisconnected(address);
                    if(listener == null) return;
                    listener.onDeviceDisconnected(gatt);
                }
            }

            @Override
            public void onServicesDiscovered(BluetoothGatt gatt, int status) {
                super.onServicesDiscovered(gatt, status);
                String address = addr(gatt);
                if(address == null) return;
                if (Build.VERSION.SDK_INT >= 31 && ActivityCompat.checkSelfPermission(context.getApplicationContext(), Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return;
                if(status == BluetoothGatt.GATT_SUCCESS){
                    BluetoothGattService service = gatt.getService(GattUUIDs.SERVICE_UUID);
                    if(service != null){
                        //Store characteristics for all peer separaterly instead of maintaining globally.
                        deviceInfoCharacteristics = service.getCharacteristic(GattUUIDs.DEVICE_INFO_UUID);
                        rxCharacteristics = service.getCharacteristic(GattUUIDs.RX_UUID);
                        txCharacteristics = service.getCharacteristic(GattUUIDs.TX_UUID);
                        if(txCharacteristics != null){
                            gatt.setCharacteristicNotification(txCharacteristics, true);
                            BluetoothGattDescriptor descriptor = txCharacteristics.getDescriptor(GattUUIDs.CCCD_UUID);
                            if(descriptor != null){
                                Log.w(TAG, "Service Discovered: " + addr(gatt));
                                descriptor.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                                gatt.writeDescriptor(descriptor);
                            } else {
                                Log.e(TAG, "CCCD Descriptor not found: " + addr(gatt));
                                gatt.disconnect();
                            }
                        } else {
                            Log.e(TAG, "Characteristics are null");
                            gatt.disconnect();
                        }
                    } else {
                        Log.e(TAG, "Service is null");
                        gatt.disconnect();
                    }
                } else {
                    Log.e(TAG, "Service discovered failed with status: " + status);
                    gatt.disconnect();
                }
            }

            //Receive message from server on old devices Android 9+ to 12
            @Override
            public void onCharacteristicChanged(BluetoothGatt gatt, BluetoothGattCharacteristic characteristic) {
                super.onCharacteristicChanged(gatt, characteristic);
                if(!GattUUIDs.TX_UUID.equals(characteristic.getUuid()) || listener == null){
                    Log.e(TAG, "Listener is null: " + null + " characteristic is null: " + null);
                    return;
                }
                listener.onFragmentReceived(gatt, characteristic.getValue());
            }

            //Receive message from server on newer Android 12+
            @Override
            public void onCharacteristicChanged(@NonNull BluetoothGatt gatt, @NonNull BluetoothGattCharacteristic characteristic, @NonNull byte[] value) {
                super.onCharacteristicChanged(gatt, characteristic, value);
                if(!GattUUIDs.TX_UUID.equals(characteristic.getUuid()) || listener == null){
                    Log.e(TAG, "Listener is null: " + null + " characteristic is null: " + null);
                    return;
                }
                listener.onFragmentReceived(gatt, value);
            }

            @Override
            public void onCharacteristicWrite(BluetoothGatt gatt, BluetoothGattCharacteristic characteristic, int status) {
                super.onCharacteristicWrite(gatt, characteristic, status);
                if(gatt != null && gatt.getDevice() != null){
                    String address = addr(gatt);
                    coroutingeManager.onOperationFinished(address);
                }
            }

            @Override
            public void onDescriptorWrite(BluetoothGatt gatt, BluetoothGattDescriptor descriptor, int status) {
                super.onDescriptorWrite(gatt, descriptor, status);
                if(!GattUUIDs.CCCD_UUID.equals(descriptor.getUuid()) || status != BluetoothGatt.GATT_SUCCESS || listener == null) return;
                listener.onDescriptorWriteComplete(gatt);
            }
        };

        try{
            gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE);
        } catch (SecurityException e) {
            Log.w(TAG, "Connection error: " + e.getMessage());
        }
    }

    public void stopScanning() {
        if(!permissionManager.hasRequiredPermissions() || scanner == null || scanCallback == null) return;

        if(isScanning){
            try{
                scanner.stopScan(scanCallback);
                Log.i(TAG, "Scanner stopped");
            } catch (SecurityException e){
                Log.w(TAG, "Error: " + e.getMessage());
            }
            isScanning = false;
            scanCallback = null;
        }
    }

    public void disconnect(){
        for(Peer peer: peerManager.getPeers()){
            if(peer.gatt != null){
                try{
                    peer.gatt.disconnect();
                    peer.gatt = null;
                    peerManager.removePeer(peer.privateId);
                } catch (SecurityException e){
                    Log.e(TAG, "Permission not provided");
                }
            }
        }
    }
}
