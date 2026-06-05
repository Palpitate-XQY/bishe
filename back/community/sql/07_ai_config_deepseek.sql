-- AI provider configuration for analytics reports.
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS sys_ai_config (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用AI生成：1启用，0停用',
    provider VARCHAR(32) NOT NULL DEFAULT 'DEEPSEEK' COMMENT '模型供应商：DEEPSEEK/OPENAI/GEMINI',
    api_key VARCHAR(512) DEFAULT NULL COMMENT 'API Key',
    base_url VARCHAR(255) DEFAULT 'https://api.deepseek.com' COMMENT 'OpenAI兼容接口Base URL',
    model VARCHAR(128) DEFAULT 'deepseek-v4-flash' COMMENT 'OpenAI兼容模型名称',
    response_format_enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用JSON响应格式',
    max_tokens INT NOT NULL DEFAULT 4096 COMMENT '最大生成Token数',
    gemini_base_url VARCHAR(255) DEFAULT 'https://generativelanguage.googleapis.com/v1beta' COMMENT 'Gemini接口Base URL',
    gemini_model VARCHAR(128) DEFAULT 'gemini-2.5-flash' COMMENT 'Gemini模型名称',
    timeout_ms BIGINT NOT NULL DEFAULT 10000 COMMENT '请求超时时间（毫秒）',
    admin_prompt LONGTEXT DEFAULT NULL COMMENT '后台管理端报告提示词',
    resident_prompt LONGTEXT DEFAULT NULL COMMENT '居民前台报告提示词',
    remark VARCHAR(255) DEFAULT NULL COMMENT '备注',
    create_by BIGINT DEFAULT NULL COMMENT '创建人ID',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by BIGINT DEFAULT NULL COMMENT '修改人ID',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删，1已删',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI模型配置表';

CREATE INDEX idx_sys_ai_config_provider_deleted ON sys_ai_config (provider, deleted);

INSERT INTO sys_ai_config (
    id, enabled, provider, api_key, base_url, model, response_format_enabled, max_tokens,
    gemini_base_url, gemini_model, timeout_ms, admin_prompt, resident_prompt, remark, create_by, update_by, deleted, version
)
VALUES (
    1, 1, 'DEEPSEEK', NULL, 'https://api.deepseek.com', 'deepseek-v4-flash', 1, 4096,
    'https://generativelanguage.googleapis.com/v1beta', 'gemini-2.5-flash', 10000,
    '生成面向物业/社区管理端的运营分析报告。重点关注风险、异常趋势、服务短板、报修处置效率、公告/活动触达效果和下一步管理动作。语气专业、克制，结构建议包含：整体概览、重点数据、风险提醒、处置建议。',
    '生成面向小区居民前台查看的社区简报。重点呈现居民关心的公告、活动、公共服务进展、报修改善情况和温馨提示。语气亲切、清晰，避免内部管理术语和负面渲染，结构建议包含：社区动态、热门事项、服务进展、温馨提示。',
    '默认使用 DeepSeek OpenAI 兼容接口，API Key 请在超级管理员后台配置', 1, 1, 0, 0
)
ON DUPLICATE KEY UPDATE
    provider = VALUES(provider),
    base_url = VALUES(base_url),
    model = VALUES(model),
    response_format_enabled = VALUES(response_format_enabled),
    max_tokens = VALUES(max_tokens),
    gemini_base_url = VALUES(gemini_base_url),
    gemini_model = VALUES(gemini_model),
    timeout_ms = VALUES(timeout_ms),
    admin_prompt = VALUES(admin_prompt),
    resident_prompt = VALUES(resident_prompt),
    remark = VALUES(remark),
    deleted = 0,
    update_by = 1,
    update_time = NOW();

INSERT INTO sys_permission (permission_code, permission_name, permission_type, parent_id, path, method, sort, create_by, update_by, deleted, version)
VALUES
    ('analytics:ai-config:view', '查看AI配置', 'API', NULL, '/api/system/analytics/ai/config', 'GET', 154, 1, 1, 0, 0),
    ('analytics:ai-config:update', '更新AI配置', 'API', NULL, '/api/system/analytics/ai/config', 'PUT', 155, 1, 1, 0, 0)
ON DUPLICATE KEY UPDATE
    permission_name = VALUES(permission_name),
    permission_type = VALUES(permission_type),
    parent_id = VALUES(parent_id),
    path = VALUES(path),
    method = VALUES(method),
    sort = VALUES(sort),
    deleted = 0,
    update_by = 1,
    update_time = NOW();

INSERT INTO sys_role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM sys_role r
JOIN sys_permission p
  ON p.permission_code IN ('analytics:ai-config:view', 'analytics:ai-config:update')
WHERE r.deleted = 0
  AND r.role_code = 'SUPER_ADMIN'
ON DUPLICATE KEY UPDATE permission_id = VALUES(permission_id);
