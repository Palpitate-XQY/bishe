-- Add configurable prompts for analytics AI reports.
SET NAMES utf8mb4;

SET @admin_prompt_exists = (
    SELECT COUNT(1)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'sys_ai_config'
      AND COLUMN_NAME = 'admin_prompt'
);
SET @admin_prompt_sql = IF(
    @admin_prompt_exists = 0,
    'ALTER TABLE sys_ai_config ADD COLUMN admin_prompt LONGTEXT DEFAULT NULL COMMENT ''后台管理端报告提示词'' AFTER timeout_ms',
    'SELECT 1'
);
PREPARE stmt FROM @admin_prompt_sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @resident_prompt_exists = (
    SELECT COUNT(1)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'sys_ai_config'
      AND COLUMN_NAME = 'resident_prompt'
);
SET @resident_prompt_sql = IF(
    @resident_prompt_exists = 0,
    'ALTER TABLE sys_ai_config ADD COLUMN resident_prompt LONGTEXT DEFAULT NULL COMMENT ''居民前台报告提示词'' AFTER admin_prompt',
    'SELECT 1'
);
PREPARE stmt FROM @resident_prompt_sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

UPDATE sys_ai_config
SET admin_prompt = COALESCE(NULLIF(admin_prompt, ''), '生成面向物业/社区管理端的运营分析报告。重点关注风险、异常趋势、服务短板、报修处置效率、公告/活动触达效果和下一步管理动作。语气专业、克制，结构建议包含：整体概览、重点数据、风险提醒、处置建议。'),
    resident_prompt = COALESCE(NULLIF(resident_prompt, ''), '生成面向小区居民前台查看的社区简报。重点呈现居民关心的公告、活动、公共服务进展、报修改善情况和温馨提示。语气亲切、清晰，避免内部管理术语和负面渲染，结构建议包含：社区动态、热门事项、服务进展、温馨提示。'),
    update_time = NOW()
WHERE deleted = 0;
