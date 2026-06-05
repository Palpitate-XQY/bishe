package xxqqyyy.community.modules.system.mapper;

import java.util.Collection;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import xxqqyyy.community.modules.system.entity.SysUserRoleScope;

/**
 * User-role data scope mapper.
 */
@Mapper
public interface SysUserRoleScopeMapper {

    int deleteByUserId(@Param("userId") Long userId);

    int deleteByUserIdAndRoleIds(@Param("userId") Long userId, @Param("roleIds") Collection<Long> roleIds);

    int batchInsert(@Param("scopes") Collection<SysUserRoleScope> scopes);

    List<SysUserRoleScope> selectByUserId(@Param("userId") Long userId);

    List<SysUserRoleScope> selectByUserIds(@Param("userIds") Collection<Long> userIds);
}
