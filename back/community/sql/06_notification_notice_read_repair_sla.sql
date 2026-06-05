SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS biz_notice_read (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    notice_id BIGINT NOT NULL COMMENT '公告ID',
    user_id BIGINT NOT NULL COMMENT '用户ID',
    read_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '阅读时间',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    UNIQUE KEY uk_biz_notice_read_notice_user (notice_id, user_id),
    KEY idx_biz_notice_read_user_time (user_id, read_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='公告阅读回执表';

CREATE TABLE IF NOT EXISTS biz_notification (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键ID',
    recipient_user_id BIGINT NOT NULL COMMENT '接收用户ID',
    title VARCHAR(200) NOT NULL COMMENT '通知标题',
    content VARCHAR(1000) DEFAULT NULL COMMENT '通知内容',
    biz_type VARCHAR(64) NOT NULL COMMENT '业务类型',
    biz_id BIGINT DEFAULT NULL COMMENT '业务ID',
    action_url VARCHAR(255) DEFAULT NULL COMMENT '跳转地址',
    read_flag TINYINT NOT NULL DEFAULT 0 COMMENT '是否已读：0未读，1已读',
    read_time DATETIME DEFAULT NULL COMMENT '阅读时间',
    create_by BIGINT DEFAULT NULL COMMENT '创建人ID',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by BIGINT DEFAULT NULL COMMENT '修改人ID',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '修改时间',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删，1已删',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    KEY idx_biz_notification_user_read_time (recipient_user_id, read_flag, create_time),
    KEY idx_biz_notification_biz (biz_type, biz_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='站内通知表';

ALTER TABLE biz_repair_order
    ADD COLUMN accept_deadline DATETIME DEFAULT NULL COMMENT '受理截止时间',
    ADD COLUMN assign_deadline DATETIME DEFAULT NULL COMMENT '转派截止时间',
    ADD COLUMN finish_deadline DATETIME DEFAULT NULL COMMENT '处理完成截止时间',
    ADD COLUMN sla_status VARCHAR(32) NOT NULL DEFAULT 'NORMAL' COMMENT 'SLA状态：NORMAL/WARNING/OVERDUE/DONE',
    ADD COLUMN sla_overdue_flag TINYINT NOT NULL DEFAULT 0 COMMENT '是否SLA超时：0否，1是',
    ADD COLUMN sla_warning_time DATETIME DEFAULT NULL COMMENT '最近SLA预警时间';

CREATE INDEX idx_biz_repair_order_sla_status_deadline
    ON biz_repair_order (sla_status, sla_overdue_flag, accept_deadline, assign_deadline, finish_deadline);

UPDATE biz_repair_order
SET accept_deadline = COALESCE(accept_deadline, DATE_ADD(create_time, INTERVAL
    CASE emergency_level WHEN 'HIGH' THEN 30 WHEN 'LOW' THEN 240 ELSE 120 END MINUTE)),
    assign_deadline = CASE
        WHEN accepted_time IS NULL THEN assign_deadline
        ELSE COALESCE(assign_deadline, DATE_ADD(accepted_time, INTERVAL
            CASE emergency_level WHEN 'HIGH' THEN 60 WHEN 'LOW' THEN 480 ELSE 240 END MINUTE))
    END,
    finish_deadline = COALESCE(
        finish_deadline,
        CASE
            WHEN expect_handle_time IS NOT NULL AND expect_handle_time > create_time THEN expect_handle_time
            ELSE DATE_ADD(create_time, INTERVAL CASE emergency_level WHEN 'HIGH' THEN 4 WHEN 'LOW' THEN 72 ELSE 24 END HOUR)
        END
    ),
    sla_status = CASE
        WHEN status IN ('DONE', 'CLOSED', 'REJECTED') THEN 'DONE'
        ELSE COALESCE(sla_status, 'NORMAL')
    END,
    sla_overdue_flag = COALESCE(sla_overdue_flag, 0)
WHERE deleted = 0;
