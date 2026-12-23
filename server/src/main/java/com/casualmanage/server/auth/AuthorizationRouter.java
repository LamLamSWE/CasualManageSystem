package com.casualmanage.server.auth;

import com.casualmanage.shared.protocol.RequestEnvelope;
import com.casualmanage.shared.protocol.ResponseEnvelope;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class AuthorizationRouter {
    private final Map<String, Route> routes = new ConcurrentHashMap<>();

    public void register(String requestType, Set<Role> allowedRoles, AuthenticatedHandler handler) {
        if (requestType == null || requestType.isBlank()) {
            throw new IllegalArgumentException("requestType must not be blank");
        }
        if (allowedRoles == null || allowedRoles.isEmpty()) {
            throw new IllegalArgumentException("allowedRoles must not be empty");
        }
        if (handler == null) {
            throw new IllegalArgumentException("handler must not be null");
        }
        Route previous = routes.putIfAbsent(requestType, new Route(Set.copyOf(allowedRoles), handler));
        if (previous != null) {
            throw new IllegalStateException("A handler is already registered for " + requestType);
        }
    }

    public ResponseEnvelope dispatch(RequestEnvelope request, SessionPrincipal principal) throws Exception {
        if (principal == null) {
            throw new IllegalArgumentException("principal must not be null");
        }
        Route route = routes.get(request.type());
        if (route == null) {
            return ResponseEnvelope.error(
                    request.requestId(),
                    "NOT_IMPLEMENTED",
                    "This request type is not available in the current milestone.",
                    false
            );
        }
        if (route.allowedRoles().stream().noneMatch(principal.roles()::contains)) {
            return ResponseEnvelope.error(
                    request.requestId(),
                    "FORBIDDEN",
                    "The account does not have permission to perform this operation.",
                    false
            );
        }
        return route.handler().handle(request, principal);
    }

    private record Route(Set<Role> allowedRoles, AuthenticatedHandler handler) {
    }
}
