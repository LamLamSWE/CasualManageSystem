package com.casualmanage.server.auth;

import com.casualmanage.shared.protocol.RequestEnvelope;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class AdministratorRequestHandlerTest {
    @Test
    void createsAccountWithHashedPasswordAndRequiresAdminRole() throws Exception {
        FakeRepository repository = new FakeRepository();
        AuthorizationRouter router = createRouter(repository);
        var payload = JsonNodeFactory.instance.objectNode()
                .put("loginName", "New.HR")
                .put("displayName", "New HR")
                .put("password", "Strong-password-123")
                .set("roles", JsonNodeFactory.instance.arrayNode().add("HR"));

        var created = router.dispatch(request("ADMIN_ACCOUNT_CREATE", payload), principal(Role.ADMIN));
        var forbidden = router.dispatch(
                request("ADMIN_ACCOUNTS_LIST", JsonNodeFactory.instance.objectNode()),
                principal(Role.HR)
        );

        assertEquals("OK", created.status().name());
        assertEquals("new.hr", created.payload().path("loginName").asText());
        assertEquals("HR", created.payload().path("roles").get(0).asText());
        assertNull(created.payload().get("password"));
        assertNull(payload.get("password"));
        assertNotEquals("Strong-password-123", repository.passwordHash);
        assertEquals(1, repository.actorAccountId);
        assertEquals("FORBIDDEN", forbidden.error().code());
    }

    @Test
    void rejectsRemovingOwnAdminRole() throws Exception {
        var response = createRouter(new FakeRepository()).dispatch(
                request(
                        "ADMIN_ACCOUNT_ROLES_UPDATE",
                        JsonNodeFactory.instance.objectNode()
                                .put("accountId", 1)
                                .set("roles", JsonNodeFactory.instance.arrayNode().add("HR"))
                ),
                principal(Role.ADMIN)
        );

        assertEquals("INVALID_REQUEST", response.error().code());
    }

    private static AuthorizationRouter createRouter(FakeRepository repository) {
        AuthorizationRouter router = new AuthorizationRouter();
        new AdministratorRequestHandler(
                new AccountManagementService(repository, new PasswordHasher())
        ).register(router);
        return router;
    }

    private static RequestEnvelope request(String type, JsonNode payload) {
        return new RequestEnvelope(1, UUID.randomUUID().toString(), type, "session", payload);
    }

    private static SessionPrincipal principal(Role role) {
        return new SessionPrincipal(1, "admin", "Admin", Set.of(role), Instant.now().plusSeconds(60));
    }

    private static final class FakeRepository implements AccountManagementRepository {
        private String passwordHash;
        private long actorAccountId;

        @Override
        public List<ManagedAccountRecord> listAccounts() {
            return List.of();
        }

        @Override
        public ManagedAccountRecord createAccount(
                String loginName,
                String passwordHash,
                String displayName,
                Set<Role> roles,
                long actorAccountId
        ) {
            this.passwordHash = passwordHash;
            this.actorAccountId = actorAccountId;
            return new ManagedAccountRecord(2, loginName, displayName, AccountStatus.ACTIVE, roles, null);
        }

        @Override
        public ManagedAccountRecord updateAccountStatus(long accountId, AccountStatus status, long actorAccountId) {
            return new ManagedAccountRecord(accountId, "admin", "Admin", status, Set.of(Role.ADMIN), null);
        }

        @Override
        public ManagedAccountRecord updateAccountRoles(long accountId, Set<Role> roles, long actorAccountId) {
            return new ManagedAccountRecord(accountId, "admin", "Admin", AccountStatus.ACTIVE, roles, null);
        }
    }
}
