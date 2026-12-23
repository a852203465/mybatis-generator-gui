package cn.darkjrong.mybatis.generator.mapper;

import cn.darkjrong.mybatis.generator.common.pojo.entity.DbGroup;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * <p>
 * 数据库连接组 Mapper 接口
 * </p>
 *
 * @author Rong.Jia
 */
public interface DbGroupMapper extends BaseMapper<DbGroup> {

    /**
     * 查询全部连接组（"未分组" 排最后）
     *
     * @return 连接组列表
     */
    List<DbGroup> findAll();

    /**
     * 根据ID查询连接组
     *
     * @param id 组ID
     * @return 连接组
     */
    DbGroup findById(@Param("id") Long id);

    /**
     * 根据名称查询连接组
     *
     * @param name 组名称
     * @return 连接组
     */
    DbGroup findByName(@Param("name") String name);

    /**
     * 忽略大小写根据名称查询连接组
     *
     * @param name 组名称
     * @return 连接组
     */
    DbGroup findByNameIgnoreCase(@Param("name") String name);

    /**
     * 修改连接组名称
     *
     * @param id   组ID
     * @param name 新组名
     * @return 影响行数
     */
    int updateName(@Param("id") Long id, @Param("name") String name);



}
