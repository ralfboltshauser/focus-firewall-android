package dev.ralf.focusfirewall;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

public class DnsMessageTest {
    @Test
    public void parsesQuestionAndBuildsNxdomain() {
        byte[] query = query("m.youtube.com");
        assertEquals("m.youtube.com", DnsMessage.firstQuestionName(query, query.length));

        byte[] response = DnsMessage.errorResponse(query, 3);
        assertNotNull(response);
        assertEquals(query[0], response[0]);
        assertEquals(query[1], response[1]);
        assertEquals(0x81, response[2] & 0xff);
        assertEquals(0x83, response[3] & 0xff);
        assertEquals(0, response[6]);
        assertEquals(0, response[7]);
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
}
