-- Role/data-scope and activity type upgrade.
SET NAMES utf8mb4;

ALTER TABLE biz_activity
    ADD COLUMN activity_type VARCHAR(32) NOT NULL DEFAULT 'STREET_COMMUNITY' COMMENT 'Activity type: STREET_COMMUNITY/PROPERTY' AFTER id;

UPDATE biz_activity
SET activity_type = 'STREET_COMMUNITY'
WHERE activity_type IS NULL OR activity_type = '';

CREATE INDEX idx_biz_activity_type_status ON biz_activity (activity_type, status);

CREATE TABLE IF NOT EXISTS sys_user_role_scope (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT 'Primary key',
    user_id BIGINT NOT NULL COMMENT 'User ID',
    role_id BIGINT NOT NULL COMMENT 'Role ID',
    scope_type VARCHAR(32) NOT NULL COMMENT 'Scope type',
    scope_ref_id BIGINT DEFAULT NULL COMMENT 'Scope reference org ID',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT 'Create time'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='User role data scope';

CREATE UNIQUE INDEX uk_sys_user_role_scope ON sys_user_role_scope (user_id, role_id, scope_type, scope_ref_id);
CREATE INDEX idx_sys_user_role_scope_user ON sys_user_role_scope (user_id);
CREATE INDEX idx_sys_user_role_scope_role ON sys_user_role_scope (role_id);
CREATE INDEX idx_sys_user_role_scope_type_ref ON sys_user_role_scope (scope_type, scope_ref_id);

INSERT INTO sys_user_role_scope (user_id, role_id, scope_type, scope_ref_id)
SELECT ur.user_id, rs.role_id, rs.scope_type, rs.scope_ref_id
FROM sys_user_role ur
JOIN sys_role_scope rs ON rs.role_id = ur.role_id
WHERE NOT EXISTS (
    SELECT 1
    FROM sys_user_role_scope urs
    WHERE urs.user_id = ur.user_id
      AND urs.role_id = rs.role_id
      AND urs.scope_type = rs.scope_type
      AND (
          urs.scope_ref_id = rs.scope_ref_id
          OR (urs.scope_ref_id IS NULL AND rs.scope_ref_id IS NULL)
      )
);
