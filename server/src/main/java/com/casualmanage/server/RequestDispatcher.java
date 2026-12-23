package com.casualmanage.server;

import com.casualmanage.shared.protocol.RequestEnvelope;
import com.casualmanage.shared.protocol.ResponseEnvelope;

@FunctionalInterface
public interface RequestDispatcher {
    ResponseEnvelope dispatch(RequestEnvelope request) throws Exception;
}
