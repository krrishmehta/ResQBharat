package com.krinsa.resqbharat.manager;

import android.bluetooth.BluetoothDevice;
import android.util.Log;

import com.krinsa.resqbharat.models.Peer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class PeerManager {
    private static final long PEER_TIMEOUT = 15000;
    private final Map<String, Peer> peers = new ConcurrentHashMap<>();

    public interface PeerListener{
        void onPeerUpdated(Peer peer);
        void onPeerRemove(String deviceId);
    }

    private PeerListener listener;

    public synchronized void setListener(PeerListener listener){
        this.listener = listener;
    }

    public void updatePeer(String deviceId, int rssi, BluetoothDevice device){
        Peer peer;
        PeerListener currentListener;

        synchronized (this) {
            peer = peers.computeIfAbsent(deviceId, id -> new Peer(deviceId, device));
            peer.rssi = rssi;
            peer.lastSeen = System.currentTimeMillis();
            currentListener = listener;
        }
        if(currentListener != null){
            currentListener.onPeerUpdated(peer);
        }
    }

    public synchronized int getPeerCount(){
        return peers.size();
    }
    public Peer get(String deviceId) { return peers.get(deviceId); }
    public List<Peer> getPeers(){ return new ArrayList<>(peers.values()); }
    public boolean isConnected(String deviceId){ return peers.get(deviceId).connected; }
    public void removePeer(String deviceId){ peers.remove(deviceId); }
    public boolean isAvailable(String deviceId){ return peers.containsKey(deviceId); }

    public List<Peer> getClientSubscribed(){
        List<Peer> clientSubscribed = new ArrayList<>();
        for(Peer peer: peers.values()){
            if(peer.connected && !peer.isClient && peer.isSubscribed){
                clientSubscribed.add(peer);
            }
        }
        return clientSubscribed;
    }

    public List<Peer> getServerSubscribed(){
        List<Peer> serverSubscribed = new ArrayList<>();
        for(Peer peer: peers.values()){
            if(peer.connected && peer.isClient && peer.isSubscribed){
                serverSubscribed.add(peer);
            }
        }
        return serverSubscribed;
    }

    public void removeExpiredPeers(){
        List<String> removed = new ArrayList<>();
        PeerListener currentListener;
        long now = System.currentTimeMillis();

        synchronized (this){
            peers.entrySet().removeIf(entry -> {
               Peer peer = entry.getValue();
               boolean expired = now - peer.lastSeen > PEER_TIMEOUT;

               if(expired){
                   if(peer.connected) {
                       peer.connected = false;
                       if(peer.gatt != null){
                           peer.gatt.disconnect();
                       }
                   }
                   removed.add(entry.getKey());
                   return true;
               }
               return false;
            });
            currentListener = listener;
        }

        if(currentListener != null){
            for(String address: removed){
                currentListener.onPeerRemove(address);
            }
        }
    }
}
