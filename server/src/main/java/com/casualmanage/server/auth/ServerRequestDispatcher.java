package com.casualmanage.server.auth;

import com.casualmanage.shared.protocol.ProtocolMessages;
import com.casualmanage.shared.protocol.RequestEnvelope;
import com.casualmanage.shared.protocol.ResponseEnvelope;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

import java.sql.SQLException;
import java.time.Clock;
import java.util.Objects;
import java.util.logging.Logger;

public final class ServerRequestDispatcher implements com.casualmanage.server.RequestDispatcher {
    private static final Logger LOGGER = Logger.getLogger(ServerRequestDispatcher.class.getName());

    private final AuthenticationService authenticationService;
    private final SessionRegistry sessionRegistry;
    private final AuthorizationRouter authorizationRouter;
    private final java.util.function.Supplier<java.time.Instant> timestampSupplier;

    public ServerRequestDispatcher(
            AuthenticationService authenticationService,
            SessionRegistry sessionRegistry,
            AuthorizationRouter authorizationRouter
    ) {
        this(authenticationService, sessionRegistry, authorizationRouter, Clock.systemUTC()::instant);
    }

    public ServerRequestDispatcher(
            AuthenticationService authenticationService,
            SessionRegistry sessionRegistry,
            AuthorizationRouter authorizationRouter,
            java.util.function.Supplier<java.time.Instant> timestampSupplier
    ) {
        if (sessionRegistry == null || authorizationRouter == null) {
            throw new IllegalArgumentException("Session registry and authorization router are required");
        }
        Objects.requireNonNull(timestampSupplier, "timestampSupplier");
        this.authenticationService = authenticationService;
        this.sessionRegistry = sessionRegistry;
        this.authorizationRouter = authorizationRouter;
        this.timestampSupplier = timestampSupplier;
    }

    @Override
    public ResponseEnvelope dispatch(RequestEnvelope request) throws Exception {
        if (ProtocolMessages.PING.equals(request.type())) {
            return ResponseEnvelope.success(
                    request.requestId(),
                    JsonNodeFactory.instance.objectNode().put("serverTime", timestampSupplier.get().toString())
            );
        }
        if (ProtocolMessages.LOGIN.equals(request.type())) {
            return login(request);
        }
        if (ProtocolMessages.LOGOUT.equals(request.type())) {
            sessionRegistry.revoke(request.sessionToken());
            return ResponseEnvelope.success(
                    request.requestId(),
                    JsonNodeFactory.instance.objectNode().put("loggedOut", true)
            );
        }

        SessionPrincipal principal = sessionRegistry.authenticate(request.sessionToken()).orElse(null);
        if (principal == null) {
            return ResponseEnvelope.error(
                    request.requestId(),
                    "AUTH_REQUIRED",
                    "A valid session is required.",
                    false
            );
        }
        return authorizationRouter.dispatch(request, principal);
    }

    private ResponseEnvelope login(RequestEnvelope request) throws Exception {
        if (authenticationService == null) {
            return ResponseEnvelope.error(
                    request.requestId(),
                    "AUTH_SERVICE_UNAVAILABLE",
                    "Authentication is not configured on this server.",
                    false
            );
        }
        JsonNode payload = request.payload();
        if (payload.size() != 2 || !payload.has("loginName") || !payload.has("password")) {
            return ResponseEnvelope.error(
                    request.requestId(),
                    "INVALID_REQUEST",
                    "LOGIN accepts only loginName and password.",
                    false
            );
        }
        JsonNode loginNameNode = payload.get("loginName");
        JsonNode passwordNode = payload.get("password");
        if (loginNameNode == null || !loginNameNode.isTextual()
                || passwordNode == null || !passwordNode.isTextual()) {
            return ResponseEnvelope.error(
                    request.requestId(),
                    "INVALID_REQUEST",
                    "loginName and password are required.",
                    false
            );
        }

        char[] password = passwordNode.textValue().toCharArray();
        try {
            return authenticationService.authenticate(loginNameNode.textValue(), password)
                    .map(credentials -> {
                        var roles = JsonNodeFactory.instance.arrayNode();
                        credentials.principal().roles().stream()
                                .map(Enum::name)
                                .sorted()
                                .forEach(roles::add);
                        var result = JsonNodeFactory.instance.objectNode()
                                .put("sessionToken", credentials.token())
                                .put("displayName", credentials.principal().displayName())
                                .set("roles", roles);
                        return ResponseEnvelope.success(request.requestId(), result);
                    })
                    .orElseGet(() -> ResponseEnvelope.error(
                            request.requestId(),
                            "AUTH_FAILED",
                            "Login name or password is incorrect.",
                            false
                    ));
        } catch (LoginRateLimitException exception) {
            return ResponseEnvelope.error(
                    request.requestId(),
                    "LOGIN_RATE_LIMITED",
                    "Too many failed login attempts. Try again later.",
                    true,
                    exception.retryAfterSeconds()
            );
        } catch (SQLException exception) {
            LOGGER.warning("Authentication repository unavailable ("
                    + exception.getClass().getSimpleName() + ").");
            return ResponseEnvelope.error(
                    request.requestId(),
                    "SERVER_UNAVAILABLE",
                    "Authentication service is temporarily unavailable.",
                    true
            );
        } finally {
            java.util.Arrays.fill(password, '\0');
        }
    }
}
