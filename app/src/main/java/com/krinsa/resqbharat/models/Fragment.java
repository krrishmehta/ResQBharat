package com.krinsa.resqbharat.models;

public class Fragment {
    private String messageId;
    private int sequenceNumber;
    private int totalFragments;
    private byte packetType;
    private byte[] payload;

    public Fragment(String messageId, int sequenceNumber, int totalFragments, byte packetType, byte[] payload){
        this.messageId = messageId;
        this.sequenceNumber = sequenceNumber;
        this.totalFragments = totalFragments;
        this.packetType = packetType;
        this.payload = payload.clone();
    }

    public String getMessageId(){return messageId;}
    public int getSequenceNumber(){return sequenceNumber;}
    public int getTotalFragments(){return totalFragments;}
    public byte getPacketType(){return packetType;}
    public byte[] getPayload() {return payload.clone();}
    public int getPayloadLength(){return payload.length;}
}
