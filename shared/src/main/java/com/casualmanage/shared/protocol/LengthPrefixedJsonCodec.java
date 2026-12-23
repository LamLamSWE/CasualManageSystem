package com.casualmanage.shared.protocol;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Objects;

public final class LengthPrefixedJsonCodec {
    public static final int DEFAULT_MAX_FRAME_BYTES = 1_048_576;

    private final int maxFrameBytes;

    public LengthPrefixedJsonCodec() {
        this(DEFAULT_MAX_FRAME_BYTES);
    }

    public LengthPrefixedJsonCodec(int maxFrameBytes) {
        if (maxFrameBytes < 1) {
            throw new IllegalArgumentException("maxFrameBytes must be positive");
        }
        this.maxFrameBytes = maxFrameBytes;
    }

    public byte[] readFrame(InputStream input) throws IOException {
        Objects.requireNonNull(input, "input");
        DataInputStream dataInput = new DataInputStream(input);
        int firstByte = dataInput.read();
        if (firstByte == -1) {
            return null;
        }

        int length = (firstByte << 24)
                | (readRequiredByte(dataInput) << 16)
                | (readRequiredByte(dataInput) << 8)
                | readRequiredByte(dataInput);
        if (length < 1 || length > maxFrameBytes) {
            throw new IOException("Frame length outside allowed range");
        }

        byte[] frame = new byte[length];
        dataInput.readFully(frame);
        return frame;
    }

    public void writeFrame(OutputStream output, byte[] payload) throws IOException {
        Objects.requireNonNull(output, "output");
        Objects.requireNonNull(payload, "payload");
        if (payload.length < 1 || payload.length > maxFrameBytes) {
            throw new IOException("Frame length outside allowed range");
        }

        DataOutputStream dataOutput = new DataOutputStream(output);
        dataOutput.writeInt(payload.length);
        dataOutput.write(payload);
        dataOutput.flush();
    }

    private static int readRequiredByte(DataInputStream input) throws IOException {
        int value = input.read();
        if (value == -1) {
            throw new EOFException("Incomplete frame header");
        }
        return value;
    }
}
