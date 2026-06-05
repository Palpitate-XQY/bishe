package xxqqyyy.community.modules.system.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * Data scope configured when a role is granted to a user.
 */
@Data
public class UserRoleScopeConfigItem {

    @NotBlank(message = "数据范围类型不能为空")
    private String scopeType;

    private Long scopeRefId;
}
