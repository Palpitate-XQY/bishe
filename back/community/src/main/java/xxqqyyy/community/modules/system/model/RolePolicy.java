package xxqqyyy.community.modules.system.model;

import java.util.Locale;
import java.util.Set;

/**
 * Role policy constants for built-in role protection and custom role delegation.
 *
 * @author xqy
 * @since 1.0.0
 */
public final class RolePolicy {

    public static final String SUPER_ADMIN_ROLE_CODE = "SUPER_ADMIN";
    public static final String STREET_ADMIN_ROLE_CODE = "STREET_ADMIN";
    public static final String COMMUNITY_ADMIN_ROLE_CODE = "COMMUNITY_ADMIN";
    public static final String PROPERTY_ADMIN_ROLE_CODE = "PROPERTY_ADMIN";
    public static final String MAINTAINER_ROLE_CODE = "MAINTAINER";
    public static final String LEGACY_MAINTAINER_ROLE_CODE = "REFIXX_MAN";
    public static final String RESIDENT_ROLE_CODE = "RESIDENT";

    private static final Set<String> BUILTIN_ROLE_CODES = Set.of(
        SUPER_ADMIN_ROLE_CODE,
        STREET_ADMIN_ROLE_CODE,
        COMMUNITY_ADMIN_ROLE_CODE,
        PROPERTY_ADMIN_ROLE_CODE,
        MAINTAINER_ROLE_CODE,
        LEGACY_MAINTAINER_ROLE_CODE,
        RESIDENT_ROLE_CODE
    );

    private RolePolicy() {
    }

    public static boolean isSuperAdminRole(String roleCode) {
        return SUPER_ADMIN_ROLE_CODE.equals(normalize(roleCode));
    }

    public static boolean isBuiltinRole(String roleCode) {
        return BUILTIN_ROLE_CODES.contains(normalize(roleCode));
    }

    public static boolean isMaintainerRole(String roleCode) {
        String normalized = normalize(roleCode);
        return MAINTAINER_ROLE_CODE.equals(normalized) || LEGACY_MAINTAINER_ROLE_CODE.equals(normalized);
    }

    private static String normalize(String roleCode) {
        return roleCode == null ? "" : roleCode.trim().toUpperCase(Locale.ROOT);
    }
}
