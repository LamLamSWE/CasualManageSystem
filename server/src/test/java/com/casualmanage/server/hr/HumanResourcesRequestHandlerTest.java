package com.casualmanage.server.hr;

import com.casualmanage.server.auth.AuthorizationRouter;
import com.casualmanage.server.auth.Role;
import com.casualmanage.server.auth.SessionPrincipal;
import com.casualmanage.shared.protocol.RequestEnvelope;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HumanResourcesRequestHandlerTest {
    @Test
    void createsEmployeeWithNormalizedCodeAndDefaultActiveStatus() throws Exception {
        FakeRepository repository = new FakeRepository();
        AuthorizationRouter router = createRouter(repository);
        var payload = JsonNodeFactory.instance.objectNode()
                .put("employeeCode", " cs-001 ")
                .put("fullName", "Nguyen Van A")
                .put("departmentId", 4)
                .put("positionId", 8);

        var response = router.dispatch(
                request("HR_EMPLOYEE_CREATE", payload),
                principal(Role.HR)
        );

        assertEquals("OK", response.status().name());
        assertEquals("CS-001", response.payload().path("employeeCode").asText());
        assertEquals("ACTIVE", response.payload().path("status").asText());
        assertEquals("CS-001", repository.savedDraft.employeeCode());
        assertEquals(1, repository.actorAccountId);
    }

    @Test
    void rejectsUnsupportedFieldsAndNonHrRoles() throws Exception {
        AuthorizationRouter router = createRouter(new FakeRepository());
        var payload = JsonNodeFactory.instance.objectNode().put("unexpected", true);

        var invalid = router.dispatch(request("HR_EMPLOYEE_CREATE", payload), principal(Role.HR));
        var forbidden = router.dispatch(request("HR_EMPLOYEE_SEARCH",
                JsonNodeFactory.instance.objectNode()), principal(Role.CASUAL));

        assertEquals("INVALID_REQUEST", invalid.error().code());
        assertEquals("FORBIDDEN", forbidden.error().code());
    }

    @Test
    void linksOnlyExistingCasualAccountsForHr() throws Exception {
        FakeRepository repository = new FakeRepository();
        AuthorizationRouter router = createRouter(repository);
        var payload = JsonNodeFactory.instance.objectNode()
                .put("employeeId", 12)
                .put("loginName", " casual.user ");

        var linked = router.dispatch(request("HR_CASUAL_ACCOUNT_LINK", payload), principal(Role.HR));
        var forbidden = router.dispatch(
                request("HR_CASUAL_ACCOUNT_LINK", payload),
                principal(Role.ADMIN)
        );

        assertEquals("OK", linked.status().name());
        assertEquals("casual.user", linked.payload().path("loginName").asText());
        assertEquals("FORBIDDEN", forbidden.error().code());
        assertEquals("casual.user", repository.linkedLoginName);
        assertEquals(1, repository.actorAccountId);
    }

    private static AuthorizationRouter createRouter(FakeRepository repository) {
        AuthorizationRouter router = new AuthorizationRouter();
        new HumanResourcesRequestHandler(new HumanResourcesService(repository)).register(router);
        return router;
    }

    private static RequestEnvelope request(String type, com.fasterxml.jackson.databind.JsonNode payload) {
        return new RequestEnvelope(1, UUID.randomUUID().toString(), type, null, payload);
    }

    private static SessionPrincipal principal(Role role) {
        return new SessionPrincipal(1, "test", "Test User", Set.of(role), Instant.now().plusSeconds(60));
    }

    private static final class FakeRepository implements HumanResourcesRepository {
        private EmployeeDraft savedDraft;
        private String linkedLoginName;
        private long actorAccountId;

        @Override
        public List<EmployeeRecord> searchEmployees(
                String query, EmployeeStatus status, Long departmentId, Long positionId, int offset, int limit
        ) {
            return List.of();
        }

        @Override
        public Optional<EmployeeRecord> findEmployee(long employeeId) {
            return Optional.empty();
        }

        @Override
        public EmployeeRecord saveEmployee(EmployeeDraft draft, long actorAccountId) {
            savedDraft = draft;
            this.actorAccountId = actorAccountId;
            return new EmployeeRecord(
                    12,
                    draft.employeeCode(),
                    draft.fullName(),
                    draft.departmentId(),
                    "Front Office",
                    draft.positionId(),
                    "Service Staff",
                    draft.status()
            );
        }

        @Override
        public String linkCasualAccount(long employeeId, String loginName, long actorAccountId) {
            linkedLoginName = loginName;
            this.actorAccountId = actorAccountId;
            return loginName;
        }

        @Override
        public List<DepartmentRecord> listDepartments() {
            return List.of();
        }

        @Override
        public DepartmentRecord saveDepartment(
                Long departmentId,
                String name,
                EmployeeStatus status,
                long actorAccountId
        ) {
            return new DepartmentRecord(departmentId == null ? 1 : departmentId, name, status);
        }

        @Override
        public List<PositionRecord> listPositions() {
            return List.of();
        }

        @Override
        public PositionRecord savePosition(
                Long positionId,
                String name,
                EmployeeStatus status,
                long actorAccountId
        ) {
            return new PositionRecord(positionId == null ? 1 : positionId, name, status);
        }
    }
}
