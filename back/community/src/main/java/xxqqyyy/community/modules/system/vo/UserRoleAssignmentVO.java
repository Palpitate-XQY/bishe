package xxqqyyy.community.modules.system.vo;

import java.util.Set;
import lombok.Builder;
import lombok.Data;
import xxqqyyy.community.modules.system.dto.UserRoleScopeConfigItem;

/**
 * Role grant view for a user.
 */
@Data
@Builder
public class UserRoleAssignmentVO {

    private Long roleId;

    private Set<UserRoleScopeConfigItem> scopeConfigs;
}
