package com.casualmanage.server.audit;

import com.casualmanage.server.auth.AuthorizationRouter;
import com.casualmanage.server.auth.Role;
import com.casualmanage.server.auth.SessionPrincipal;
import com.casualmanage.shared.protocol.RequestEnvelope;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AuditRequestHandlerTest {
    @Test
    void restrictsAuditQueriesByRoleAndScopesHrToOwnEvents() throws Exception {
        FakeRepository repository = new FakeRepository();
        AuthorizationRouter router = createRouter(repository);

        var adminResponse = router.dispatch(
                request("ADMIN_AUDIT_LIST"),
                principal(Role.ADMIN, 10)
        );
        var hrResponse = router.dispatch(
                request("HR_AUDIT_LIST"),
                principal(Role.HR, 20)
        );
        var forbidden = router.dispatch(
                request("ADMIN_AUDIT_LIST"),
                principal(Role.HR, 20)
        );

        assertEquals("OK", adminResponse.status().name());
        assertEquals(1, adminResponse.payload().path("events").size());
        assertEquals("OK", hrResponse.status().name());
        assertEquals(20, repository.requestedHrActorId);
        assertEquals("FORBIDDEN", forbidden.error().code());
    }

    @Test
    void rejectsPageSizesAboveLimit() throws Exception {
        var response = createRouter(new FakeRepository()).dispatch(
                request("ADMIN_AUDIT_LIST", JsonNodeFactory.instance.objectNode().put("limit", 101)),
                principal(Role.ADMIN, 10)
        );

        assertEquals("INVALID_REQUEST", response.error().code());
    }

    private static AuthorizationRouter createRouter(FakeRepository repository) {
        AuthorizationRouter router = new AuthorizationRouter();
        new AuditRequestHandler(new AuditService(repository)).register(router);
        return router;
    }

    private static RequestEnvelope request(String type) {
        return request(type, JsonNodeFactory.instance.objectNode());
    }

    private static RequestEnvelope request(String type, com.fasterxml.jackson.databind.JsonNode payload) {
        return new RequestEnvelope(1, UUID.randomUUID().toString(), type, null, payload);
    }

    private static SessionPrincipal principal(Role role, long accountId) {
        return new SessionPrincipal(accountId, "test", "Test User", Set.of(role), Instant.now().plusSeconds(60));
    }

    private static final class FakeRepository implements AuditRepository {
        private long requestedHrActorId;

        @Override
        public List<AuditEventRecord> listAll(int offset, int limit) {
            return List.of(new AuditEventRecord(
                    1, null, "SYSTEM", null, "CREATED", "ACCOUNT", 1,
                    Instant.parse("2026-01-01T00:00:00Z"), "{\"roles\":[\"ADMIN\"]}"
            ));
        }

        @Override
        public List<AuditEventRecord> listHrEvents(long actorAccountId, int offset, int limit) {
            requestedHrActorId = actorAccountId;
            return List.of();
        }
    }
}
