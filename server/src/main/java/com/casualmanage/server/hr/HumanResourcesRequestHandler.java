package com.casualmanage.server.hr;

import com.casualmanage.server.auth.AuthenticatedHandler;
import com.casualmanage.server.auth.AuthorizationRouter;
import com.casualmanage.server.auth.Role;
import com.casualmanage.shared.protocol.RequestEnvelope;
import com.casualmanage.shared.protocol.ResponseEnvelope;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.sql.SQLException;
import java.util.Set;
import java.util.logging.Logger;

public final class HumanResourcesRequestHandler {
    private static final Logger LOGGER = Logger.getLogger(HumanResourcesRequestHandler.class.getName());
    private static final Set<String> EMPLOYEE_FIELDS =
            Set.of("employeeId", "employeeCode", "fullName", "departmentId", "positionId", "status");
    private static final Set<String> CATALOG_FIELDS = Set.of("id", "name", "status");

    private final HumanResourcesService service;

    public HumanResourcesRequestHandler(HumanResourcesService service) {
        if (service == null) {
            throw new IllegalArgumentException("service must not be null");
        }
        this.service = service;
    }

    public void register(AuthorizationRouter router) {
        if (router == null) {
            throw new IllegalArgumentException("router must not be null");
        }
        Set<Role> hrOnly = Set.of(Role.HR);
        router.register("HR_EMPLOYEE_SEARCH", hrOnly, this::searchEmployees);
        router.register("HR_EMPLOYEE_GET", hrOnly, this::getEmployee);
        router.register("HR_EMPLOYEE_CREATE", hrOnly, this::createEmployee);
        router.register("HR_EMPLOYEE_UPDATE", hrOnly, this::updateEmployee);
        router.register("HR_CASUAL_ACCOUNT_LINK", hrOnly, this::linkCasualAccount);
        router.register("HR_DEPARTMENTS_LIST", hrOnly, (request, principal) -> listDepartments(request));
        router.register("HR_DEPARTMENT_SAVE", hrOnly, this::saveDepartment);
        router.register("HR_POSITIONS_LIST", hrOnly, (request, principal) -> listPositions(request));
        router.register("HR_POSITION_SAVE", hrOnly, this::savePosition);
    }

    private ResponseEnvelope searchEmployees(RequestEnvelope request, com.casualmanage.server.auth.SessionPrincipal principal)
            throws SQLException {
        JsonNode payload = request.payload();
        Set<String> allowed = Set.of("query", "status", "departmentId", "positionId", "offset", "limit");
        if (!hasOnlyFields(payload, allowed)) {
            return invalid(request, "Search contains unsupported fields.");
        }
        try {
            var employees = service.searchEmployees(
                    optionalText(payload, "query"),
                    optionalStatus(payload, "status"),
                    optionalLong(payload, "departmentId"),
                    optionalLong(payload, "positionId"),
                    optionalInt(payload, "offset", 0),
                    optionalInt(payload, "limit", 0)
            );
            ArrayNode results = JsonNodeFactory.instance.arrayNode();
            employees.forEach(employee -> results.add(employeeJson(employee)));
            return ResponseEnvelope.success(
                    request.requestId(),
                    JsonNodeFactory.instance.objectNode()
                            .set("employees", results)
            );
        } catch (IllegalArgumentException exception) {
            return invalid(request, exception.getMessage());
        } catch (SQLException exception) {
            return databaseFailure(request, exception);
        }
    }

    private ResponseEnvelope getEmployee(RequestEnvelope request, com.casualmanage.server.auth.SessionPrincipal principal)
            throws SQLException {
        JsonNode payload = request.payload();
        if (!hasOnlyFields(payload, Set.of("employeeId"))) {
            return invalid(request, "Employee lookup contains unsupported fields.");
        }
        try {
            long employeeId = requiredLong(payload, "employeeId");
            return service.findEmployee(employeeId)
                    .map(employee -> ResponseEnvelope.success(request.requestId(), employeeJson(employee)))
                    .orElseGet(() -> notFound(request, "Employee does not exist."));
        } catch (IllegalArgumentException exception) {
            return invalid(request, exception.getMessage());
        } catch (SQLException exception) {
            return databaseFailure(request, exception);
        }
    }

    private ResponseEnvelope createEmployee(RequestEnvelope request, com.casualmanage.server.auth.SessionPrincipal principal)
            throws SQLException {
        JsonNode payload = request.payload();
        if (!hasOnlyFields(payload, EMPLOYEE_FIELDS) || payload.has("employeeId")) {
            return invalid(request, "Employee create payload is invalid.");
        }
        return saveEmployee(request, payload, null, principal.accountId());
    }

    private ResponseEnvelope updateEmployee(RequestEnvelope request, com.casualmanage.server.auth.SessionPrincipal principal)
            throws SQLException {
        JsonNode payload = request.payload();
        if (!hasOnlyFields(payload, EMPLOYEE_FIELDS) || !payload.has("employeeId")) {
            return invalid(request, "Employee update payload is invalid.");
        }
        try {
            return saveEmployee(request, payload, requiredLong(payload, "employeeId"), principal.accountId());
        } catch (IllegalArgumentException exception) {
            return invalid(request, exception.getMessage());
        }
    }

    private ResponseEnvelope saveEmployee(
            RequestEnvelope request,
            JsonNode payload,
            Long employeeId,
            long actorAccountId
    ) {
        try {
            EmployeeRecord employee = service.saveEmployee(new EmployeeDraft(
                    employeeId,
                    requiredText(payload, "employeeCode"),
                    requiredText(payload, "fullName"),
                    requiredLong(payload, "departmentId"),
                    requiredLong(payload, "positionId"),
                    optionalStatus(payload, "status")
            ), actorAccountId);
            return ResponseEnvelope.success(request.requestId(), employeeJson(employee));
        } catch (IllegalArgumentException exception) {
            return invalid(request, exception.getMessage());
        } catch (SQLException exception) {
            return databaseFailure(request, exception);
        }
    }

    private ResponseEnvelope linkCasualAccount(
            RequestEnvelope request,
            com.casualmanage.server.auth.SessionPrincipal principal
    ) {
        JsonNode payload = request.payload();
        if (!hasOnlyFields(payload, Set.of("employeeId", "loginName"))) {
            return invalid(request, "Casual account link payload is invalid.");
        }
        try {
            String loginName = service.linkCasualAccount(
                    requiredLong(payload, "employeeId"),
                    requiredText(payload, "loginName"),
                    principal.accountId()
            );
            return ResponseEnvelope.success(
                    request.requestId(),
                    JsonNodeFactory.instance.objectNode()
                            .put("employeeId", requiredLong(payload, "employeeId"))
                            .put("loginName", loginName)
                            .put("linked", true)
            );
        } catch (IllegalArgumentException exception) {
            return invalid(request, exception.getMessage());
        } catch (SQLException exception) {
            return databaseFailure(request, exception);
        }
    }

    private ResponseEnvelope listDepartments(RequestEnvelope request) {
        if (!hasOnlyFields(request.payload(), Set.of())) {
            return invalid(request, "Department list does not accept fields.");
        }
        try {
            ArrayNode results = JsonNodeFactory.instance.arrayNode();
            service.listDepartments().forEach(department -> results.add(departmentJson(department)));
            return ResponseEnvelope.success(
                    request.requestId(),
                    JsonNodeFactory.instance.objectNode().set("departments", results)
            );
        } catch (SQLException exception) {
            return databaseFailure(request, exception);
        }
    }

    private ResponseEnvelope saveDepartment(RequestEnvelope request, com.casualmanage.server.auth.SessionPrincipal principal) {
        JsonNode payload = request.payload();
        if (!hasOnlyFields(payload, CATALOG_FIELDS)) {
            return invalid(request, "Department payload contains unsupported fields.");
        }
        try {
            return ResponseEnvelope.success(request.requestId(), departmentJson(service.saveDepartment(
                    optionalLong(payload, "id"),
                    requiredText(payload, "name"),
                    optionalStatus(payload, "status"),
                    principal.accountId()
            )));
        } catch (IllegalArgumentException exception) {
            return invalid(request, exception.getMessage());
        } catch (SQLException exception) {
            return databaseFailure(request, exception);
        }
    }

    private ResponseEnvelope listPositions(RequestEnvelope request) {
        if (!hasOnlyFields(request.payload(), Set.of())) {
            return invalid(request, "Position list does not accept fields.");
        }
        try {
            ArrayNode results = JsonNodeFactory.instance.arrayNode();
            service.listPositions().forEach(position -> results.add(positionJson(position)));
            return ResponseEnvelope.success(
                    request.requestId(),
                    JsonNodeFactory.instance.objectNode().set("positions", results)
            );
        } catch (SQLException exception) {
            return databaseFailure(request, exception);
        }
    }

    private ResponseEnvelope savePosition(RequestEnvelope request, com.casualmanage.server.auth.SessionPrincipal principal) {
        JsonNode payload = request.payload();
        if (!hasOnlyFields(payload, CATALOG_FIELDS)) {
            return invalid(request, "Position payload contains unsupported fields.");
        }
        try {
            return ResponseEnvelope.success(request.requestId(), positionJson(service.savePosition(
                    optionalLong(payload, "id"),
                    requiredText(payload, "name"),
                    optionalStatus(payload, "status"),
                    principal.accountId()
            )));
        } catch (IllegalArgumentException exception) {
            return invalid(request, exception.getMessage());
        } catch (SQLException exception) {
            return databaseFailure(request, exception);
        }
    }

    private static boolean hasOnlyFields(JsonNode payload, Set<String> allowed) {
        if (payload == null || !payload.isObject()) {
            return false;
        }
        var names = payload.fieldNames();
        while (names.hasNext()) {
            if (!allowed.contains(names.next())) {
                return false;
            }
        }
        return true;
    }

    private static String optionalText(JsonNode payload, String field) {
        JsonNode value = payload.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isTextual()) {
            throw new IllegalArgumentException(field + " must be text");
        }
        return value.textValue();
    }

    private static String requiredText(JsonNode payload, String field) {
        String value = optionalText(payload, field);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }

    private static Long optionalLong(JsonNode payload, String field) {
        JsonNode value = payload.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isIntegralNumber() || !value.canConvertToLong()) {
            throw new IllegalArgumentException(field + " must be an integer");
        }
        return value.longValue();
    }

    private static long requiredLong(JsonNode payload, String field) {
        Long value = optionalLong(payload, field);
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }

    private static int optionalInt(JsonNode payload, String field, int defaultValue) {
        Long value = optionalLong(payload, field);
        if (value == null) {
            return defaultValue;
        }
        if (value > Integer.MAX_VALUE || value < Integer.MIN_VALUE) {
            throw new IllegalArgumentException(field + " is out of range");
        }
        return value.intValue();
    }

    private static EmployeeStatus optionalStatus(JsonNode payload, String field) {
        String value = optionalText(payload, field);
        if (value == null) {
            return null;
        }
        try {
            return EmployeeStatus.valueOf(value);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(field + " must be ACTIVE or INACTIVE");
        }
    }

    private static ObjectNode employeeJson(EmployeeRecord employee) {
        return JsonNodeFactory.instance.objectNode()
                .put("employeeId", employee.employeeId())
                .put("employeeCode", employee.employeeCode())
                .put("fullName", employee.fullName())
                .put("departmentId", employee.departmentId())
                .put("departmentName", employee.departmentName())
                .put("positionId", employee.positionId())
                .put("positionName", employee.positionName())
                .put("status", employee.status().name());
    }

    private static ObjectNode departmentJson(DepartmentRecord department) {
        return JsonNodeFactory.instance.objectNode()
                .put("id", department.departmentId())
                .put("name", department.name())
                .put("status", department.status().name());
    }

    private static ObjectNode positionJson(PositionRecord position) {
        return JsonNodeFactory.instance.objectNode()
                .put("id", position.positionId())
                .put("name", position.name())
                .put("status", position.status().name());
    }

    private static ResponseEnvelope invalid(RequestEnvelope request, String message) {
        return ResponseEnvelope.error(request.requestId(), "INVALID_REQUEST", message, false);
    }

    private static ResponseEnvelope notFound(RequestEnvelope request, String message) {
        return ResponseEnvelope.error(request.requestId(), "NOT_FOUND", message, false);
    }

    private static ResponseEnvelope databaseFailure(RequestEnvelope request, SQLException exception) {
        String state = exception.getSQLState();
        if (state != null && state.startsWith("23")) {
            return ResponseEnvelope.error(
                    request.requestId(),
                    "CONFLICT",
                    "A value conflicts with an existing record or relationship.",
                    false
            );
        }
        if ("02000".equals(state)) {
            return notFound(request, "The referenced record does not exist.");
        }
        if ("45000".equals(state)) {
            return invalid(request, "Inactive departments or positions cannot be assigned.");
        }
        if ("45001".equals(state)) {
            return invalid(request, "The selected account must have the CASUAL role.");
        }
        LOGGER.warning("Human resources repository unavailable (" + exception.getClass().getSimpleName() + ").");
        return ResponseEnvelope.error(
                request.requestId(),
                "SERVER_UNAVAILABLE",
                "The HR service is temporarily unavailable.",
                true
        );
    }
}
