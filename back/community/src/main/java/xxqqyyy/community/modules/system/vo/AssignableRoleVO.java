package xxqqyyy.community.modules.system.vo;

import java.util.Set;
import lombok.Builder;
import lombok.Data;
import xxqqyyy.community.modules.system.dto.UserRoleScopeConfigItem;

/**
 * Role and scope options grantable by the current user.
 */
@Data
@Builder
public class AssignableRoleVO {

    private Long roleId;

    private String roleCode;

    private String roleName;

    private Set<UserRoleScopeConfigItem> scopeOptions;
}
