package xxqqyyy.community.modules.system.security;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import xxqqyyy.community.modules.system.entity.SysRole;
import xxqqyyy.community.modules.system.mapper.SysRoleMapper;
import xxqqyyy.community.security.model.LoginPrincipal;

/**
 * Authorization extension for role creation.
 * Allows users with child-role creation capability to access create flow.
 */
@Component("roleAuthorizationService")
@RequiredArgsConstructor
public class RoleAuthorizationService {

    private final SysRoleMapper sysRoleMapper;

    public boolean canCreateRole() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof LoginPrincipal principal)) {
            return false;
        }
        if (principal.isSuperAdmin()) {
            return true;
        }
        List<SysRole> roles = sysRoleMapper.selectEnabledByUserId(principal.getUserId());
        return roles.stream().anyMatch(role -> role.getAllowCreateChild() != null && role.getAllowCreateChild() == 1);
    }
}
