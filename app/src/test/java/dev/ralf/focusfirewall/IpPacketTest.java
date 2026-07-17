package dev.ralf.focusfirewall;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

public class IpPacketTest {
    @Test
    public void parsesQueryAndBuildsChecksummedSwappedResponse() {
        byte[] dns = query("youtube.com");
        byte[] packet = new byte[20 + 8 + dns.length];
        packet[0] = 0x45;
        putShort(packet, 2, packet.length);
        packet[8] = 64;
        packet[9] = 17;
        byte[] client = new byte[]{10, 0, 2, 15};
        byte[] server = new byte[]{10, 77, 0, 1};
        System.arraycopy(client, 0, packet, 12, 4);
        System.arraycopy(server, 0, packet, 16, 4);
        putShort(packet, 20, 40000);
        putShort(packet, 22, 53);
        putShort(packet, 24, 8 + dns.length);
        System.arraycopy(dns, 0, packet, 28, dns.length);

        IpPacket.ParsedDnsQuery parsed = IpPacket.parseDnsQuery(packet, packet.length);
        assertNotNull(parsed);
        assertEquals("youtube.com", DnsMessage.firstQuestionName(parsed.dnsPayload(),
                parsed.dnsPayload().length));

        byte[] nxdomain = DnsMessage.errorResponse(dns, 3);
        byte[] response = IpPacket.buildDnsResponse(parsed, nxdomain);
        assertArrayEquals(server, slice(response, 12, 4));
        assertArrayEquals(client, slice(response, 16, 4));
        assertEquals(53, unsignedShort(response, 20));
        assertEquals(40000, unsignedShort(response, 22));
        assertEquals(response.length, unsignedShort(response, 2));
        assertEquals(0xffff, headerChecksumSum(response));
    }

    private static byte[] query(String host) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        output.writeBytes(new byte[]{0x12, 0x34, 0x01, 0x00, 0x00, 0x01,
                0x00, 0x00, 0x00, 0x00, 0x00, 0x00});
        for (String label : host.split("\\.")) {
            byte[] bytes = label.getBytes(StandardCharsets.US_ASCII);
            output.write(bytes.length);
            output.writeBytes(bytes);
        }
        output.write(0);
        output.writeBytes(new byte[]{0x00, 0x01, 0x00, 0x01});
        return output.toByteArray();
    }

    private static int headerChecksumSum(byte[] packet) {
        long sum = 0;
        for (int i = 0; i < 20; i += 2) {
            sum += unsignedShort(packet, i);
        }
        while ((sum >>> 16) != 0) {
            sum = (sum & 0xffff) + (sum >>> 16);
        }
        return (int) sum;
    }

    private static byte[] slice(byte[] source, int offset, int length) {
        byte[] result = new byte[length];
        System.arraycopy(source, offset, result, 0, length);
        return result;
    }

    private static int unsignedShort(byte[] value, int offset) {
        return ((value[offset] & 0xff) << 8) | (value[offset + 1] & 0xff);
    }

    private static void putShort(byte[] value, int offset, int number) {
        value[offset] = (byte) (number >>> 8);
        value[offset + 1] = (byte) number;
    }
}
