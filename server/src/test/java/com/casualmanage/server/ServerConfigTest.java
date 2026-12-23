package com.casualmanage.server;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;

class ServerConfigTest {
    @Test
    void refusesNonLoopbackBindingWithoutTls() {
        assertThrows(IllegalArgumentException.class, () ->
                new ServerConfig("0.0.0.0", 5050, 32, 64, 30)
        );
    }
}
