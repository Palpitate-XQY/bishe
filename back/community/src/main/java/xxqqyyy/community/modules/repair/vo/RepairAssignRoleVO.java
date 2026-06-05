package xxqqyyy.community.modules.repair.vo;

import lombok.Builder;
import lombok.Data;

/**
 * 转派角色候选视图对象。
 */
@Data
@Builder
public class RepairAssignRoleVO {

    private Long id;

    private String roleCode;

    private String roleName;

    private Integer status;

    private Long parentRoleId;

    private Integer sort;

    /**
     * 从当前操作人角色出发的层级深度（首层子角色为 1）。
     */
    private Integer depth;

    /**
     * 角色路径（例如：物业管理员 / 维修员 / 水电工）。
     */
    private String pathText;
}
