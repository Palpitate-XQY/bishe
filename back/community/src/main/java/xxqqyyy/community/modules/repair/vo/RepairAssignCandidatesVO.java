package xxqqyyy.community.modules.repair.vo;

import java.util.List;
import lombok.Builder;
import lombok.Data;

/**
 * 报修转派候选集合。
 */
@Data
@Builder
public class RepairAssignCandidatesVO {

    private List<RepairAssignRoleVO> roles;

    private List<RepairAssignUserVO> users;
}

