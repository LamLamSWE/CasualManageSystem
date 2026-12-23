CREATE DATABASE IF NOT EXISTS casual_manage_system
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;
USE casual_manage_system;

CREATE TABLE department (
    department_id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (department_id),
    CONSTRAINT uq_department_name UNIQUE (name),
    CONSTRAINT chk_department_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
) ENGINE = InnoDB
  DEFAULT CHARACTER SET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE job_position (
    position_id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (position_id),
    CONSTRAINT uq_job_position_name UNIQUE (name),
    CONSTRAINT chk_job_position_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
) ENGINE = InnoDB
  DEFAULT CHARACTER SET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE employee (
    employee_id BIGINT NOT NULL AUTO_INCREMENT,
    employee_code VARCHAR(32) NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    department_id BIGINT NOT NULL,
    position_id BIGINT NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (employee_id),
    CONSTRAINT uq_employee_code UNIQUE (employee_code),
    CONSTRAINT chk_employee_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT fk_employee_department
        FOREIGN KEY (department_id) REFERENCES department (department_id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_employee_position
        FOREIGN KEY (position_id) REFERENCES job_position (position_id)
        ON DELETE RESTRICT,
    INDEX idx_employee_name (full_name),
    INDEX idx_employee_department_position_status (department_id, position_id, status)
) ENGINE = InnoDB
  DEFAULT CHARACTER SET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE app_role (
    role_id BIGINT NOT NULL AUTO_INCREMENT,
    role_code VARCHAR(32) NOT NULL,
    name VARCHAR(100) NOT NULL,
    PRIMARY KEY (role_id),
    CONSTRAINT uq_role_role_code UNIQUE (role_code)
) ENGINE = InnoDB
  DEFAULT CHARACTER SET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE user_account (
    account_id BIGINT NOT NULL AUTO_INCREMENT,
    employee_id BIGINT NULL,
    login_name VARCHAR(100) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    display_name VARCHAR(150) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (account_id),
    CONSTRAINT uq_user_account_login_name UNIQUE (login_name),
    CONSTRAINT uq_user_account_employee UNIQUE (employee_id),
    CONSTRAINT chk_user_account_status CHECK (status IN ('ACTIVE', 'DISABLED')),
    CONSTRAINT fk_user_account_employee
        FOREIGN KEY (employee_id) REFERENCES employee (employee_id)
        ON DELETE RESTRICT
) ENGINE = InnoDB
  DEFAULT CHARACTER SET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE user_role (
    account_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    assigned_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (account_id, role_id),
    CONSTRAINT fk_user_role_account
        FOREIGN KEY (account_id) REFERENCES user_account (account_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_user_role_role
        FOREIGN KEY (role_id) REFERENCES app_role (role_id)
        ON DELETE RESTRICT
) ENGINE = InnoDB
  DEFAULT CHARACTER SET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

CREATE TABLE audit_event (
    audit_id BIGINT NOT NULL AUTO_INCREMENT,
    actor_account_id BIGINT NULL,
    source_type VARCHAR(16) NOT NULL,
    action_code VARCHAR(32) NOT NULL,
    entity_type VARCHAR(24) NOT NULL,
    entity_id BIGINT NOT NULL,
    occurred_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    details_json JSON NULL,
    PRIMARY KEY (audit_id),
    CONSTRAINT chk_audit_event_source_type
        CHECK (source_type IN ('USER', 'SYSTEM')),
    CONSTRAINT chk_audit_event_source_actor
        CHECK (
            (source_type = 'USER' AND actor_account_id IS NOT NULL)
            OR (source_type = 'SYSTEM' AND actor_account_id IS NULL)
        ),
    CONSTRAINT chk_audit_event_action_code
        CHECK (action_code IN ('CREATED', 'UPDATED', 'STATUS_CHANGED', 'ROLES_CHANGED', 'LINKED')),
    CONSTRAINT chk_audit_event_entity_type
        CHECK (entity_type IN ('ACCOUNT', 'EMPLOYEE', 'DEPARTMENT', 'POSITION')),
    CONSTRAINT chk_audit_event_entity_id
        CHECK (entity_id > 0),
    CONSTRAINT fk_audit_event_actor
        FOREIGN KEY (actor_account_id) REFERENCES user_account (account_id)
        ON DELETE RESTRICT,
    INDEX idx_audit_event_entity_time (entity_type, entity_id, occurred_at),
    INDEX idx_audit_event_actor_time (actor_account_id, occurred_at),
    INDEX idx_audit_event_time (occurred_at)
) ENGINE = InnoDB
  DEFAULT CHARACTER SET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

INSERT INTO app_role (role_code, name) VALUES
    ('ADMIN', 'Admin'),
    ('HR', 'Human Resources'),
    ('HOD', 'Head of Department'),
    ('SECURITY', 'Security'),
    ('CASUAL', 'Casual Staff'),
    ('ACCOUNTING', 'Accounting');
