package com.krinsa.resqbharat.networking;

public final class PayloadIdentifier {
    public final static byte MESSAGE_TEXT = 0x01;
    public final static byte MESSAGE_VIDEO = 0x02;
    public final static byte MESSAGE_IMAGE = 0x03;
    public final static byte MESSAGE_RECORDING = 0x04;
    public final static byte MESSAGE_SOS = 0x05;
    public static final byte PACKET_DATA = 0x06;
    public static final byte PACKET_ACK = 0x07;
    public static final byte PACKET_HANDSHAKE = 0x08;
    public static final byte PACKET_PEERID = 0x09;

    private PayloadIdentifier() { }
}
