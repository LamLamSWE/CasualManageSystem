# Casual Manage System

Client–Server desktop application for casual staff management. The initial codebase is a Maven multi-module Java project:

- `shared`: TCP message DTOs, JSON serialization, and length-prefixed framing.
- `server`: concurrent TCP server and JDBC connection configuration.
- `client`: TCP client, connection-test window, HR employee-management UI, and Admin account-management UI.

## Requirements

- Java 21 or newer. The project currently targets Java 21; this is an implementation assumption pending confirmation of the course/runtime requirement.
- Maven 3.9 or newer.
- XAMPP MariaDB 10.11 on `127.0.0.1:3307` for the local demo database. phpMyAdmin is used as the browser-based administration/import interface.

## Build and test

From the project root:

```powershell
mvn clean test
mvn install
```

## Run the TCP demo

Start the Server:

```powershell
mvn -pl server exec:java '-Dexec.mainClass=com.casualmanage.server.ServerMain'
```

Start the Swing Client in another terminal:

```powershell
mvn -pl client exec:java '-Dexec.mainClass=com.casualmanage.client.ConnectionTestApp'
```

Defaults bind only to `127.0.0.1:5050`. Override Server settings with `SERVER_HOST`, `SERVER_PORT`, `SERVER_MAX_CLIENTS`, `SERVER_QUEUE_CAPACITY`, and `SERVER_SESSION_IDLE_MINUTES`; until TLS exists, startup rejects non-loopback bind addresses. Client defaults are editable in the test window.

The Server supports `PING`, MariaDB-backed `LOGIN`/`LOGOUT` when configured, in-memory sessions, HR employee/catalog TCP handlers, Admin account-management handlers, audit query handlers, and a fail-closed role authorization router. Login is temporarily blocked for 10 minutes after 5 failed attempts for the same normalized login name within 10 minutes; this counter is in memory and resets when the Server restarts. Client connect/read, Server idle socket, JDBC connect/query, and a bounded 30-second request-handler deadline are implemented. If a handler times out, Server closes the socket without a response because the operation's outcome may be unknown. The HR client supports employee search/create/update, catalog create/edit/deactivation, linking an existing CASUAL account, and viewing that HR account's own HR audit events. The Admin client supports account provisioning, status/role changes, and viewing all audit events. Audit writes are transactionally paired with successful mutations; retention remains TBD and no automatic purge exists. Do not expose this demo over LAN; TLS is not implemented.

Phase 2 code-level tests cover TCP framing, request/response correlation, concurrent Clients, authentication/authorization infrastructure, and sessions. The schema import and JDBC/schema checks have succeeded locally; Phase 2 acceptance is still deferred and requires bootstrapping an initial Admin and verifying MariaDB-backed login plus Client–Server flow. Do not re-import the schema into the existing database.

Run the HR desktop client after V001 and V002 are applied and the Server is running:

```powershell
mvn -pl client exec:java '-Dexec.mainClass=com.casualmanage.client.HumanResourcesApp'
```

Run the Admin desktop client after bootstrapping the first administrator and starting the Server:

```powershell
mvn -pl client exec:java '-Dexec.mainClass=com.casualmanage.client.AdministratorApp'
```

The Admin UI can create accounts with assigned roles, enable/disable accounts, and update roles. The HR UI can link an existing account to an employee only if it already has the `CASUAL` role. Do not create real accounts unless you intend to use them; the bootstrap command creates the initial administrator only when explicitly run.

## Database design and initial setup

The user approved the schema for a fresh local demo database named `casual_manage_system`; it has already been imported and its JDBC/schema checks succeeded. See [DATABASE_SCHEMA.md](./DATABASE_SCHEMA.md) and [ERD.md](./ERD.md) for scope and remaining TBDs. The import instructions below are for a fresh setup only; do not repeat them on the existing database.

- Fresh database: run `schema.sql` once, only when `casual_manage_system` does not already contain tables/data. It creates the database and schema.
- Existing database created from V001: back up first, then apply V002 exactly once. An existing V001/V002 database can apply V003 once with the helper below. Do not run `schema.sql` on an existing database.
- Run `sample_data.sql` only in this dedicated demo/test database; it inserts clearly labelled fictional employee/catalog values, not an account.
- Configure `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` only in the Server's local environment. Never place secrets in the Client or repository.

### First-time setup on Windows

Do these steps in order. The SQL import creates the database; the PowerShell helper only tests the connection.

1. Open **XAMPP Control Panel** and click **Start** for both **Apache** and **MySQL**. In this XAMPP installation, the MySQL service is MariaDB and listens on port `3307`.
2. Open `http://localhost/phpmyadmin` in a browser. In phpMyAdmin, check that its connected server is the XAMPP database service on port `3307`.
3. In File Explorer, locate this SQL file:
   `D:\DOCUMENT\PROJECTS\CasualManageSystem\server\src\main\resources\db\schema.sql`
4. In phpMyAdmin, do not select a database. Open the **Import** tab, click **Choose file**, select `schema.sql`, scroll down, and click **Import** (or **Go**, depending on phpMyAdmin version). The script creates `casual_manage_system` and its tables.
5. After phpMyAdmin reports success, confirm `casual_manage_system` appears in the left sidebar and contains tables such as `employee`, `department`, and `user_account`.

Only import into a new/empty demo database. Do not import `schema.sql` again if `casual_manage_system` already contains application tables or data.

### Test JDBC from the Server

Open the project folder `D:\DOCUMENT\PROJECTS\CasualManageSystem` in VS Code. Choose **Terminal → New Terminal** and run:

```powershell
cd "D:\DOCUMENT\PROJECTS\CasualManageSystem"
.\scripts\run-mariadb.ps1
```

Enter the MariaDB username and password when prompted; the password is hidden while typing. If you have not set a password for XAMPP's local `root` account, enter `root` as the username and press Enter at the password prompt without typing anything. Empty passwords are accepted only for loopback database URLs. The helper builds/installs the Server's Maven dependencies, then connects to `jdbc:mariadb://127.0.0.1:3307/casual_manage_system` and checks the tables, keys, and roles. It does not create or modify the database.

For the current imported database, V003 has already been applied and the JDBC/schema check passed. On another existing V001/V002 database, apply the additive V003 audit table once (it does not add any account or application records), then verify the schema. The helper is idempotent and reports if the table already exists:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File ".\scripts\run-mariadb.ps1" -ApplyAuditMigration
```

If PowerShell says script execution is disabled for a normal check, run the same command without `-ApplyAuditMigration`:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File ".\scripts\run-mariadb.ps1"
```

Only after the JDBC/schema check succeeds, the Server can be started with `.\scripts\run-mariadb.ps1 -StartServer`. In a second terminal, start `ConnectionTestApp` and click **Test TCP** to check Client–Server connectivity.

## Initialize the first administrator

1. Complete one of the approved database setup paths above.
2. Set `BOOTSTRAP_ADMIN_USERNAME`, `BOOTSTRAP_ADMIN_NAME`, and `BOOTSTRAP_ADMIN_PASSWORD` in the local Server shell, then run:

   ```powershell
   mvn -pl server exec:java '-Dexec.mainClass=com.casualmanage.server.auth.BootstrapAdminMain'
   ```

The bootstrap command creates one initial ADMIN account only if no ADMIN role assignment exists. It does not create a default username or password. Clear the bootstrap environment variables after use. After starting the Server, use `AdministratorApp` to create and manage other accounts; do not insert application accounts directly with SQL.

If `DB_URL`, `DB_USERNAME`, or `DB_PASSWORD` is missing, the Server still starts for local `PING`, but reports `AUTH_SERVICE_UNAVAILABLE` for login. Session state is memory-only and is lost on restart. The current provisional default idle timeout is 30 minutes (`SERVER_SESSION_IDLE_MINUTES`); a new login for an account revokes its previous session. These defaults await confirmation.

Login passwords use BCrypt cost 12 and are limited to 72 UTF-8 bytes to avoid BCrypt truncation. Login failure limits are a temporary in-memory implementation; keep this demo loopback-only.
