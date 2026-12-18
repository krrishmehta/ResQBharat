package com.krinsa.resqbharat.networking;

import com.krinsa.resqbharat.models.Fragment;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class FragmentHandling {
    public List<byte[]> createFragment(String payload, int mtu){
        List<byte[]> fragments = new ArrayList<byte[]>();
        byte[] data = payload.getBytes(StandardCharsets.UTF_8);

        if(data.length < mtu){
            fragments.add(data);
        } else {
            int numFragments = (int) Math.ceil((double) data.length / mtu);

            for(int i=0; i<numFragments; i++){
                int start = i*mtu;

                int end = Math.min(
                        start + mtu,
                        data.length
                );

                byte[] frag = Arrays.copyOfRange(data, start, end);
                fragments.add(frag);
            }
        }
        return fragments;
    }

    public List<byte[]> serializeFragment(List<byte[]> fragments, String messageId, byte packetType){
        List<byte[]> fragmentByte = new ArrayList<>();
        int totalSequence = fragments.size();
        int sequenceNumber = 1;

        for(byte[] payload: fragments){
            Fragment fragment = new Fragment(messageId, sequenceNumber, totalSequence, packetType, payload);
            fragmentByte.add(convertToByte(fragment, messageId));
            sequenceNumber++;
        }
        return fragmentByte;
    }

    private byte[] convertToByte(Fragment fragment, String messageId){
        ByteBuffer buffer = ByteBuffer.allocate(8+2+2+1+fragment.getPayloadLength());
        buffer.order(ByteOrder.BIG_ENDIAN);
        buffer.put(fragment.getPacketType());
        buffer.putShort((short) fragment.getSequenceNumber());
        buffer.putShort((short) fragment.getTotalFragments());
        buffer.put(messageId.getBytes(StandardCharsets.US_ASCII));
        buffer.put(fragment.getPayload());

        byte[] fragmentByte = Arrays.copyOf(
                buffer.array(),
                buffer.position()
        );

        return fragmentByte;
    }

    public Fragment processFragment(byte[] fragmentData){
        if (fragmentData == null || fragmentData.length < 13) return null;
        ByteBuffer buffer = ByteBuffer.wrap(fragmentData);
        buffer.order(ByteOrder.BIG_ENDIAN);

        byte packetType = buffer.get();
        int sequenceNumber = Short.toUnsignedInt(buffer.getShort());
        int totalFragments = Short.toUnsignedInt(buffer.getShort());
        byte[] idByte = new byte[8];
        buffer.get(idByte);
        String messageId = new String(idByte, StandardCharsets.US_ASCII);
        byte[] payload = new byte[buffer.remaining()];
        buffer.get(payload);

        Fragment fragment = new Fragment(
                messageId,
                sequenceNumber,
                totalFragments,
                packetType,
                payload
        );
        return fragment;
    }
}
