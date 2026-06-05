package xxqqyyy.community.modules.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;
import lombok.Data;

/**
 * User creation request.
 */
@Data
@Schema(description = "User creation request")
public class UserCreateRequest {

    @NotBlank(message = "Username cannot be blank")
    @Size(min = 4, max = 32, message = "Username length must be between 4 and 32")
    private String username;

    @NotBlank(message = "Password cannot be blank")
    @Size(min = 8, max = 64, message = "Password length must be between 8 and 64")
    private String password;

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
