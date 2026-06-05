package xxqqyyy.community.modules.repair.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

/**
 * 报修动作状态视图对象。
 *
 * @author xqy
 * @since 1.0.0
 */
@Data
@Builder
@Schema(description = "报修动作状态")
public class RepairActionStateVO {

    @Schema(description = "动作键，如 accept/assign/process")
    private String key;

    @Schema(description = "动作名称")
    private String label;

    @Schema(description = "动作权限码")
    private String permissionCode;

    @Schema(description = "当前是否可执行")
    private Boolean enabled;

    @Schema(description = "不可执行原因类型：permission/status/actor/business")
    private String reasonType;

    @Schema(description = "不可执行原因说明")
    private String reasonText;
}
