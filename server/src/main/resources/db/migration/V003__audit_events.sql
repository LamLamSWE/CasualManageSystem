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
