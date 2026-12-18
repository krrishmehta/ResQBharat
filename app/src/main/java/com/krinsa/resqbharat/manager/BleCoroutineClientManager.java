package com.krinsa.resqbharat.manager;

import android.bluetooth.BluetoothGatt;
import android.util.Log;

import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class BleCoroutineClientManager {
    @FunctionalInterface
    public interface BleAction{
        void run(BluetoothGatt gatt);
    }

    private static final class QueueCommand{
        final BleAction action;
        final long delayMs;

        QueueCommand(BleAction action, long delayMs){
            this.action = action;
            this.delayMs = delayMs;
        }
    }

    private static final class DeviceSession{
        final String address;
        final Queue<QueueCommand> queue = new ConcurrentLinkedQueue<>();
        final AtomicBoolean isBusy = new AtomicBoolean(false);
        volatile BluetoothGatt gatt;

        DeviceSession(String address, BluetoothGatt gatt){
            this.address = address;
            this.gatt = gatt;
        }
    }

    private final static String TAG = "BleCoroutineClient";
    private final ConcurrentHashMap<String, DeviceSession> sessions = new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduledExecutorService = Executors.newSingleThreadScheduledExecutor();

    public void onDeviceConnected(BluetoothGatt gatt){
        if(gatt == null || gatt.getDevice() == null) return;
        String address = gatt.getDevice().getAddress();
        DeviceSession session = sessions.computeIfAbsent(address, k -> new DeviceSession(address, gatt));
        session.gatt = gatt;
    }

    public void enqueue(String address, BleAction action, long delayMs){
        DeviceSession session = sessions.get(address);
        if(session == null){
            Log.e(TAG, "Session is null");
            return;
        };
        session.queue.add(new QueueCommand(action, delayMs));
        drainNext(session);
    }

    public void onOperationFinished(String address){
        DeviceSession session = sessions.get(address);
        if(session == null){
            Log.e(TAG, "Session is null");
            return;
        };
        session.isBusy.set(false);
        drainNext(session);
    }

    public void onDisconnected(String address){
        DeviceSession session = sessions.remove(address);
        if(session != null){
            session.queue.clear();
            session.isBusy.set(false);
            session.gatt = null;
        }
    }

    public void destroy(){
        for(DeviceSession session: sessions.values()){
            session.queue.clear();
            session.isBusy.set(false);
            session.gatt = null;
        }
        sessions.clear();
        scheduledExecutorService.shutdownNow();
    }

    private void drainNext(DeviceSession session){
        if(session == null || !session.isBusy.compareAndSet(false, true)) return;
        QueueCommand next = session.queue.poll();
        if(next == null){
            session.isBusy.set(false);
            return;
        }

        Runnable dispatch = () -> {
            BluetoothGatt currentGatt = session.gatt;
            if(currentGatt == null){
                session.isBusy.set(false);
                drainNext(session);
                return;
            }
            try {
                next.action.run(currentGatt);
            } catch (Exception e) {
                Log.e(TAG, "Queue operation failed for: " + session.address, e);
                session.isBusy.set(false);
                drainNext(session);
            }
        };

        if(next.delayMs > 0){
            scheduledExecutorService.schedule(dispatch, next.delayMs, TimeUnit.MILLISECONDS);
        } else {
            scheduledExecutorService.execute(dispatch);
        }
    }
}