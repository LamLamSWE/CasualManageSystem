package com.casualmanage.shared.protocol;

import java.io.IOException;

public final class UnsupportedProtocolVersionException extends IOException {
    private final int version;
    private final String requestId;

    public UnsupportedProtocolVersionException(int version, String requestId) {
        super("Unsupported protocol version: " + version);
        this.version = version;
        this.requestId = requestId;
    }

    public int version() {
        return version;
    }

    public String requestId() {
        return requestId;
    }
}
