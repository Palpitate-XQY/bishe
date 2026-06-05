package xxqqyyy.community.modules.repair.vo;

import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Data;

/**
 * 报修附件视图对象。
 *
 * @author xqy
 * @since 1.0.0
 */
@Data
@Builder
public class RepairAttachmentVO {

    private Long id;

    private Long fileId;

    private String attachmentType;

    private String originFileName;

    private String fileName;

    private Long fileSize;

    private String contentType;

    private String storageType;

    private String accessUrl;

    private String previewUrl;

    private String downloadUrl;

    private String fileKind;

    private LocalDateTime createTime;
}
