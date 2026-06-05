-- Rename word cloud permission display name to hotspot insight.
SET NAMES utf8mb4;

UPDATE sys_permission
SET permission_name = '查看热点洞察',
    update_by = 1,
    update_time = NOW()
WHERE permission_code = 'analytics:wordcloud:view'
  AND deleted = 0;
