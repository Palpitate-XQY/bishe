package xxqqyyy.community.modules.system.entity;

import lombok.Data;

/**
 * User-role scoped data authorization.
 */
@Data
public class SysUserRoleScope {

    private Long id;

    private Long userId;

    private Long roleId;

    private String scopeType;

    private Long scopeRefId;
}
