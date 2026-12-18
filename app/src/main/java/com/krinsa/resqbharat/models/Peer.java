package com.krinsa.resqbharat.models;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCharacteristic;

public class Peer {
    public final String privateId;
    public volatile int rssi;
    public volatile long lastSeen;
    public volatile boolean connected;
    public volatile boolean isConnecting;
    public volatile boolean isClient;
    public volatile boolean isSubscribed;
    public volatile BluetoothDevice device;
    public volatile BluetoothGatt gatt;
    public volatile BluetoothGattCharacteristic characteristic;

    public Peer(String privateId, BluetoothDevice device){
        this.privateId = privateId;
        this.device = device;
        this.lastSeen = System.currentTimeMillis();
        this.connected = false;
        this.isSubscribed = false;
    }
}
