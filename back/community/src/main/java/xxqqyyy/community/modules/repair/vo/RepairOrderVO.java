package xxqqyyy.community.modules.repair.vo;

import java.time.LocalDateTime;
import java.util.List;
import lombok.Builder;
import lombok.Data;

/**
 * 报修工单视图对象。
 *
 * @author xqy
 * @since 1.0.0
 */
@Data
@Builder
public class RepairOrderVO {

    private Long id;

    private String orderNo;

    private String title;

    private String description;

    private String contactPhone;

    private String repairAddress;

    private String emergencyLevel;

    private LocalDateTime expectHandleTime;

    private String status;

    private LocalDateTime acceptDeadline;

    private LocalDateTime assignDeadline;

    private LocalDateTime finishDeadline;

    private String slaStatus;

    private Integer slaOverdueFlag;

    private LocalDateTime slaWarningTime;

    private Long communityOrgId;

    private String communityOrgName;

    private Long complexOrgId;

    private Long propertyCompanyOrgId;

    private Long residentUserId;

    private String residentName;

    private Long acceptUserId;

    private String acceptUserName;

    private Long assignUserId;

    private String assignUserName;

    private Long maintainerUserId;

    private String maintainerName;

    private String maintainerPhone;

    private String complexOrgName;

    private String propertyCompanyOrgName;

    private String processDesc;

    private String finishDesc;

    private String rejectReason;

    private String residentFeedback;

    private Integer evaluateScore;

    private String evaluateContent;

    private Integer urgeCount;

    private LocalDateTime acceptedTime;

    private LocalDateTime assignedTime;

    private LocalDateTime processingTime;

    private LocalDateTime finishTime;

    private LocalDateTime confirmTime;

    private LocalDateTime closedTime;

    private LocalDateTime lastUrgeTime;

    private LocalDateTime createTime;

    private String currentStageCode;

    private String currentStageLabel;

    private List<RepairActionStateVO> actionStates;

    private List<RepairAttachmentVO> attachments;
}
