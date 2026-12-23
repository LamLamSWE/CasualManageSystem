package com.casualmanage.server.auth;

import com.casualmanage.shared.protocol.RequestEnvelope;
import com.casualmanage.shared.protocol.ResponseEnvelope;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.sql.SQLException;
import java.util.EnumSet;
import java.util.Set;
import java.util.logging.Logger;

public final class AdministratorRequestHandler {
    private static final Logger LOGGER = Logger.getLogger(AdministratorRequestHandler.class.getName());
    private final AccountManagementService service;

    public AdministratorRequestHandler(AccountManagementService service) {
        if (service == null) {
            throw new IllegalArgumentException("service must not be null");
        }
        this.service = service;
    }

    public void register(AuthorizationRouter router) {
        if (router == null) {
            throw new IllegalArgumentException("router must not be null");
        }
        Set<Role> adminOnly = Set.of(Role.ADMIN);
        router.register("ADMIN_ACCOUNTS_LIST", adminOnly, this::listAccounts);
        router.register("ADMIN_ACCOUNT_CREATE", adminOnly, this::createAccount);
        router.register("ADMIN_ACCOUNT_STATUS_UPDATE", adminOnly, this::updateAccountStatus);
        router.register("ADMIN_ACCOUNT_ROLES_UPDATE", adminOnly, this::updateAccountRoles);
    }

    private ResponseEnvelope listAccounts(RequestEnvelope request, SessionPrincipal principal) {
        if (!hasOnlyFields(request.payload(), Set.of())) {
            return invalid(request, "Account list does not accept fields.");
        }
        try {
            ArrayNode accounts = JsonNodeFactory.instance.arrayNode();
            service.listAccounts().forEach(account -> accounts.add(accountJson(account)));
            return ResponseEnvelope.success(
                    request.requestId(),
                    JsonNodeFactory.instance.objectNode().set("accounts", accounts)
            );
        } catch (SQLException exception) {
            return databaseFailure(request, exception);
        }
    }

    private ResponseEnvelope createAccount(RequestEnvelope request, SessionPrincipal principal) {
        JsonNode payload = request.payload();
        if (!hasOnlyFields(payload, Set.of("loginName", "displayName", "password", "roles"))) {
            return invalid(request, "Account create payload is invalid.");
        }
        String passwordText;
        try {
            passwordText = requiredText(payload, "password");
        } catch (IllegalArgumentException exception) {
            return invalid(request, exception.getMessage());
        }
        char[] password = passwordText.toCharArray();
        if (payload instanceof ObjectNode objectPayload) {
            objectPayload.remove("password");
        }
        try {
            ManagedAccountRecord account = service.createAccount(
                    requiredText(payload, "loginName"),
                    requiredText(payload, "displayName"),
                    password,
                    requiredRoles(payload, "roles"),
                    principal.accountId()
            );
            return ResponseEnvelope.success(request.requestId(), accountJson(account));
        } catch (IllegalArgumentException exception) {
            return invalid(request, exception.getMessage());
        } catch (SQLException exception) {
            return databaseFailure(request, exception);
        } finally {
            java.util.Arrays.fill(password, '\0');
        }
    }

    private ResponseEnvelope updateAccountStatus(RequestEnvelope request, SessionPrincipal principal) {
        JsonNode payload = request.payload();
        if (!hasOnlyFields(payload, Set.of("accountId", "status"))) {
            return invalid(request, "Account status payload is invalid.");
        }
        try {
            long accountId = requiredLong(payload, "accountId");
            AccountStatus status = requiredAccountStatus(payload, "status");
            if (accountId == principal.accountId() && status == AccountStatus.DISABLED) {
                return invalid(request, "You cannot disable your own account.");
            }
            return ResponseEnvelope.success(
                    request.requestId(),
                    accountJson(service.updateAccountStatus(accountId, status, principal.accountId()))
            );
        } catch (IllegalArgumentException exception) {
            return invalid(request, exception.getMessage());
        } catch (SQLException exception) {
            return databaseFailure(request, exception);
        }
    }

    private ResponseEnvelope updateAccountRoles(RequestEnvelope request, SessionPrincipal principal) {
        JsonNode payload = request.payload();
        if (!hasOnlyFields(payload, Set.of("accountId", "roles"))) {
            return invalid(request, "Account roles payload is invalid.");
        }
        try {
            long accountId = requiredLong(payload, "accountId");
            Set<Role> roles = requiredRoles(payload, "roles");
            if (accountId == principal.accountId() && !roles.contains(Role.ADMIN)) {
                return invalid(request, "You cannot remove your own ADMIN role.");
            }
            return ResponseEnvelope.success(
                    request.requestId(),
                    accountJson(service.updateAccountRoles(accountId, roles, principal.accountId()))
            );
        } catch (IllegalArgumentException exception) {
            return invalid(request, exception.getMessage());
        } catch (SQLException exception) {
            return databaseFailure(request, exception);
        }
    }

    private static Set<Role> requiredRoles(JsonNode payload, String field) {
        JsonNode values = payload.get(field);
        if (values == null || !values.isArray() || values.isEmpty()) {
            throw new IllegalArgumentException(field + " must contain at least one role");
        }
        EnumSet<Role> roles = EnumSet.noneOf(Role.class);
        for (JsonNode value : values) {
            if (!value.isTextual()) {
                throw new IllegalArgumentException(field + " entries must be role names");
            }
            Role role;
            try {
                role = Role.valueOf(value.textValue());
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException("Unsupported role in " + field);
            }
            if (!roles.add(role)) {
                throw new IllegalArgumentException(field + " must not contain duplicate roles");
            }
        }
        return Set.copyOf(roles);
    }

    private static AccountStatus requiredAccountStatus(JsonNode payload, String field) {
        String value = requiredText(payload, field);
        try {
            return AccountStatus.valueOf(value);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(field + " must be ACTIVE or DISABLED");
        }
    }

    private static String requiredText(JsonNode payload, String field) {
        JsonNode value = payload.get(field);
        if (value == null || !value.isTextual() || value.textValue().isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value.textValue();
    }

    private static long requiredLong(JsonNode payload, String field) {
        JsonNode value = payload.get(field);
        if (value == null || !value.isIntegralNumber() || !value.canConvertToLong() || value.longValue() < 1) {
            throw new IllegalArgumentException(field + " must be a positive integer");
        }
        return value.longValue();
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

    private static ObjectNode accountJson(ManagedAccountRecord account) {
        ArrayNode roles = JsonNodeFactory.instance.arrayNode();
        account.roles().stream().map(Enum::name).sorted().forEach(roles::add);
        ObjectNode json = JsonNodeFactory.instance.objectNode()
                .put("accountId", account.accountId())
                .put("loginName", account.loginName())
                .put("displayName", account.displayName())
                .put("status", account.status().name())
                .set("roles", roles);
        if (account.employeeId() == null) {
            json.putNull("employeeId");
        } else {
            json.put("employeeId", account.employeeId());
        }
        return json;
    }

    private static ResponseEnvelope invalid(RequestEnvelope request, String message) {
        return ResponseEnvelope.error(request.requestId(), "INVALID_REQUEST", message, false);
    }

    private static ResponseEnvelope databaseFailure(RequestEnvelope request, SQLException exception) {
        String state = exception.getSQLState();
        if (state != null && state.startsWith("23")) {
            return ResponseEnvelope.error(
                    request.requestId(),
                    "CONFLICT",
                    "A value conflicts with an existing account or relationship.",
                    false
            );
        }
        if ("02000".equals(state)) {
            return ResponseEnvelope.error(request.requestId(), "NOT_FOUND", "The account or role does not exist.", false);
        }
        if ("45000".equals(state)) {
            return ResponseEnvelope.error(request.requestId(), "BUSINESS_RULE_VIOLATION", exception.getMessage(), false);
        }
        LOGGER.warning("Account management repository unavailable (" + exception.getClass().getSimpleName() + ").");
        return ResponseEnvelope.error(
                request.requestId(),
                "SERVER_UNAVAILABLE",
                "Account management is temporarily unavailable.",
                true
        );
    }
}
