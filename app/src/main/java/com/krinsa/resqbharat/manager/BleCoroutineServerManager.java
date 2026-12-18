package com.krinsa.resqbharat.manager;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGattServer;
import android.util.Log;

import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class BleCoroutineServerManager {
    @FunctionalInterface
    public interface ServerDeviceAction{
        void run(BluetoothGattServer gattServer, BluetoothDevice device);
    }

    public static final class QueueServerCommand{
        final ServerDeviceAction action;
        final long delayMs;
        final boolean awaitCompletion;

        QueueServerCommand(ServerDeviceAction action, long delayMs, boolean awaitCompletion){
            this.action = action;
            this.delayMs = delayMs;
            this.awaitCompletion = awaitCompletion;
        }
    }

    private static final class PeerServerSession{
        final String address;
        final Queue<QueueServerCommand> queue = new ConcurrentLinkedQueue<>();
        final AtomicBoolean isBusy = new AtomicBoolean(false);
        volatile BluetoothDevice device;
        volatile CompletableFuture<Void> pendingStepFuture;

        PeerServerSession(String address, BluetoothDevice device){
            this.address = address;
            this.device = device;
        }

        void completeCurrentStep(){
            CompletableFuture<Void> future = this.pendingStepFuture;
            if(future != null && !future.isDone()){
                future.complete(null);
            }
        }

        void cancelCurrentStep(){
            CompletableFuture<Void> future = this.pendingStepFuture;
            if(future != null && !future.isDone()){
                future.cancel(true);
            }
        }
    }

    private static final String TAG = "BleServerConn";
    private final ConcurrentHashMap<String, PeerServerSession> sessions = new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private volatile BluetoothGattServer gattServer;

    public void attachServer(BluetoothGattServer server) {
        this.gattServer = server;
    }

    public void onPeerConnected(BluetoothDevice device) {
        if (device == null || device.getAddress() == null) return;
        String address = device.getAddress();
        PeerServerSession session = sessions.computeIfAbsent(
                address,
                addr -> new PeerServerSession(addr, device)
        );
        session.device = device;
    }

    public void enqueueForPeer(
            String address,
            ServerDeviceAction action,
            long delayMs,
            boolean awaitCompletion
    ) {
        if (address == null || action == null) return;
        PeerServerSession session = sessions.get(address);
        if (session == null) return;

        session.queue.add(new QueueServerCommand(action, delayMs, awaitCompletion));
        drainNext(session);
    }

    // Call this from your BluetoothGattServerCallback / async handler when the active step finishes
    public void onOperationFinished(String address) {
        if (address == null) return;
        PeerServerSession session = sessions.get(address);
        if (session != null) {
            session.completeCurrentStep();
        }
    }

    public void onPeerDisconnected(String address) {
        if (address == null) return;
        PeerServerSession session = sessions.remove(address);
        if (session != null) {
            session.queue.clear();
            session.cancelCurrentStep();
            session.isBusy.set(false);
            session.device = null;
        }
    }

    public void destroy() {
        for (PeerServerSession session : sessions.values()) {
            session.queue.clear();
            session.cancelCurrentStep();
            session.isBusy.set(false);
            session.device = null;
        }
        sessions.clear();

        BluetoothGattServer server = this.gattServer;
        if (server != null) {
            try {
                server.close();
            } catch (SecurityException e){
                Log.e(TAG, e.getMessage());
            }
            this.gattServer = null;
        }
        scheduler.shutdownNow();
    }

    private void drainNext(PeerServerSession session) {
        if (session == null) return;

        // Returns true ONLY when we transitioned from idle (false) to busy (true)
        if (!session.isBusy.compareAndSet(false, true)) {
            return;
        }

        QueueServerCommand next = session.queue.poll();
        if (next == null) {
            session.isBusy.set(false);
            // Re-check in case an item was enqueued right before isBusy was cleared
            if (!session.queue.isEmpty()) {
                drainNext(session);
            }
            return;
        }

        Runnable dispatch = () -> {
            BluetoothGattServer server = this.gattServer;
            BluetoothDevice peer = session.device;

            if (server == null || peer == null) {
                finishAndContinue(session);
                return;
            }

            if (!next.awaitCompletion) {
                try {
                    next.action.run(server, peer);
                } finally {
                    finishAndContinue(session);
                }
                return;
            }

            CompletableFuture<Void> stepFuture = new CompletableFuture<>();
            session.pendingStepFuture = stepFuture;

            stepFuture.whenComplete((ignored, throwable) -> {
                if (session.pendingStepFuture == stepFuture) {
                    session.pendingStepFuture = null;
                }
                finishAndContinue(session);
            });

            try {
                next.action.run(server, peer);
            } catch (Throwable t) {
                if (!stepFuture.isDone()) {
                    stepFuture.completeExceptionally(t);
                }
            }
        };

        if (next.delayMs > 0L) {
            scheduler.schedule(dispatch, next.delayMs, TimeUnit.MILLISECONDS);
        } else {
            scheduler.execute(dispatch);
        }
    }

    private void finishAndContinue(PeerServerSession session) {
        session.isBusy.set(false);
        if (!session.queue.isEmpty()) {
            drainNext(session);
        }
    }
}
