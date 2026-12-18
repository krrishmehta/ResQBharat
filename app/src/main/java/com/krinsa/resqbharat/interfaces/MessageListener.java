package com.krinsa.resqbharat.interfaces;

import com.krinsa.resqbharat.models.Message;

public interface MessageListener {
    void onMessageReceived(Message message);
}
