USE casual_manage_system;

INSERT INTO department (name, status)
VALUES ('DEMO - Department', 'ACTIVE')
ON DUPLICATE KEY UPDATE status = VALUES(status);

INSERT INTO job_position (name, status)
VALUES ('DEMO - Position', 'ACTIVE')
ON DUPLICATE KEY UPDATE status = VALUES(status);

INSERT INTO employee (employee_code, full_name, department_id, position_id, status)
SELECT 'DEMO-CASUAL-001', 'Demo Casual', d.department_id, p.position_id, 'ACTIVE'
FROM department d
CROSS JOIN job_position p
WHERE d.name = 'DEMO - Department'
  AND p.name = 'DEMO - Position'
ON DUPLICATE KEY UPDATE
    full_name = VALUES(full_name),
    department_id = VALUES(department_id),
    position_id = VALUES(position_id),
    status = VALUES(status);
