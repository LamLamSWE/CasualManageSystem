package com.casualmanage.server.auth;

import com.casualmanage.shared.protocol.RequestEnvelope;
import com.casualmanage.shared.protocol.ResponseEnvelope;

@FunctionalInterface
public interface AuthenticatedHandler {
    ResponseEnvelope handle(RequestEnvelope request, SessionPrincipal principal) throws Exception;
}
