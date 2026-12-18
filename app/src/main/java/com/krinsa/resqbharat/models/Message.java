package com.krinsa.resqbharat.models;

import java.util.Objects;

public class Message {
    private final String message;
    private final String messageId;
    private final String Username;
    private final String senderId;
    private final long timeStamp;
    private final int ttl;
    private final boolean sentByMe;

    public Message(String message, String messageId, String Username, String senderId, long timeStamp, int ttl, boolean sentByMe){
        this.message = message;
        this.messageId = messageId;
        this.Username = Username;
        this.timeStamp = timeStamp;
        this.sentByMe = sentByMe;
        this.senderId = senderId;
        this.ttl = ttl;
    }

    public String getMessage(){return message;}
    public String getMessageId(){return messageId;}
    public String getUsername(){return Username;}
    public String getSenderId(){return senderId;}
    public long getTimeStamp(){return timeStamp;}
    public int getTtl(){return ttl;}
    public boolean isSentByMe(){return sentByMe;}

    @Override
    public boolean equals(Object obj){
        if(this == obj) return true;

        if(!(obj instanceof Message)) return false;

        Message other = (Message) obj;

        return timeStamp == other.timeStamp
                && sentByMe == other.sentByMe
                && Objects.equals(messageId, other.messageId)
                && Objects.equals(message, other.message)
                && Objects.equals(Username, other.Username)
                && Objects.equals(senderId, other.senderId);
    }

    @Override
    public int hashCode(){
        return Objects.hash(
                messageId,
                message,
                Username,
                sentByMe,
                timeStamp,
                sentByMe
        );
    }
}
