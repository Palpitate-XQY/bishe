package xxqqyyy.community.modules.repair.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.Set;
import lombok.Data;

/**
 * 居民创建报修请求。
 *
 * @author xqy
 * @since 1.0.0
 */
@Data
public class RepairCreateRequest {

    @NotBlank(message = "报修标题不能为空")
    @Size(max = 200, message = "报修标题长度不能超过200")
    private String title;

    @NotBlank(message = "问题描述不能为空")
    private String description;

    @NotBlank(message = "联系方式不能为空")
    @Size(max = 20, message = "联系方式长度不能超过20")
    @Pattern(regexp = "^[0-9+\\-()\\s]{6,20}$", message = "联系方式格式不正确")
    private String contactPhone;

    @NotBlank(message = "报修位置不能为空")
    @Size(max = 255, message = "报修位置长度不能超过255")
    private String repairAddress;

    @NotBlank(message = "紧急程度不能为空")
    @Size(max = 32, message = "紧急程度长度不能超过32")
    private String emergencyLevel;

    private LocalDateTime expectHandleTime;

    @NotNull(message = "所属小区不能为空")
    private Long complexOrgId;

    private Long propertyCompanyOrgId;

    private Set<Long> attachmentFileIds;
}
