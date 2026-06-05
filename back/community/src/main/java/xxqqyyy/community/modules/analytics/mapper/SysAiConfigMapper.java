package xxqqyyy.community.modules.analytics.mapper;

import org.apache.ibatis.annotations.Mapper;
import xxqqyyy.community.modules.analytics.entity.SysAiConfig;

/**
 * AI configuration mapper.
 */
@Mapper
public interface SysAiConfigMapper {

    SysAiConfig selectCurrent();

    int insert(SysAiConfig config);

    int update(SysAiConfig config);
}
