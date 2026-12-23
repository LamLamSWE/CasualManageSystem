package com.casualmanage.server.auth;

import com.casualmanage.shared.protocol.ProtocolMessages;
import com.casualmanage.shared.protocol.RequestEnvelope;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ServerRequestDispatcherTest {
    @Test
    void logsInWithHashAndRevokesSessionOnLogout() throws Exception {
        PasswordHasher passwordHasher = new PasswordHasher();
        char[] password = "correct password".toCharArray();
        AccountRecord account = new AccountRecord(
                7,
                "security",
                passwordHasher.hash(password),
                "Security User",
                AccountStatus.ACTIVE,
                Set.of(Role.SECURITY)
        );
        SessionRegistry sessions = new SessionRegistry(Duration.ofMinutes(30));
        AuthenticationService authentication = new AuthenticationService(
                loginName -> Optional.of(account),
                passwordHasher,
                sessions
        );
        ServerRequestDispatcher dispatcher = new ServerRequestDispatcher(
                authentication,
                sessions,
                new AuthorizationRouter()
        );
        var loginPayload = JsonNodeFactory.instance.objectNode()
                .put("loginName", "security")
                .put("password", new String(password));

        var login = dispatcher.dispatch(request(ProtocolMessages.LOGIN, null, loginPayload));
        String token = login.payload().path("sessionToken").asText();
        var logout = dispatcher.dispatch(
                request(ProtocolMessages.LOGOUT, token, JsonNodeFactory.instance.objectNode())
        );
        var afterLogout = dispatcher.dispatch(
                request("SHIFT_LIST", token, JsonNodeFactory.instance.objectNode())
        );

        assertEquals("OK", login.status().name());
        assertEquals("SECURITY", login.payload().path("roles").get(0).asText());
        assertEquals("OK", logout.status().name());
        assertEquals("AUTH_REQUIRED", afterLogout.error().code());
    }

    @Test
    void limitsLoginAfterFiveFailedAttempts() throws Exception {
        PasswordHasher passwordHasher = new PasswordHasher();
        AccountRecord account = new AccountRecord(
                7,
                "security",
                passwordHasher.hash("correct password".toCharArray()),
                "Security User",
                AccountStatus.ACTIVE,
                Set.of(Role.SECURITY)
        );
        SessionRegistry sessions = new SessionRegistry(Duration.ofMinutes(30));
        AuthenticationService authentication = new AuthenticationService(
                loginName -> Optional.of(account),
                passwordHasher,
                sessions
        );
        ServerRequestDispatcher dispatcher = new ServerRequestDispatcher(
                authentication,
                sessions,
                new AuthorizationRouter()
        );
        var invalidLoginPayload = JsonNodeFactory.instance.objectNode()
                .put("loginName", "security")
                .put("password", "incorrect password");

        for (int attempt = 0; attempt < 5; attempt++) {
            var response = dispatcher.dispatch(
                    request(ProtocolMessages.LOGIN, null, invalidLoginPayload)
            );
            assertEquals("AUTH_FAILED", response.error().code());
        }

        var limited = dispatcher.dispatch(request(ProtocolMessages.LOGIN, null, invalidLoginPayload));
        assertEquals("LOGIN_RATE_LIMITED", limited.error().code());
        assertEquals(600, limited.error().retryAfterSeconds());
    }

    @Test
    void permitsPingAndMakesLogoutIdempotent() throws Exception {
        SessionRegistry sessions = new SessionRegistry(Duration.ofMinutes(30));
        ServerRequestDispatcher dispatcher = new ServerRequestDispatcher(
                null,
                sessions,
                new AuthorizationRouter()
        );

        var ping = dispatcher.dispatch(request(ProtocolMessages.PING, null, JsonNodeFactory.instance.objectNode()));
        assertEquals("OK", ping.status().name());

        var logout = dispatcher.dispatch(request(ProtocolMessages.LOGOUT, null, JsonNodeFactory.instance.objectNode()));
        assertEquals("OK", logout.status().name());
        assertEquals("true", logout.payload().path("loggedOut").asText());
    }

    @Test
    void requiresSessionAndEnforcesHandlerRole() throws Exception {
        SessionRegistry sessions = new SessionRegistry(Duration.ofMinutes(30));
        AccountRecord account = new AccountRecord(
                7,
                "casual",
                "not-used",
                "Casual",
                AccountStatus.ACTIVE,
                Set.of(Role.CASUAL)
        );
        SessionCredentials credentials = sessions.issue(account);
        AuthorizationRouter router = new AuthorizationRouter();
        router.register("SHIFT_ASSIGN", Set.of(Role.HOD), (request, principal) ->
                com.casualmanage.shared.protocol.ResponseEnvelope.success(
                        request.requestId(),
                        JsonNodeFactory.instance.objectNode()
                )
        );
        ServerRequestDispatcher dispatcher = new ServerRequestDispatcher(null, sessions, router);

        var unauthenticated = dispatcher.dispatch(
                request("SHIFT_ASSIGN", null, JsonNodeFactory.instance.objectNode())
        );
        var forbidden = dispatcher.dispatch(
                request("SHIFT_ASSIGN", credentials.token(), JsonNodeFactory.instance.objectNode())
        );

        assertEquals("AUTH_REQUIRED", unauthenticated.error().code());
        assertEquals("FORBIDDEN", forbidden.error().code());
    }

    private static RequestEnvelope request(String type, String token, com.fasterxml.jackson.databind.JsonNode payload) {
        return new RequestEnvelope(
                ProtocolMessages.VERSION,
                java.util.UUID.randomUUID().toString(),
                type,
                token,
                payload
        );
    }
}
