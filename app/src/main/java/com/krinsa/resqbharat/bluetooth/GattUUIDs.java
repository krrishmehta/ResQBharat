package com.krinsa.resqbharat.bluetooth;

import java.util.UUID;

public final class GattUUIDs {
    private GattUUIDs() {}

    public static final UUID SERVICE_UUID = UUID.fromString("1b800001-6fa4-4453-ba82-1ba1f478376f");
    public static final UUID DEVICE_INFO_UUID = UUID.fromString("1b800002-6fa4-4453-ba82-1ba1f478376f");
    public static final UUID RX_UUID = UUID.fromString("1b800003-6fa4-4453-ba82-1ba1f478376f");
    public static final UUID TX_UUID = UUID.fromString("1b800004-6fa4-4453-ba82-1ba1f478376f");
    public static final UUID CCCD_UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    public static final UUID RESQBHARAT_UUID = UUID.fromString("e813d261-40ca-4cc1-97b5-c4690585f278");
}
