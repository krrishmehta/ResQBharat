package com.krinsa.resqbharat.manager;

import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattService;
import android.os.Build;
import android.util.Log;

import java.util.UUID;

public class BleClientMessageSender {
    private static final String TAG = "BleClientMessageSender";

    private BleClientMessageSender() {}
    public static void enqueue(
            BleCoroutineClientManager bleCoroutineManager,
            String deviceAddress,
            UUID serviceUUID,
            UUID characteristicUUID,
            byte[] payload,
            int writeType,
            long delayMs
    ){
        if(bleCoroutineManager == null || deviceAddress == null || payload == null){
            Log.e(TAG, "BleCoroutineManager: " + bleCoroutineManager + " deviceAddress: " + deviceAddress + " payload: " + payload);
            return;
        }
        byte[] messageCopy = payload.clone();
        bleCoroutineManager.enqueue(deviceAddress, gatt -> {
            BluetoothGattService service = gatt.getService(serviceUUID);
            if(service == null) {
                Log.e(TAG, "Bluetooth gatt service is null");
                bleCoroutineManager.onOperationFinished(deviceAddress);
                return;
            }

            BluetoothGattCharacteristic characteristic = service.getCharacteristic(characteristicUUID);
            if(characteristic == null){
                Log.e(TAG, "Bluetooth gatt characteristic is null");
                bleCoroutineManager.onOperationFinished(deviceAddress);
                return;
            }

            boolean initiated = false;
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    int status = gatt.writeCharacteristic(characteristic, messageCopy, writeType);
                    initiated = status == BluetoothGatt.GATT_SUCCESS;
                } else {
                    characteristic.setWriteType(writeType);
                    characteristic.setValue(messageCopy);
                    initiated = gatt.writeCharacteristic(characteristic);
                }
                Log.w(TAG, "Device id sent to server: " + initiated);

                if(!initiated){
                    bleCoroutineManager.onOperationFinished(deviceAddress);
                } else {
                    bleCoroutineManager.onOperationFinished(deviceAddress);
                }
            } catch (SecurityException e){
                Log.e(TAG, e.getMessage());
                bleCoroutineManager.onOperationFinished(deviceAddress);
            }
        }, delayMs);
    }
}
