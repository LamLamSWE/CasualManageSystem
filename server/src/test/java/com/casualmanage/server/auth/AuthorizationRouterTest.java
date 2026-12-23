package com.casualmanage.server.auth;

import com.casualmanage.shared.protocol.ProtocolMessages;
import com.casualmanage.shared.protocol.RequestEnvelope;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AuthorizationRouterTest {
    @Test
    void deniesRoleNotInHandlerAllowList() throws Exception {
        AuthorizationRouter router = new AuthorizationRouter();
        router.register("SHIFT_ASSIGN", Set.of(Role.HOD), (request, principal) ->
                com.casualmanage.shared.protocol.ResponseEnvelope.success(
                        request.requestId(),
                        JsonNodeFactory.instance.objectNode()
                )
        );

        var response = router.dispatch(
                new RequestEnvelope(
                        ProtocolMessages.VERSION,
                        "10000000-0000-4000-8000-000000000001",
                        "SHIFT_ASSIGN",
                        "token",
                        JsonNodeFactory.instance.objectNode()
                ),
                new SessionPrincipal(7, "casual", "Casual", Set.of(Role.CASUAL), java.time.Instant.now())
        );

        assertEquals("FORBIDDEN", response.error().code());
    }

    @Test
    void unknownHandlerIsNotImplicitlyAllowed() throws Exception {
        AuthorizationRouter router = new AuthorizationRouter();
        var response = router.dispatch(
                new RequestEnvelope(
                        ProtocolMessages.VERSION,
                        "10000000-0000-4000-8000-000000000002",
                        "UNREGISTERED_OPERATION",
                        "token",
                        JsonNodeFactory.instance.objectNode()
                ),
                new SessionPrincipal(7, "casual", "Casual", Set.of(Role.CASUAL), java.time.Instant.now())
        );

        assertEquals("NOT_IMPLEMENTED", response.error().code());
    }
}
