package cn.darkjrong.mybatis.generator.service;

import cn.darkjrong.mybatis.generator.common.pojo.entity.DbGroup;
import cn.darkjrong.mybatis.generator.common.pojo.vo.DbGroupVO;
import com.xdcplus.mp.service.BaseService;

import java.util.List;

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
     * 查找组名
     *
     * @return {@link List }<{@link String }>
     */
    List<String> findGroupNames();

    /**
     * 根据组ID查询组名
     *
     * @param groupId 组ID
     * @return 组名
     */
    DbGroupVO findGroupById(Long groupId);

    /**
     * 根据组名查询组ID；不存在时可选择自动创建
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
     * 新增连接组
     *
     * @param name 组名称
     */
    void saveGroup(String name);

    /**
     * 重命名连接组（连接按 group_id 关联，无需改动连接记录）
     *
     * @param oldName 原组名
     * @param newName 新组名
     */
    void renameGroup(String oldName, String newName);

    /**
     * 删除连接组，组内连接移入「未分组」
     *
     * @param name 组名称
     */
    void deleteGroup(String name);

    /**
     * 默认组
     *
     * @return {@link DbGroupVO }
     */
    DbGroupVO defaultGroup();




}
