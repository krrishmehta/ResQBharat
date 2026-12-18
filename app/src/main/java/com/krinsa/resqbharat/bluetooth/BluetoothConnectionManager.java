package com.krinsa.resqbharat.bluetooth;

import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattServer;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.krinsa.resqbharat.manager.BleClientMessageSender;
import com.krinsa.resqbharat.manager.BleCoroutineClientManager;
import com.krinsa.resqbharat.manager.PeerManager;
import com.krinsa.resqbharat.manager.QueueMessageManager;
import com.krinsa.resqbharat.models.Fragment;
import com.krinsa.resqbharat.models.MeshRepository;
import com.krinsa.resqbharat.models.Message;
import com.krinsa.resqbharat.models.Peer;
import com.krinsa.resqbharat.networking.FragmentHandling;
import com.krinsa.resqbharat.networking.PacketHandling;
import com.krinsa.resqbharat.networking.PayloadIdentifier;
import com.krinsa.resqbharat.storage.UserDataManager;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BluetoothConnectionManager {
    private final static String TAG = "BluetootConnManager";
    private PeerManager peerManager;
    private BleClientConnection bleClientConnection;
    private BleServerConnection bleServerConnection;
    private BleCoroutineClientManager coroutineClientManager;
    private FragmentHandling fragmentHandling;
    private PacketHandling packetHandling;
    private BluetoothGattServer gattServer;
    private BluetoothGattCharacteristic characteristic;
    private Context context;
    private Listener listener;

    private final ExecutorService executor;
    private final Handler mainHandler;
    private final ConcurrentHashMap<String, String> macToDevice = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ConcurrentHashMap<Integer, Fragment>> receivedFragments = new ConcurrentHashMap<>();
    private final Set<String> messageIds = ConcurrentHashMap.newKeySet();

    public BluetoothConnectionManager(Context context, PeerManager peerManager, BleCoroutineClientManager coroutineClientManager, Listener listener){
        this.peerManager = peerManager;
        this.context = context;
        this.coroutineClientManager = coroutineClientManager;
        this.listener = listener;
        fragmentHandling = new FragmentHandling();
        packetHandling = new PacketHandling();
        executor = Executors.newSingleThreadExecutor();
        mainHandler = new Handler(Looper.getMainLooper());
    }

    public interface Listener{
        void onMessageReceived(Message message);
    }

    private String addr(BluetoothDevice device){
        return device.getAddress() != null ? device.getAddress() : null;
    }

    public void setBleClientConnection(){
        bleClientConnection = new BleClientConnection(
                context,
                peerManager,
                new BleClientConnection.Listener() {
                    @Override
                    public void onDeviceDiscovered(BluetoothDevice device, String peerDeviceId) {
                        String address = addr(device);
                        macToDevice.computeIfAbsent(address, k -> peerDeviceId);
                    }

                    @Override
                    public void onFragmentReceived(BluetoothGatt gatt, byte[] value) {
                        handleClientReceivedMessage(gatt, value);
                    }

                    @Override
                    public void onDescriptorWriteComplete(BluetoothGatt gatt) {
                        Log.w(TAG, "Client: Descriptor write complete");
                        boolean stored = storePeer(gatt);
                        if(!stored) return;
                        MeshRepository.updatePeerCount(peerManager.getPeerCount());
                        byte[] deviceIdPacket = createDeviceIdPacket();
                        sendDeviceId(gatt, deviceIdPacket, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT, 0L);
                    }

                    @Override
                    public void onDeviceDisconnected(BluetoothGatt gatt) {
                        if(gatt == null) return;
                        String address = addr(gatt.getDevice());
                        if(address == null) return;
                        String peerDeviceId = macToDevice.get(address);
                        if(peerDeviceId == null) return;
                        peerManager.removePeer(peerDeviceId);
                        MeshRepository.updatePeerCount(peerManager.getPeerCount());
                    }
                }
        );
    }

    private boolean storePeer(BluetoothGatt gatt){
        Peer peer = peerManager.get(macToDevice.get(addr(gatt.getDevice())));
        if(peer == null) return false;
        peer.device = gatt.getDevice();
        peer.gatt = gatt;
        peer.isClient = false;
        peer.isSubscribed = true;
        peer.connected = true;
        peer.lastSeen = System.currentTimeMillis();
        return true;
    }

    private byte[] createDeviceIdPacket(){
        byte packetType = PayloadIdentifier.PACKET_PEERID;
        byte[] deviceId = UserDataManager.getUserDeviceId(context).getBytes(StandardCharsets.US_ASCII);
        ByteBuffer buffer = ByteBuffer.allocate(1 + deviceId.length);
        buffer.put(packetType);
        buffer.put(deviceId);
        return buffer.array();
    }

    private void sendDeviceId(BluetoothGatt gatt, byte[] payload, int writeType, long delayMs){
        String address = addr(gatt.getDevice());
        coroutineClientManager.onDeviceConnected(gatt);
        BleClientMessageSender.enqueue(
                coroutineClientManager,
                address,
                GattUUIDs.SERVICE_UUID,
                GattUUIDs.RX_UUID,
                payload,
                writeType,
                delayMs
        );
    }

    private void handleClientReceivedMessage(BluetoothGatt gatt, byte[] value){
        if(value == null || value.length == 0 || listener == null) return;
        ByteBuffer buffer = ByteBuffer.wrap(value);
        byte packetType = buffer.get();
        switch (packetType){
            case PayloadIdentifier.MESSAGE_TEXT:
                handleTextMessage(value);
                break;
            case PayloadIdentifier.PACKET_ACK:
                Log.w(TAG, "ACK from server: " + PayloadIdentifier.PACKET_ACK);
                handleClientQueue(gatt);
                break;
        }
    }

    private void handleTextMessage(byte[] value){
        Fragment fragment = fragmentHandling.processFragment(value);
        Log.w(TAG, "Fragment data: " + fragment.getMessageId());
        if(fragment == null) return;
        String messageId = fragment.getMessageId();
        if(messageIds.contains(messageId)) return;
        int sequence = fragment.getSequenceNumber();
        int totalSequence = fragment.getTotalFragments();
        if (totalSequence <= 0 || sequence <= 0 || sequence > totalSequence) { Log.e(TAG, "Invalid fragment sequence number: " + sequence + " total sequence: " + totalSequence); return; }
        ConcurrentHashMap<Integer, Fragment> fragments = receivedFragments.computeIfAbsent(messageId, k -> new ConcurrentHashMap<>());
        fragments.putIfAbsent(sequence, fragment);
        if(fragments.size() != totalSequence) return;
        List<Fragment> orderedFragments = new ArrayList<>();
        for (int i = 1; i <= totalSequence; i++) {
            Fragment current = fragments.get(i);
            if (current == null) return;
            orderedFragments.add(current);
        }
        if (!receivedFragments.remove(messageId, fragments)) return;
        Message chatMessage = packetHandling.processPackets(orderedFragments);
        if (chatMessage == null) return;
        messageIds.add(chatMessage.getMessageId());
        QueueMessageManager.enqueue(chatMessage);
        Log.w(TAG, "Received message: " + chatMessage.getMessage());
        listener.onMessageReceived(chatMessage);
        routeHopMessage(chatMessage);
    }

    private void handleClientQueue(BluetoothGatt gatt){
        if(gatt == null || !QueueMessageManager.hasMessage()) return;
        String peerDeviceId = macToDevice.get(addr(gatt.getDevice()));
        if(peerDeviceId == null) return;
        for(int i=0; i<QueueMessageManager.queueCount(); i++){
            Message message = QueueMessageManager.dequeue();
            if(message.getTtl() == 0 || peerDeviceId.equals(message.getSenderId())) continue;
            String payload = packetHandling.createPacket(message.getMessage(), UserDataManager.getUserDeviceId(context), message.getMessageId(), message.getUsername(), message.getTtl());
            List<byte[]> fragments = fragmentHandling.createFragment(payload, 498);
            List<byte[]> packets = fragmentHandling.serializeFragment(fragments, message.getMessageId(), PayloadIdentifier.MESSAGE_TEXT);
            sendMessageToServer(gatt, packets, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT, 0L);
        }
    }

    public void setBleServerConnection(){
        bleServerConnection = new BleServerConnection(
                context,
                peerManager,
                new BleServerConnection.Listener() {
                    @Override
                    public void onDeviceConnected(BluetoothDevice device) {
                        Log.w(TAG, "Server: connected to client -> " + addr(device));
                    }

                    @Override
                    public void onDeviceDisconnected(BluetoothDevice device) {
                        String deviceId = macToDevice.get(addr(device));
                        if(deviceId == null) return;
                        peerManager.removePeer(deviceId);
                        macToDevice.remove(addr(device));
                        MeshRepository.updatePeerCount(peerManager.getPeerCount());
                        Log.w(TAG, "Server: disconnected from client -> " + addr(device));
                    }

                    @Override
                    public void onSubscribedDevice(BluetoothDevice device) {
                        Log.w(TAG, "Server: Subscribed to client -> " + addr(device));
                    }

                    @Override
                    public void onMessageReceived(BluetoothDevice device, byte[] value) {
                        handleServerMessageReceived(device, value);
                    }
                }
        );
    }

    private void handleServerMessageReceived(BluetoothDevice device, byte[] value) {
        if(value == null || value.length == 0 || listener == null) return;
        ByteBuffer buffer = ByteBuffer.wrap(value);
        byte packetType = buffer.get();
        switch (packetType){
            case PayloadIdentifier.MESSAGE_TEXT:
                handleTextMessage(value);
                break;
            case PayloadIdentifier.PACKET_PEERID:
                handlePeerPacket(device, value);
                break;
        }
    }

    private void handlePeerPacket(BluetoothDevice device, byte[] value) {
        String address = addr(device);
        ByteBuffer buffer = ByteBuffer.wrap(value);
        byte packetType = buffer.get();
        if(packetType != PayloadIdentifier.PACKET_PEERID) return;
        byte[] deviceIdBytes = new byte[buffer.remaining()];
        buffer.get(deviceIdBytes);
        String peerDeviceId = new String(deviceIdBytes, StandardCharsets.US_ASCII);
        Log.w(TAG, "Client device id: " + peerDeviceId);

        macToDevice.computeIfAbsent(address, k -> peerDeviceId);
        Peer peer = peerDeviceId != null ? peerManager.get(peerDeviceId) : null;
        if(peer == null) { Log.e(TAG, "Server: client data not found in peer manager -> " + peerDeviceId); return; }
        peer.isSubscribed = true;
        peer.isClient = true;
        peer.connected = true;
        peer.lastSeen = System.currentTimeMillis();
        peer.device = device;
        MeshRepository.updatePeerCount(peerManager.getPeerCount());
        executor.execute(() -> {
            sendAckToClient(device);
            Log.w(TAG, "Acknowledge payload sent to server");
            mainHandler.postDelayed(() -> {
                handleServerQueue(device, peer.privateId);
            }, 300L);
        });
    }

    private void sendAckToClient(BluetoothDevice device){
        if(device == null){ Log.w(TAG, "Device is null"); return;};
        if(gattServer == null){ Log.w(TAG, "Gatt server is null"); return;};
        if(characteristic == null) { Log.w(TAG, "Characteristic is null"); return;};
        byte[] ackPacket = new byte[]{PayloadIdentifier.PACKET_ACK};
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gattServer.notifyCharacteristicChanged(device, characteristic, false, ackPacket);
            } else {
                characteristic.setValue(ackPacket);
                gattServer.notifyCharacteristicChanged(device, characteristic, false);
            }
        } catch (SecurityException e){
            Log.w(TAG, e.getMessage());
        }
    }

    private void handleServerQueue(BluetoothDevice device, String peerDeviceId){
        if(device == null || !QueueMessageManager.hasMessage() || peerDeviceId == null) return;
        for(int i=0; i<QueueMessageManager.queueCount(); i++){
            Message message = QueueMessageManager.dequeue();
            if(message.getTtl() == 0 || peerDeviceId.equals(message.getSenderId())) continue;
            String payload = packetHandling.createPacket(message.getMessage(), UserDataManager.getUserDeviceId(context), message.getMessageId(), message.getUsername(), message.getTtl());
            List<byte[]> fragments = fragmentHandling.createFragment(payload, 498);
            List<byte[]> packets = fragmentHandling.serializeFragment(fragments, message.getMessageId(), PayloadIdentifier.MESSAGE_TEXT);
            sendMessageToClient(device, packets);
        }
    }

    private void sendMessageToServer(BluetoothGatt gatt, List<byte[]> packets, int writeType, long delayMs){
        if(gatt == null) return;
        String address = addr(gatt.getDevice());
        if(address == null) return;
        for(byte[] packet: packets){
            BleClientMessageSender.enqueue(
                    coroutineClientManager,
                    address,
                    GattUUIDs.SERVICE_UUID,
                    GattUUIDs.RX_UUID,
                    packet,
                    writeType,
                    delayMs
            );
        }
    }

    private void sendMessageToClient(BluetoothDevice device, List<byte[]> packets){
        if(device == null){ Log.w(TAG, "Device is null"); return;};
        if(gattServer == null){ Log.w(TAG, "Gatt server is null"); return;};
        if(characteristic == null) { Log.w(TAG, "Characteristic is null"); return;};
        try{
            for(byte[] packet: packets) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    gattServer.notifyCharacteristicChanged(device, characteristic, false, packet);
                } else {
                    characteristic.setValue(packet);
                    gattServer.notifyCharacteristicChanged(device, characteristic, false);
                }
            }
        } catch (SecurityException e){
            Log.e(TAG, e.getMessage());
        }
    }

    public void sendMessage(String message){
        String messageId = UUID.randomUUID().toString().substring(0,8);
        String sourceId = UserDataManager.getUserDeviceId(context);
        String userName = UserDataManager.getUserName(context);
        boolean isClientsAvail = peerManager.getClientSubscribed().size() > 0;
        boolean isServerAvail = peerManager.getServerSubscribed().size() > 0;
        if(!isClientsAvail && !isServerAvail) {
            Log.i(TAG, "Message Queue: " + message);
            QueueMessageManager.enqueue(new Message(message, messageId, userName, sourceId, System.currentTimeMillis(), 10, true));
            return;
        }
        String payload = packetHandling.createPacket(message, sourceId, messageId, userName, 10);
        List<byte[]> fragments = fragmentHandling.createFragment(payload, 498);
        List<byte[]> packets = fragmentHandling.serializeFragment(fragments, messageId, PayloadIdentifier.MESSAGE_TEXT);
        for(Peer peer: peerManager.getPeers()) {
            if(!peer.isClient) {
                sendMessageToServer(peer.gatt, packets, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT, 0L);
            } else {
                sendMessageToClient(peer.device, packets);
            }
        }
    }

    private void routeHopMessage(Message message){
        boolean isClientsAvail = peerManager.getClientSubscribed().size() > 0;
        boolean isServerAvail = peerManager.getServerSubscribed().size() > 0;
        if(message.getTtl() == 0) return;
        if(!isClientsAvail && !isServerAvail) {
            Log.i(TAG, "Route message Queue: " + message);
            QueueMessageManager.enqueue(new Message(message.getMessage(), message.getMessageId(), message.getUsername(), message.getSenderId(), System.currentTimeMillis(), message.getTtl(), false));
            return;
        }
        String payload = packetHandling.createPacket(message.getMessage(), message.getSenderId(), message.getMessageId(), message.getUsername(), message.getTtl());
        List<byte[]> fragments = fragmentHandling.createFragment(payload, 498);
        List<byte[]> packets = fragmentHandling.serializeFragment(fragments, message.getMessageId(), PayloadIdentifier.MESSAGE_TEXT);
        for(Peer peer: peerManager.getPeers()){
            if(message.getSenderId().equals(peer.privateId)) continue;
            if(!peer.isClient) {
                sendMessageToServer(peer.gatt, packets, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT, 0L);
            } else {
                sendMessageToClient(peer.device, packets);
            }
        }
    }

    public void startService(){
        setBleServerConnection();
        setBleClientConnection();
        if(bleServerConnection == null || bleClientConnection == null){
            Log.e(TAG, "Server or Client connection is null");
            return;
        }
        executor.execute(() -> {
            boolean isStart = bleServerConnection.start();
            if(!isStart){
                bleServerConnection.stopAdvertising();
                bleServerConnection.stopServer();
                return;
            } else {
                gattServer = bleServerConnection.getGattServer();
                characteristic = bleServerConnection.getCharacteristic();
            }
            mainHandler.postDelayed(() -> {
                bleClientConnection.startScanning();
            }, 500L);
        });
    }

    public void clearUpResources(){
        bleServerConnection.stopAdvertising();
        bleClientConnection.stopScanning();
        bleServerConnection.stopServer();
        bleClientConnection.disconnect();
    }
}