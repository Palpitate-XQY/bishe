-- Move the built-in super admin away from business organizations.
SET NAMES utf8mb4;

INSERT INTO sys_org (
    parent_id, org_code, org_name, org_type, status, sort,
    ancestor_path, create_by, update_by, deleted, version
)
SELECT
    NULL, 'SYSTEM_PLATFORM', '系统平台', 'PLATFORM', 1, 0,
    '/', 1, 1, 0, 0
WHERE NOT EXISTS (
    SELECT 1 FROM sys_org WHERE org_code = 'SYSTEM_PLATFORM'
);

UPDATE sys_org
SET parent_id = NULL,
    org_name = '系统平台',
    org_type = 'PLATFORM',
    status = 1,
    sort = 0,
    ancestor_path = '/',
    deleted = 0,
    update_by = 1,
    update_time = NOW()
WHERE org_code = 'SYSTEM_PLATFORM';

SELECT @system_platform_org_id := id
FROM sys_org
WHERE org_code = 'SYSTEM_PLATFORM'
ORDER BY id
LIMIT 1;

UPDATE sys_user
SET org_id = @system_platform_org_id,
    update_by = 1,
    update_time = NOW()
WHERE username = 'admin'
  AND deleted = 0
  AND @system_platform_org_id IS NOT NULL;
