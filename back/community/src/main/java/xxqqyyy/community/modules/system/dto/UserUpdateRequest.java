package xxqqyyy.community.modules.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.Set;
import lombok.Data;

/**
 * User update request.
 */
@Data
@Schema(description = "User update request")
public class UserUpdateRequest {

    @NotNull(message = "User ID cannot be blank")
    private Long id;

    @NotBlank(message = "Nickname cannot be blank")
    private String nickname;

    private String phone;

    private String email;

    @NotNull(message = "Organization cannot be blank")
    private Long orgId;

    @NotNull(message = "Status cannot be blank")
    private Integer status;

    /**
     * Legacy role id list. If roleAssignments is empty, this field is treated as
     * a role grant request with default role scopes.
     */
    private Set<Long> roleIds;

    @Valid
    private Set<UserRoleAssignmentRequest> roleAssignments;
}
