package com.krinsa.resqbharat.models;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

public class MeshRepository {
    private static final MutableLiveData<Integer> peerCount = new MutableLiveData<>(0);

    public static LiveData<Integer> getPeerCount(){ return peerCount; }
    public static void updatePeerCount(int count){ peerCount.postValue(count); }
}
