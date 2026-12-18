package com.krinsa.resqbharat.models.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.krinsa.resqbharat.models.Message;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class MessageViewModel extends ViewModel {
    private final List<Message> tempMessage = new ArrayList<>();
    private final MutableLiveData<List<Message>> messages = new MutableLiveData<>(new ArrayList<>());

    public LiveData<List<Message>> getMessages(){
        return messages;
    }

    public void addMessage(String text, String username, String senderId, int ttl, boolean sentByMe){
        Message message = new Message(
                text,
                UUID.randomUUID().toString().substring(0, 8),
                username,
                senderId,
                System.currentTimeMillis(),
                ttl,
                sentByMe
        );

        tempMessage.add(message);
        messages.setValue(new ArrayList<>(tempMessage));
    }

    public void clearMessages(){
        tempMessage.clear();
        messages.setValue(new ArrayList<>());
    }
}
