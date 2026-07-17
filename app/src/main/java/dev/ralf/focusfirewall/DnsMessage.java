package dev.ralf.focusfirewall;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

final class DnsMessage {
    private static final int HEADER_LENGTH = 12;

    private DnsMessage() {
    }

    static String firstQuestionName(byte[] message, int length) {
        if (message == null || length < HEADER_LENGTH || unsignedShort(message, 4) < 1) {
            return null;
        }
        NameResult result = readName(message, length, HEADER_LENGTH, 0);
        return result == null ? null : result.name.toLowerCase(Locale.ROOT);
    }

    static byte[] errorResponse(byte[] query, int responseCode) {
        if (query == null || query.length < HEADER_LENGTH) {
            return null;
        }
        int questions = unsignedShort(query, 4);
        int end = HEADER_LENGTH;
        for (int i = 0; i < questions; i++) {
            NameResult name = readName(query, query.length, end, 0);
            if (name == null || name.nextOffset + 4 > query.length) {
                return null;
            }
            end = name.nextOffset + 4;
        }

        byte[] response = Arrays.copyOf(query, end);
        response[2] = (byte) ((query[2] & 0x79) | 0x80);
        response[3] = (byte) (0x80 | (responseCode & 0x0f));
        Arrays.fill(response, 6, 12, (byte) 0);
        return response;
    }

    private static NameResult readName(byte[] message, int length, int offset, int depth) {
        if (depth > 8 || offset < 0 || offset >= length) {
            return null;
        }
        ByteArrayOutputStream name = new ByteArrayOutputStream();
        int cursor = offset;
        int nextOffset = -1;
        int labels = 0;

        while (cursor < length && labels++ < 128) {
            int labelLength = message[cursor] & 0xff;
            if (labelLength == 0) {
                if (nextOffset < 0) {
                    nextOffset = cursor + 1;
                }
                return new NameResult(new String(name.toByteArray(), StandardCharsets.US_ASCII), nextOffset);
            }
            if ((labelLength & 0xc0) == 0xc0) {
                if (cursor + 1 >= length) {
                    return null;
                }
                int pointer = ((labelLength & 0x3f) << 8) | (message[cursor + 1] & 0xff);
                NameResult pointed = readName(message, length, pointer, depth + 1);
                if (pointed == null) {
                    return null;
                }
                if (name.size() > 0 && !pointed.name.isEmpty()) {
                    name.write('.');
                }
                byte[] pointedBytes = pointed.name.getBytes(StandardCharsets.US_ASCII);
                name.write(pointedBytes, 0, pointedBytes.length);
                return new NameResult(new String(name.toByteArray(), StandardCharsets.US_ASCII), cursor + 2);
            }
            if ((labelLength & 0xc0) != 0 || labelLength > 63 || cursor + 1 + labelLength > length) {
                return null;
            }
            if (name.size() > 0) {
                name.write('.');
            }
            name.write(message, cursor + 1, labelLength);
            cursor += labelLength + 1;
        }
        return null;
    }

    private static int unsignedShort(byte[] value, int offset) {
        return ((value[offset] & 0xff) << 8) | (value[offset + 1] & 0xff);
    }

    private static final class NameResult {
        final String name;
        final int nextOffset;

        NameResult(String name, int nextOffset) {
            this.name = name;
            this.nextOffset = nextOffset;
        }
    }
}
