package com.krinsa.resqbharat.networking;

import com.krinsa.resqbharat.models.Fragment;
import com.krinsa.resqbharat.models.Message;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class PacketHandling {
    private final static int MAX_HOP = 10;
    private final static int TEXT_MAX_LENGTH = 7000;

    private Map<String, List<Fragment>> receivedFragments = new ConcurrentHashMap<String, List<Fragment>>();
    JSONObject packet;

    public String createPacket(String message, String sourceId, String messageId, String senderName, int ttl){
        try{
            packet = new JSONObject();
            byte[] messageByte = message.getBytes(StandardCharsets.UTF_8);
            byte[] truncValue;

            if(messageByte.length > 7000){
                truncValue = Arrays.copyOfRange(messageByte, 0, TEXT_MAX_LENGTH);
            } else {
                truncValue = Arrays.copyOfRange(messageByte, 0, messageByte.length);
            }

            message = new String(truncValue, StandardCharsets.UTF_8);

            packet.put("mid", messageId);
            packet.put("msg", message);
            packet.put("sid", sourceId);
            packet.put("sn", senderName);
            packet.put("ttl", normalizeTTL(ttl));

            return packet.toString();
        } catch (JSONException e){
            e.printStackTrace();
        }
        return null;
    }

    public Message processPackets(List<Fragment> fragments){
        Message chatMessage;
        JSONObject payload;
        String jsonPayload;
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();

        for(Fragment fragment: fragments){
            outputStream.write(fragment.getPayload(), 0, fragment.getPayloadLength());
        }

        jsonPayload = new String(outputStream.toByteArray(), StandardCharsets.UTF_8);
        try {
            payload = new JSONObject(jsonPayload);
            chatMessage = new Message(
                    payload.optString("msg"),
                    payload.optString("mid"),
                    payload.optString("sn"),
                    payload.optString("sid"),
                    System.currentTimeMillis(),
                    normalizeTTL(payload.optInt("ttl") - 1),
                    false
            );
            return chatMessage;
        } catch (JSONException e){
            e.printStackTrace();
        }
        return null;
    }

    private int normalizeTTL(int ttl){
        return Math.max(0, Math.min(ttl, MAX_HOP));
    }
}
