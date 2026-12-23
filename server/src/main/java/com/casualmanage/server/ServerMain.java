package com.casualmanage.server;

import com.casualmanage.server.audit.AuditRequestHandler;
import com.casualmanage.server.audit.AuditService;
import com.casualmanage.server.audit.JdbcAuditRepository;
import com.casualmanage.server.auth.AuthenticationService;
import com.casualmanage.server.auth.AccountManagementService;
import com.casualmanage.server.auth.AdministratorRequestHandler;
import com.casualmanage.server.auth.AuthorizationRouter;
import com.casualmanage.server.auth.JdbcAccountRepository;
import com.casualmanage.server.auth.JdbcAccountManagementRepository;
import com.casualmanage.server.auth.PasswordHasher;
import com.casualmanage.server.auth.ServerRequestDispatcher;
import com.casualmanage.server.auth.SessionRegistry;
import com.casualmanage.server.database.MariaDbConnectionFactory;
import com.casualmanage.server.hr.HumanResourcesRequestHandler;
import com.casualmanage.server.hr.HumanResourcesService;
import com.casualmanage.server.hr.JdbcHumanResourcesRepository;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.CountDownLatch;
import java.util.logging.Logger;

public final class ServerMain {
    private static final Logger LOGGER = Logger.getLogger(ServerMain.class.getName());

    private ServerMain() {
    }

    public static void main(String[] args) throws IOException, InterruptedException {
        ServerConfig config = ServerConfig.fromEnvironment();
        SessionRegistry sessionRegistry = new SessionRegistry(Duration.ofMinutes(config.sessionIdleMinutes()));
        AuthenticationService authenticationService = null;
        MariaDbConnectionFactory connectionFactory = null;
        if (MariaDbConnectionFactory.isConfigured()) {
            connectionFactory = MariaDbConnectionFactory.fromEnvironment();
            authenticationService = new AuthenticationService(
                    new JdbcAccountRepository(connectionFactory),
                    new PasswordHasher(),
                    sessionRegistry
            );
            LOGGER.info("MariaDB-backed authentication is configured.");
        } else {
            LOGGER.warning("DB_URL/DB_USERNAME/DB_PASSWORD are missing; MariaDB-backed login is disabled.");
        }

        AuthorizationRouter authorizationRouter = new AuthorizationRouter();
        if (connectionFactory != null) {
            new AuditRequestHandler(new AuditService(new JdbcAuditRepository(connectionFactory)))
                    .register(authorizationRouter);
            new AdministratorRequestHandler(
                    new AccountManagementService(
                            new JdbcAccountManagementRepository(connectionFactory),
                            new PasswordHasher()
                    )
            ).register(authorizationRouter);
            new HumanResourcesRequestHandler(
                    new HumanResourcesService(new JdbcHumanResourcesRepository(connectionFactory))
            ).register(authorizationRouter);
        }
        TcpServer server = new TcpServer(
                config.host(),
                config.port(),
                config.maxClients(),
                config.queuedConnections(),
                new ServerRequestDispatcher(
                        authenticationService,
                        sessionRegistry,
                        authorizationRouter,
                        () -> Instant.now().truncatedTo(ChronoUnit.MILLIS)
                )
        );

        CountDownLatch stopped = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.close();
            stopped.countDown();
        }, "server-shutdown"));

        server.start();
        LOGGER.info(() -> "TCP server listening on " + config.host() + ":" + server.getPort());
        LOGGER.info("PING, LOGIN/LOGOUT (when database credentials are configured), and authorization infrastructure are enabled.");
        stopped.await();
    }
}
