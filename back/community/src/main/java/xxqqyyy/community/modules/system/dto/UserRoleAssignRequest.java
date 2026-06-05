package xxqqyyy.community.modules.system.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.Set;
import lombok.Data;

/**
 * User role assignment request.
 */
@Data
public class UserRoleAssignRequest {

    @NotNull(message = "User ID cannot be blank")
    private Long userId;

    /**
     * Legacy role id list. If roleAssignments is empty, this field is treated as
     * a role grant request with default role scopes.
     */
    private Set<Long> roleIds;

    @Valid
    private Set<UserRoleAssignmentRequest> roleAssignments;
}
