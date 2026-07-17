package dev.ralf.focusfirewall;

import java.util.Arrays;

final class IpPacket {
    private static final int UDP_PROTOCOL = 17;

    private IpPacket() {
    }

    static ParsedDnsQuery parseDnsQuery(byte[] packet, int length) {
        if (packet == null || length < 28 || (packet[0] >>> 4) != 4) {
            return null;
        }
        int ipHeaderLength = (packet[0] & 0x0f) * 4;
        if (ipHeaderLength < 20 || length < ipHeaderLength + 8 || (packet[9] & 0xff) != UDP_PROTOCOL) {
            return null;
        }
        int fragment = unsignedShort(packet, 6);
        if ((fragment & 0x1fff) != 0) {
            return null;
        }
        int udpOffset = ipHeaderLength;
        int destinationPort = unsignedShort(packet, udpOffset + 2);
        int udpLength = unsignedShort(packet, udpOffset + 4);
        if (destinationPort != 53 || udpLength < 8 || udpOffset + udpLength > length) {
            return null;
        }
        byte[] dns = Arrays.copyOfRange(packet, udpOffset + 8, udpOffset + udpLength);
        return new ParsedDnsQuery(Arrays.copyOf(packet, ipHeaderLength),
                unsignedShort(packet, udpOffset), dns);
    }

    static byte[] buildDnsResponse(ParsedDnsQuery query, byte[] dnsResponse) {
        int ipHeaderLength = query.ipHeader.length;
        int totalLength = ipHeaderLength + 8 + dnsResponse.length;
        byte[] packet = new byte[totalLength];
        System.arraycopy(query.ipHeader, 0, packet, 0, ipHeaderLength);

        for (int i = 0; i < 4; i++) {
            packet[12 + i] = query.ipHeader[16 + i];
            packet[16 + i] = query.ipHeader[12 + i];
        }
        packet[8] = 64;
        putShort(packet, 2, totalLength);
        putShort(packet, 6, 0);
        putShort(packet, 10, 0);
        putShort(packet, 10, checksum(packet, 0, ipHeaderLength));

        int udpOffset = ipHeaderLength;
        putShort(packet, udpOffset, 53);
        putShort(packet, udpOffset + 2, query.sourcePort);
        putShort(packet, udpOffset + 4, 8 + dnsResponse.length);
        putShort(packet, udpOffset + 6, 0);
        System.arraycopy(dnsResponse, 0, packet, udpOffset + 8, dnsResponse.length);
        return packet;
    }

    private static int checksum(byte[] data, int offset, int length) {
        long sum = 0;
        int end = offset + length;
        for (int i = offset; i + 1 < end; i += 2) {
            sum += unsignedShort(data, i);
        }
        if ((length & 1) != 0) {
            sum += (data[end - 1] & 0xff) << 8;
        }
        while ((sum >>> 16) != 0) {
            sum = (sum & 0xffff) + (sum >>> 16);
        }
        return (int) (~sum) & 0xffff;
    }

    private static int unsignedShort(byte[] value, int offset) {
        return ((value[offset] & 0xff) << 8) | (value[offset + 1] & 0xff);
    }

    private static void putShort(byte[] value, int offset, int number) {
        value[offset] = (byte) (number >>> 8);
        value[offset + 1] = (byte) number;
    }

    static final class ParsedDnsQuery {
        private final byte[] ipHeader;
        private final int sourcePort;
        private final byte[] dnsPayload;

        ParsedDnsQuery(byte[] ipHeader, int sourcePort, byte[] dnsPayload) {
            this.ipHeader = ipHeader;
            this.sourcePort = sourcePort;
            this.dnsPayload = dnsPayload;
        }

        byte[] dnsPayload() {
            return dnsPayload;
        }
    }
}
