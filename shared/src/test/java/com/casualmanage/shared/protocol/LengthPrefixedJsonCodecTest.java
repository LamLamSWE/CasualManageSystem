package com.casualmanage.shared.protocol;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LengthPrefixedJsonCodecTest {
    private final LengthPrefixedJsonCodec codec = new LengthPrefixedJsonCodec(1024);

    @Test
    void roundTripsFrameWhenInputArrivesOneByteAtATime() throws IOException {
        byte[] expected = "{\"type\":\"PING\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        codec.writeFrame(output, expected);

        byte[] encoded = output.toByteArray();
        InputStream fragmented = new ByteArrayInputStream(encoded) {
            @Override
            public synchronized int read(byte[] bytes, int offset, int length) {
                return super.read(bytes, offset, Math.min(1, length));
            }
        };

        assertArrayEquals(expected, codec.readFrame(fragmented));
        assertNull(codec.readFrame(fragmented));
    }

    @Test
    void readsMultipleFramesFromOneStream() throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] first = new byte[]{1, 2};
        byte[] second = new byte[]{3, 4, 5};
        codec.writeFrame(output, first);
        codec.writeFrame(output, second);

        ByteArrayInputStream input = new ByteArrayInputStream(output.toByteArray());
        assertArrayEquals(first, codec.readFrame(input));
        assertArrayEquals(second, codec.readFrame(input));
    }

    @Test
    void rejectsEmptyOversizedAndTruncatedFrames() {
        assertThrows(IOException.class, () -> codec.writeFrame(new ByteArrayOutputStream(), new byte[0]));
        assertThrows(IOException.class, () -> codec.writeFrame(new ByteArrayOutputStream(), new byte[1025]));
        assertThrows(IOException.class, () -> codec.readFrame(new ByteArrayInputStream(new byte[]{0, 0, 0, 5, 1})));

        byte[] oversizedHeader = new byte[]{0, 0, 4, 1};
        assertThrows(IOException.class, () -> codec.readFrame(new ByteArrayInputStream(oversizedHeader)));
    }
}
