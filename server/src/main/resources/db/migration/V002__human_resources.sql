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

ALTER TABLE user_account
    ADD COLUMN employee_id BIGINT NULL,
    ADD CONSTRAINT uq_user_account_employee UNIQUE (employee_id),
    ADD CONSTRAINT fk_user_account_employee
        FOREIGN KEY (employee_id) REFERENCES employee (employee_id)
        ON DELETE RESTRICT;
