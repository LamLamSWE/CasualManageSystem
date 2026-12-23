package com.casualmanage.server.database;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MariaDbConnectionFactoryTest {
    @Test
    void acceptsMariaDbJdbcUrls() {
        assertDoesNotThrow(() ->
                new MariaDbConnectionFactory(
                        "jdbc:mariadb://127.0.0.1:3307/casual_manage_system",
                        "root",
                        "test-password"
                )
        );
    }

    @Test
    void rejectsNonMariaDbJdbcUrls() {
        assertThrows(IllegalArgumentException.class, () ->
                new MariaDbConnectionFactory(
                        "jdbc:mysql://127.0.0.1:3306/casual_manage_system",
                        "root",
                        "test-password"
                )
        );
    }

    @Test
    void acceptsEmptyPasswordOnlyForLoopbackConnections() {
        assertDoesNotThrow(() ->
                new MariaDbConnectionFactory(
                        "jdbc:mariadb://127.0.0.1:3307/casual_manage_system",
                        "root",
                        ""
                )
        );
        assertThrows(IllegalArgumentException.class, () ->
                new MariaDbConnectionFactory(
                        "jdbc:mariadb://db.example.test:3307/casual_manage_system",
                        "root",
                        ""
                )
        );
    }
}
