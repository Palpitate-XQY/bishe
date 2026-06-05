-- Demo baseline for local web smoke testing.
-- Default password for all demo accounts: Admin@123456

SET NAMES utf8mb4;

SET @demo_password_hash := '$2b$12$y7U3AmqkqckZck4tFE31Ye.FnEia77IqShzAEzutD3OgmWPJege9y';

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

SELECT @super_role_id := id FROM sys_role WHERE role_code = 'SUPER_ADMIN' AND deleted = 0 ORDER BY id LIMIT 1;
SELECT @resident_role_id := id FROM sys_role WHERE role_code = 'RESIDENT' AND deleted = 0 ORDER BY id LIMIT 1;
SELECT @property_role_id := id FROM sys_role WHERE role_code = 'PROPERTY_ADMIN' AND deleted = 0 ORDER BY id LIMIT 1;

UPDATE sys_role
SET allow_create_child = 1,
    status = 1,
    deleted = 0,
    update_by = 1,
    update_time = NOW()
WHERE role_code = 'PROPERTY_ADMIN';

INSERT INTO sys_role (
    role_code, role_name, status, parent_role_id, allow_create_child, sort,
    remark, create_by, update_by, deleted, version
)
SELECT
    'MAINTAINER', 'Maintainer', 1, @property_role_id, 0, 5,
    'Local demo maintainer role under PROPERTY_ADMIN', 1, 1, 0, 0
WHERE NOT EXISTS (
    SELECT 1 FROM sys_role WHERE role_code = 'MAINTAINER' AND deleted = 0
);

UPDATE sys_role
SET role_name = 'Maintainer',
    status = 1,
    parent_role_id = @property_role_id,
    allow_create_child = 0,
    sort = 5,
    remark = 'Local demo maintainer role under PROPERTY_ADMIN',
    deleted = 0,
    update_by = 1,
    update_time = NOW()
WHERE role_code = 'MAINTAINER';

SELECT @maintainer_role_id := id FROM sys_role WHERE role_code = 'MAINTAINER' AND deleted = 0 ORDER BY id LIMIT 1;

INSERT INTO sys_user (
    username, password, nickname, phone, email, status, org_id,
    must_change_password, create_by, update_by, deleted, version
)
SELECT
    'admin', @demo_password_hash, 'System Admin', '13800000000', 'admin@community.local',
    1, @system_platform_org_id, 0, 1, 1, 0, 0
WHERE NOT EXISTS (
    SELECT 1 FROM sys_user WHERE username = 'admin'
);

UPDATE sys_user
SET password = @demo_password_hash,
    nickname = 'System Admin',
    phone = '13800000000',
    email = 'admin@community.local',
    status = 1,
    org_id = @system_platform_org_id,
    must_change_password = 0,
    deleted = 0,
    update_by = 1,
    update_time = NOW()
WHERE username = 'admin';

INSERT INTO sys_user (
    username, password, nickname, phone, email, status, org_id,
    must_change_password, create_by, update_by, deleted, version
)
SELECT
    'resident_demo', @demo_password_hash, 'Resident Demo', '13900000000', 'resident@community.local',
    1, 3, 0, 1, 1, 0, 0
WHERE NOT EXISTS (
    SELECT 1 FROM sys_user WHERE username = 'resident_demo'
);

UPDATE sys_user
SET password = @demo_password_hash,
    nickname = 'Resident Demo',
    phone = '13900000000',
    email = 'resident@community.local',
    status = 1,
    org_id = 3,
    must_change_password = 0,
    deleted = 0,
    update_by = 1,
    update_time = NOW()
WHERE username = 'resident_demo';

INSERT INTO sys_user (
    username, password, nickname, phone, email, status, org_id,
    must_change_password, create_by, update_by, deleted, version
)
SELECT
    'property_demo', @demo_password_hash, 'Property Demo', '13800000004', 'property@community.local',
    1, 4, 0, 1, 1, 0, 0
WHERE NOT EXISTS (
    SELECT 1 FROM sys_user WHERE username = 'property_demo'
);

UPDATE sys_user
SET password = @demo_password_hash,
    nickname = 'Property Demo',
    phone = '13800000004',
    email = 'property@community.local',
    status = 1,
    org_id = 4,
    must_change_password = 0,
    deleted = 0,
    update_by = 1,
    update_time = NOW()
WHERE username = 'property_demo';

INSERT INTO sys_user (
    username, password, nickname, phone, email, status, org_id,
    must_change_password, create_by, update_by, deleted, version
)
SELECT
    'maintainer_demo', @demo_password_hash, 'Maintainer Demo', '13800000005', 'maintainer@community.local',
    1, 4, 0, 1, 1, 0, 0
WHERE NOT EXISTS (
    SELECT 1 FROM sys_user WHERE username = 'maintainer_demo'
);

UPDATE sys_user
SET password = @demo_password_hash,
    nickname = 'Maintainer Demo',
    phone = '13800000005',
    email = 'maintainer@community.local',
    status = 1,
    org_id = 4,
    must_change_password = 0,
    deleted = 0,
    update_by = 1,
    update_time = NOW()
WHERE username = 'maintainer_demo';

SELECT @admin_user_id := id FROM sys_user WHERE username = 'admin' ORDER BY id LIMIT 1;
SELECT @resident_user_id := id FROM sys_user WHERE username = 'resident_demo' ORDER BY id LIMIT 1;
SELECT @property_user_id := id FROM sys_user WHERE username = 'property_demo' ORDER BY id LIMIT 1;
SELECT @maintainer_user_id := id FROM sys_user WHERE username = 'maintainer_demo' ORDER BY id LIMIT 1;

DELETE FROM sys_user_role
WHERE user_id IN (@admin_user_id, @resident_user_id, @property_user_id, @maintainer_user_id);

INSERT INTO sys_user_role (user_id, role_id)
SELECT @admin_user_id, @super_role_id
WHERE @admin_user_id IS NOT NULL AND @super_role_id IS NOT NULL;

INSERT INTO sys_user_role (user_id, role_id)
SELECT @resident_user_id, @resident_role_id
WHERE @resident_user_id IS NOT NULL AND @resident_role_id IS NOT NULL;

INSERT INTO sys_user_role (user_id, role_id)
SELECT @property_user_id, @property_role_id
WHERE @property_user_id IS NOT NULL AND @property_role_id IS NOT NULL;

INSERT INTO sys_user_role (user_id, role_id)
SELECT @maintainer_user_id, @maintainer_role_id
WHERE @maintainer_user_id IS NOT NULL AND @maintainer_role_id IS NOT NULL;

DELETE FROM sys_role_scope
WHERE role_id IN (@super_role_id, @resident_role_id, @property_role_id, @maintainer_role_id);

INSERT INTO sys_role_scope (role_id, scope_type, scope_ref_id)
SELECT @super_role_id, 'ALL', NULL
WHERE @super_role_id IS NOT NULL;

INSERT INTO sys_role_scope (role_id, scope_type, scope_ref_id)
SELECT @resident_role_id, 'SELF', NULL
WHERE @resident_role_id IS NOT NULL;

INSERT INTO sys_role_scope (role_id, scope_type, scope_ref_id)
SELECT @property_role_id, 'PROPERTY_COMPANY', 4
WHERE @property_role_id IS NOT NULL;

INSERT INTO sys_role_scope (role_id, scope_type, scope_ref_id)
SELECT @maintainer_role_id, 'PROPERTY_COMPANY', 4
WHERE @maintainer_role_id IS NOT NULL;

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT @super_role_id, p.id
FROM sys_permission p
WHERE @super_role_id IS NOT NULL
  AND p.deleted = 0
  AND NOT EXISTS (
      SELECT 1 FROM sys_role_permission rp
      WHERE rp.role_id = @super_role_id AND rp.permission_id = p.id
  );

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT @resident_role_id, p.id
FROM sys_permission p
WHERE @resident_role_id IS NOT NULL
  AND p.deleted = 0
  AND p.permission_code IN (
      'notice:resident:list', 'notice:resident:view',
      'activity:resident:list', 'activity:resident:view', 'activity:signup',
      'repair:create', 'repair:my:list', 'repair:my:view',
      'repair:confirm', 'repair:reopen', 'repair:evaluate', 'repair:urge', 'repair:log:view',
      'resident:profile:my:view', 'resident:profile:my:update',
      'file:upload', 'file:view', 'sys:dict:option:list'
  )
  AND NOT EXISTS (
      SELECT 1 FROM sys_role_permission rp
      WHERE rp.role_id = @resident_role_id AND rp.permission_id = p.id
  );

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT @property_role_id, p.id
FROM sys_permission p
WHERE @property_role_id IS NOT NULL
  AND p.deleted = 0
  AND p.permission_code IN (
      'dashboard:view',
      'repair:manage:list', 'repair:manage:view', 'repair:accept', 'repair:reject',
      'repair:assign', 'repair:take', 'repair:process', 'repair:submit',
      'repair:confirm', 'repair:evaluate', 'repair:log:view', 'repair:urge', 'repair:close',
      'resident:profile:view', 'resident:profile:update',
      'org:tree:view', 'org:complex-property:list',
      'file:upload', 'file:view', 'sys:dict:option:list'
  )
  AND NOT EXISTS (
      SELECT 1 FROM sys_role_permission rp
      WHERE rp.role_id = @property_role_id AND rp.permission_id = p.id
  );

DELETE FROM sys_role_permission WHERE role_id = @maintainer_role_id;

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT @maintainer_role_id, p.id
FROM sys_permission p
WHERE @maintainer_role_id IS NOT NULL
  AND p.deleted = 0
  AND p.permission_code IN (
      'dashboard:view',
      'repair:manage:list', 'repair:manage:view', 'repair:take',
      'repair:process', 'repair:submit', 'repair:log:view',
      'file:upload', 'file:view', 'sys:dict:option:list'
  );

INSERT INTO biz_complex_property_rel (
    id, complex_org_id, property_company_org_id, status,
    create_by, update_by, deleted, version
)
VALUES (1, 3, 4, 1, @admin_user_id, @admin_user_id, 0, 0)
ON DUPLICATE KEY UPDATE
    complex_org_id = VALUES(complex_org_id),
    property_company_org_id = VALUES(property_company_org_id),
    status = VALUES(status),
    deleted = 0,
    update_by = VALUES(update_by),
    update_time = NOW();

INSERT INTO biz_resident_profile (
    user_id, community_org_id, complex_org_id, room_no,
    emergency_contact, emergency_phone, create_by, update_by, deleted, version
)
SELECT
    @resident_user_id, 2, 3, '1-301',
    'Resident Emergency Contact', '13900000000', @admin_user_id, @admin_user_id, 0, 0
WHERE @resident_user_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM biz_resident_profile WHERE user_id = @resident_user_id
  );

UPDATE biz_resident_profile
SET community_org_id = 2,
    complex_org_id = 3,
    room_no = '1-301',
    emergency_contact = 'Resident Emergency Contact',
    emergency_phone = '13900000000',
    deleted = 0,
    update_by = @admin_user_id,
    update_time = NOW()
WHERE user_id = @resident_user_id;

INSERT INTO biz_activity (
    id, activity_type, title, content, cover_file_id, attachment_json,
    activity_start_time, activity_end_time, signup_start_time, signup_end_time,
    location, max_participants, status, publisher_org_id, publish_time,
    create_by, update_by, deleted, version
)
VALUES (
    9001, 'PROPERTY', 'QA Demo Activity', 'A stable published activity for local web smoke testing.',
    NULL, NULL,
    DATE_ADD(NOW(), INTERVAL 2 DAY), DATE_ADD(DATE_ADD(NOW(), INTERVAL 2 DAY), INTERVAL 2 HOUR),
    DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_ADD(NOW(), INTERVAL 7 DAY),
    'Happy Garden Plaza', 200, 'PUBLISHED', 4, NOW(),
    @admin_user_id, @admin_user_id, 0, 0
)
ON DUPLICATE KEY UPDATE
    activity_type = VALUES(activity_type),
    title = VALUES(title),
    content = VALUES(content),
    cover_file_id = VALUES(cover_file_id),
    attachment_json = VALUES(attachment_json),
    activity_start_time = VALUES(activity_start_time),
    activity_end_time = VALUES(activity_end_time),
    signup_start_time = VALUES(signup_start_time),
    signup_end_time = VALUES(signup_end_time),
    location = VALUES(location),
    max_participants = VALUES(max_participants),
    status = VALUES(status),
    publisher_org_id = VALUES(publisher_org_id),
    publish_time = VALUES(publish_time),
    deleted = 0,
    update_by = VALUES(update_by),
    update_time = NOW();

DELETE FROM biz_activity_scope WHERE activity_id = 9001;

INSERT INTO biz_activity_scope (activity_id, scope_type, scope_ref_id)
VALUES (9001, 'COMPLEX', 3);

DELETE FROM biz_activity_signup
WHERE activity_id = 9001
  AND user_id = @resident_user_id;

-- Align demo role permissions with role-scope refactor.
DELETE FROM sys_user_role_scope
WHERE user_id IN (@admin_user_id, @resident_user_id, @property_user_id, @maintainer_user_id);

INSERT INTO sys_user_role_scope (user_id, role_id, scope_type, scope_ref_id)
SELECT ur.user_id, rs.role_id, rs.scope_type, rs.scope_ref_id
FROM sys_user_role ur
JOIN sys_role_scope rs ON rs.role_id = ur.role_id
WHERE ur.user_id IN (@admin_user_id, @resident_user_id, @property_user_id, @maintainer_user_id);

DELETE FROM sys_role_permission WHERE role_id = @property_role_id;
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT @property_role_id, p.id
FROM sys_permission p
WHERE @property_role_id IS NOT NULL
  AND p.deleted = 0
  AND p.permission_code IN (
      'dashboard:view',
      'sys:user:list', 'sys:user:view', 'sys:user:create', 'sys:user:update', 'sys:user:assign-role',
      'org:tree:view', 'org:complex-property:list',
      'notice:list', 'notice:view', 'notice:create', 'notice:update', 'notice:delete', 'notice:publish', 'notice:recall',
      'activity:list', 'activity:view', 'activity:create', 'activity:update', 'activity:delete', 'activity:publish', 'activity:recall', 'activity:signup:list', 'activity:stats',
      'repair:manage:list', 'repair:manage:view', 'repair:accept', 'repair:reject', 'repair:assign', 'repair:log:view', 'repair:close',
      'resident:profile:view', 'resident:profile:update',
      'file:upload', 'file:view', 'sys:dict:option:list'
  );

DELETE FROM sys_role_permission WHERE role_id = @maintainer_role_id;
INSERT INTO sys_role_permission (role_id, permission_id)
SELECT @maintainer_role_id, p.id
FROM sys_permission p
WHERE @maintainer_role_id IS NOT NULL
  AND p.deleted = 0
  AND p.permission_code IN (
      'dashboard:view',
      'repair:manage:list', 'repair:manage:view', 'repair:log:view',
      'repair:take', 'repair:process', 'repair:submit',
      'file:upload', 'file:view', 'sys:dict:option:list'
  );

UPDATE biz_activity
SET activity_type = 'PROPERTY'
WHERE id = 9001;
