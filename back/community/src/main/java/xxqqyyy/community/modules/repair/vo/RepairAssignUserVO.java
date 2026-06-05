package xxqqyyy.community.modules.repair.vo;

import java.util.Set;
import lombok.Builder;
import lombok.Data;

/**
 * 转派用户候选视图对象。
 */
@Data
@Builder
public class RepairAssignUserVO {

    private Long id;

    private String username;

    private String nickname;

    private Integer status;

    private Long orgId;

    private Set<Long> roleIds;

    /**
     * UI 展示名（昵称优先，回退用户名）。
     */
    private String displayName;

    /**
     * 所属组织名称。
     */
    private String orgName;

    /**
     * 命中的后代角色名称列表。
     */
    private Set<String> roleNames;

    /**
     * 角色层级路径文本（例如：物业管理员 / 维修员）。
     */
    private String rolePathText;
}
