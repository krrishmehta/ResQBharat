package com.krinsa.resqbharat.services;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import androidx.annotation.Nullable;

import com.krinsa.resqbharat.bluetooth.BluetoothConnectionManager;
import com.krinsa.resqbharat.interfaces.MessageListener;
import com.krinsa.resqbharat.manager.BleCoroutineClientManager;
import com.krinsa.resqbharat.manager.PeerManager;
import com.krinsa.resqbharat.manager.QueueMessageManager;
import com.krinsa.resqbharat.models.MeshRepository;
import com.krinsa.resqbharat.models.Message;
import com.krinsa.resqbharat.models.Peer;
import com.krinsa.resqbharat.storage.UserDataManager;

import java.util.UUID;

public class MeshNetworkService extends Service {
    public static final String CHANNEL_ID = "resqbharat_mesh_channel";
    public static final String ACTION_STOP_MESH = "com.krinsa.resqbharat.ACTION_STOP_MESH";

    private PeerManager peerManager;
    private BluetoothConnectionManager connectionManager;
    private BleCoroutineClientManager coroutineClientManager;
    private MessageListener messageListener;

    private final IBinder binder = new LocalBinder();
    private final Handler peerHandler = new Handler(Looper.getMainLooper());
    private final Runnable peerCleanupTask = new Runnable() {
        @Override
        public void run() {
            try {
                if (peerManager != null) { peerManager.removeExpiredPeers(); }
            } finally {
                peerHandler.postDelayed(this, 15000);
            }
        }
    };

    @Override
    public void onCreate(){
        super.onCreate();
        createNotificationChannel();
        Intent stopIntent = new Intent(this, MeshNetworkService.class);
        stopIntent.setAction(ACTION_STOP_MESH);

        PendingIntent stopPendingIntent = PendingIntent.getService(
                this,
                101,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Notification notification = new Notification.Builder(MeshNetworkService.this, CHANNEL_ID)
                .setContentTitle("ResQBharat Mesh Active")
                .setContentText("Discovering nearby ResQBharat devices.")
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setOngoing(true)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Exit", stopPendingIntent)
                .build();

        if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q){
            startForeground(1001, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
        } else {
            startForeground(1001, notification);
        }

        coroutineClientManager = new BleCoroutineClientManager();
        peerManager = new PeerManager();
        peerManager.setListener(new PeerManager.PeerListener() {
            @Override
            public void onPeerUpdated(Peer peer) {
                Log.i("PEER_MANAGER", "Peer: " + peer.device.getAddress() + " | RSSI: " + peer.rssi + " | Last seen: " + peer.lastSeen + " | isSubscribed: " + peer.isSubscribed + " | isIncoming: " + peer.isClient + " | isConnected: " + peer.connected);
            }

            @Override
            public void onPeerRemove(String deviceId) {
                Log.i("GATT_DEBUG", "Peer went offline: " + deviceId);
                MeshRepository.updatePeerCount(peerManager.getPeerCount());
            }
        });

        connectionManager = new BluetoothConnectionManager(
                MeshNetworkService.this,
                peerManager,
                coroutineClientManager,
                new BluetoothConnectionManager.Listener() {
                    @Override
                    public void onMessageReceived(Message message) {
                        if(messageListener == null) return;
                        messageListener.onMessageReceived(message);
                    }
                }
        );
        connectionManager.startService();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId){
        if(intent != null && ACTION_STOP_MESH.equals(intent.getAction())){
            Intent closeIntent = new Intent(ACTION_STOP_MESH);
            closeIntent.setPackage(getPackageName());
            sendBroadcast(closeIntent);

            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    private void createNotificationChannel() {
        if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O){
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "ResQBharat Network", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Keeps ResQBharat mesh networking active");
            channel.setShowBadge(false);

            NotificationManager manager = (NotificationManager) getSystemService(NotificationManager.class);
            manager.createNotificationChannel(channel);
        }
    }

    public void setMessageListener(MessageListener messageListener){
        this.messageListener = messageListener;
    }

    public void sendMessageToPeers(String message){
        if(connectionManager == null){
            String messageId = UUID.randomUUID().toString().substring(0,8);
            String userName = UserDataManager.getUserName(MeshNetworkService.this);
            QueueMessageManager.enqueue(new Message(
                    message,
                    messageId,
                    userName,
                    UserDataManager.getUserDeviceId(MeshNetworkService.this),
                    System.currentTimeMillis(),
                    10,
                    true
            ));
        } else {
            connectionManager.sendMessage(message);
        }
    }

    private void stopMeshService(){
        connectionManager.clearUpResources();
        QueueMessageManager.clearQueue();
        peerHandler.removeCallbacks(peerCleanupTask);
        coroutineClientManager.destroy();
        Log.i("MeshNetwokService", "Mesh Network Stopped.");
    }

    @Override
    public void onTaskRemoved(Intent rootIntent){
        super.onTaskRemoved(rootIntent);
        stopMeshService();
    }

    @Override
    public void onDestroy(){
        super.onDestroy();
        stopMeshService();
    }

    public class LocalBinder extends Binder{
        public MeshNetworkService getService(){
            return MeshNetworkService.this;
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) { return binder; }
}
