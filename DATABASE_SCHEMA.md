# Database Schema — Casual Manage System

## Status and scope

**Review status: APPROVED by the user and imported into the local demo database `casual_manage_system`.** JDBC connectivity and identity/HR/audit table, key, and role checks succeeded against the XAMPP MariaDB service on `127.0.0.1:3307`, administered through phpMyAdmin. Application CRUD/link mutations have not been tested against live data. This schema covers only the identity/RBAC foundation and the first HR profile module. The `employee` table represents Casual profiles in this phase; there is no `employee_type` until other employee categories are confirmed. Shift, attendance, timesheet, payroll, and image storage remain excluded.

The project initially specified MySQL; the user's later explicit choice of XAMPP on port 3307 updates the local demo database target to MariaDB 10.11.20. phpMyAdmin is only the management UI. The SQL scripts and JDBC driver now target MariaDB.

The current source scripts are `server/src/main/resources/db/migration/V001__identity_and_rbac.sql` and `V002__human_resources.sql`. The consolidated fresh-install script is `server/src/main/resources/db/schema.sql`. The approved physical assumptions may be changed later only through review and a new versioned migration.

## Database platform and conventions

- MariaDB 10.11.x (supports the enforced `CHECK` constraints used here).
- InnoDB, `utf8mb4`, `utf8mb4_unicode_ci`.
- Primary keys are generated `BIGINT`; timestamps are `TIMESTAMP(3)` in the MariaDB session/server time zone.
- Status values are uppercase. Employee, department, and position records use `ACTIVE` / `INACTIVE`; accounts use `ACTIVE` / `DISABLED`.
- Names, lengths, normalized employee-code casing, unique catalog names, and pagination bounds are approved technical choices for this demo baseline; revisit them through a schema review and migration if requirements change.

## ERD — current implementation scope

```mermaid
erDiagram
    DEPARTMENT ||--o{ EMPLOYEE : classifies
    JOB_POSITION ||--o{ EMPLOYEE : classifies
    EMPLOYEE o|--o| USER_ACCOUNT : linked_to
    USER_ACCOUNT ||--o{ USER_ROLE : has
    APP_ROLE ||--o{ USER_ROLE : assigned
```

`USER_ACCOUNT.employee_id` is nullable and unique: an account may exist without a linked employee, and an employee may not yet have an account. HR may link an existing account with role `CASUAL`; Admin is responsible for provisioning accounts. The Server link handler validates the role and relationship in a transaction, because the foreign key cannot enforce role membership.

## Tables

### `department`

| Column | Type | Constraints / purpose |
|---|---|---|
| `department_id` | `BIGINT` | PK, auto-increment |
| `name` | `VARCHAR(100)` | Required, unique |
| `status` | `VARCHAR(16)` | Required, default `ACTIVE`, check `ACTIVE`/`INACTIVE` |
| `created_at`, `updated_at` | `TIMESTAMP(3)` | Creation and last-update time |

### `job_position`

| Column | Type | Constraints / purpose |
|---|---|---|
| `position_id` | `BIGINT` | PK, auto-increment |
| `name` | `VARCHAR(100)` | Required, unique |
| `status` | `VARCHAR(16)` | Required, default `ACTIVE`, check `ACTIVE`/`INACTIVE` |
| `created_at`, `updated_at` | `TIMESTAMP(3)` | Creation and last-update time |

### `employee`

| Column | Type | Constraints / purpose |
|---|---|---|
| `employee_id` | `BIGINT` | PK, auto-increment |
| `employee_code` | `VARCHAR(32)` | Required, unique |
| `full_name` | `VARCHAR(150)` | Required |
| `department_id` | `BIGINT` | Required FK to `department`, `ON DELETE RESTRICT` |
| `position_id` | `BIGINT` | Required FK to `job_position`, `ON DELETE RESTRICT` |
| `status` | `VARCHAR(16)` | Required, default `ACTIVE`, check `ACTIVE`/`INACTIVE` |
| `created_at`, `updated_at` | `TIMESTAMP(3)` | Creation and last-update time |

Indexes: unique `employee_code`; `full_name`; `(department_id, position_id, status)`.

### `user_account`

| Column | Type | Constraints / purpose |
|---|---|---|
| `account_id` | `BIGINT` | PK, auto-increment |
| `employee_id` | `BIGINT NULL` | Added in V002; unique nullable FK to `employee`, `ON DELETE RESTRICT` |
| `login_name` | `VARCHAR(100)` | Required, unique |
| `password_hash` | `VARCHAR(100)` | Required; BCrypt hash, never plaintext |
| `display_name` | `VARCHAR(150)` | Required |
| `status` | `VARCHAR(16)` | Required, default `ACTIVE`, check `ACTIVE`/`DISABLED` |
| `created_at`, `updated_at` | `TIMESTAMP(3)` | Creation and last-update time |

### `app_role` and `user_role`

`app_role` holds the six predefined role codes (`ADMIN`, `HR`, `HOD`, `SECURITY`, `CASUAL`, `ACCOUNTING`). `user_role` is the many-to-many association with composite PK `(account_id, role_id)`. Deleting an account cascades its assignments; deleting a referenced role is restricted.

## Integrity and transaction rules

1. Do not hard-delete employees, departments, or positions; mark them inactive.
2. New employees and changes to their department/position must reference active catalog rows. Existing references to a subsequently deactivated catalog row remain valid.
3. Unique constraint violations (employee code or catalog name) reject the write without overwriting existing records.
4. Employee create/update runs in a JDBC transaction; all foreign-key and status checks occur server-side.
5. Account linking must additionally check that the target account has `CASUAL` role and is not linked to another employee, then update the association atomically.
6. User/account deactivation synchronization, account provisioning/reset flow, audit retention, and HR approval workflow are not defined by this schema.

## Migration and install procedure

- Fresh database: review/approve, then run `schema.sql`; run `sample_data.sql` only in a dedicated demo/test database.
- Existing V001 database: back up first; review/approve, then apply V002 exactly once.
- Never apply `schema.sql` to an existing populated database. Never edit an applied migration; create a new numbered migration instead.
- V001/V002 are currently manual SQL scripts; no migration runner or migration-history table is implemented.

## Approved audit extension (V003)

The user confirmed the audit scope: account/role/status changes, employee changes, department/position changes, and Casual-account linking. Admin may query all events; HR may query HR events created by its own account. Initial bootstrap is recorded as a SYSTEM event. Retention remains TBD and automatic deletion is not authorized.

| Column | Proposed type | Constraints / purpose |
|---|---|---|
| `audit_id` | `BIGINT` | PK, auto-increment |
| `actor_account_id` | `BIGINT NULL` | FK to `user_account`; null only for system bootstrap actions |
| `source_type` | `VARCHAR(16)` | `USER` or `SYSTEM`; check constraint |
| `action_code` | `VARCHAR(32)` | Controlled operation such as `CREATED`, `UPDATED`, `STATUS_CHANGED`, `ROLES_CHANGED`, or `LINKED` |
| `entity_type` | `VARCHAR(24)` | `ACCOUNT`, `EMPLOYEE`, `DEPARTMENT`, `POSITION` |
| `entity_id` | `BIGINT` | ID of the affected entity; for linking, use employee ID and include account ID in details |
| `occurred_at` | `TIMESTAMP(3)` | Server/database event time, default current timestamp |
| `details_json` | `JSON NULL` | Whitelisted changed fields and before/after values; omit secrets |

Proposed integrity and write behavior:

1. FK `actor_account_id` references `user_account(account_id)` with `ON DELETE RESTRICT`; account deactivation remains allowed and hard-delete is not provided.
2. `source_type = 'USER'` requires an actor account; `SYSTEM` permits null actor for the initial bootstrap operation.
3. Index `(entity_type, entity_id, occurred_at)` for entity history and `(actor_account_id, occurred_at)` for actor history.
4. Write audit rows only for successful mutations and in the same JDBC transaction as the account/HR/catalog mutation. If audit insertion fails, roll back the mutation.
5. `details_json` may include only approved changed business fields (such as display name, status, role codes, employee code/name, department/position IDs/names, and link identifiers). Never include plaintext passwords, password hashes, numeric attendance codes, session tokens, or other credentials.
6. No automatic purge or retention job until the retention period is confirmed. Backup/access-control details remain to be decided.

**Approved and applied:** proposed table/column model, Admin access to all events, HR access to HR events created by that HR account, and a SYSTEM event for initial Admin bootstrap. Retention remains TBD with no automatic purge. The V003 migration `server/src/main/resources/db/migration/V003__audit_events.sql` was applied to the existing database; JDBC schema validation passed. Fresh databases receive the table from `schema.sql`. The helper option `-ApplyAuditMigration` safely reports and skips if the table already exists.

The action/entity constraints and the implementation's JSON field whitelist are based on the approved proposal. The migration is additive and does not create accounts or application data.

## Open review items

- Confirm proposed physical limits, catalog-name uniqueness, case/collation behavior, and timestamp time-zone policy.
- Confirm whether account `display_name` should follow employee `full_name` after linking/renaming.
- Finalize password reset/role-assignment policy and image storage before adding related schema.
- Confirm audit retention and backup/access-control policy before adding automatic deletion or expanding who can view events.
- Verify account provisioning/linking and HR/catalog writes through the Swing Client against a dedicated test database after an Admin account is explicitly bootstrapped.
