package xxqqyyy.community.modules.system.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.Set;
import lombok.Data;

/**
 * Role grant request with user-specific data scope.
 */
@Data
public class UserRoleAssignmentRequest {

    @NotNull(message = "角色ID不能为空")
    private Long roleId;

    @Valid
    private Set<UserRoleScopeConfigItem> scopeConfigs;
}
