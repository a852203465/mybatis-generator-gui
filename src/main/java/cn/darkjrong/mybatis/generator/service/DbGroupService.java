package cn.darkjrong.mybatis.generator.service;

import cn.darkjrong.mybatis.generator.common.pojo.entity.DbGroup;
import cn.darkjrong.mybatis.generator.common.pojo.vo.DbGroupVO;
import com.xdcplus.mp.service.BaseService;

import java.util.List;
import java.util.Map;

/**
 * <p>
 * 数据库连接组 服务接口
 * </p>
 *
 * @author Rong.Jia
 * @date 2026/12/23
 */
public interface DbGroupService extends BaseService<DbGroup, DbGroup, DbGroupVO> {

    /**
     * 查询全部连接组（"未分组" 排最后）
     *
     * @return 连接组列表
     */
    List<DbGroupVO> findAll();

    /**
     * 查找组名列表
     *
     * @return {@link List }<{@link String }>
     */
    List<String> findGroupNames();

    /**
     * 根据组ID查询连接组
     *
     * @param groupId 组ID
     * @return {@link DbGroupVO }
     */
    DbGroupVO findGroupById(Long groupId);

    /**
     * 根据组名查询组；不存在时可选择自动创建顶级组
     *
     * @param name           组名称
     * @param createIfAbsent 不存在时是否创建
     * @return {@link DbGroupVO }
     */
    DbGroupVO findGroupIdByName(String name, boolean createIfAbsent);

    /**
     * 校验并解析组ID，不存在或为空时返回默认连接组ID
     *
     * @param groupId 组ID
     * @return {@link DbGroupVO }
     */
    DbGroupVO resolveGroupId(Long groupId);

    /**
     * 新增顶级连接组
     *
     * @param name 组名称
     */
    void saveGroup(String name);

    /**
     * 新增连接组
     *
     * @param name     组名称
     * @param parentId 父组ID，0 表示顶级组
     * @return 新连接组ID
     */
    long saveGroup(String name, Long parentId);

    /**
     * 重命名连接组（按组名，兼容旧调用）
     *
     * @param oldName 原组名
     * @param newName 新组名
     */
    void renameGroup(String oldName, String newName);

    /**
     * 重命名连接组（连接按 group_id 关联，无需改动连接记录）
     *
     * @param groupId 组ID
     * @param newName 新组名
     */
    void renameGroup(Long groupId, String newName);

    /**
     * 删除连接组（按组名，兼容旧调用）
     *
     * @param name 组名称
     */
    void deleteGroup(String name);

    /**
     * 删除连接组：子组与直属连接上移一级，不级联删除
     *
     * @param groupId 组ID
     */
    void deleteGroup(Long groupId);

    /**
     * 移动连接组到新父组（拖动连接组）
     *
     * @param groupId     组ID
     * @param newParentId 新父组ID，0 表示顶级组
     */
    void moveGroup(Long groupId, Long newParentId);

    /**
     * 判断 groupId 是否为 ancestorId 的后代
     *
     * @param ancestorId 可能的祖先组ID
     * @param groupId    待判断组ID
     * @return true 表示是后代
     */
    boolean isDescendant(Long ancestorId, Long groupId);

    /**
     * 查询连接组的层级路径（如「生产环境 / 华东区」）
     *
     * @param groupId 组ID
     * @return 层级路径
     */
    String findGroupPath(Long groupId);

    /**
     * 查询全部连接组的层级路径（组ID -> 层级路径，"未分组" 排最后）
     *
     * @return 组ID与层级路径映射
     */
    Map<Long, String> findGroupPaths();

    /**
     * 默认组
     *
     * @return {@link DbGroupVO }
     */
    DbGroupVO defaultGroup();

}
