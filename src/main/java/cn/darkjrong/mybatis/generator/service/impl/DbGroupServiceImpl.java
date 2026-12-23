package cn.darkjrong.mybatis.generator.service.impl;

import cn.darkjrong.mybatis.generator.common.pojo.entity.DbGroup;
import cn.darkjrong.mybatis.generator.common.pojo.vo.DbGroupVO;
import cn.darkjrong.mybatis.generator.mapper.DbGroupMapper;
import cn.darkjrong.mybatis.generator.service.DbGroupService;
import cn.darkjrong.mybatis.generator.service.DbSourceService;
import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.xdcplus.mp.service.impl.BaseServiceImpl;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static cn.darkjrong.mybatis.generator.common.constants.Constant.DEFAULT_GROUP;

/**
 * <p>
 * 数据库连接组 服务实现类
 * </p>
 *
 * @author Rong.Jia
 */
@Slf4j
@Service
public class DbGroupServiceImpl extends BaseServiceImpl<DbGroupMapper, DbGroup, DbGroup, DbGroupVO> implements DbGroupService {

    @Autowired
    private DbGroupMapper dbGroupMapper;

    @Autowired
    private DbSourceService dbSourceService;

    @Override
    public List<DbGroupVO> findAll() {
        return this.objectConversion(dbGroupMapper.findAll());
    }

    @Override
    public List<String> findGroupNames() {
        List<DbGroup> dbGroups = dbGroupMapper.findAll();
        return CollectionUtil.isEmpty(dbGroups)
                ? Collections.emptyList()
                : dbGroups.stream().map(DbGroup::getName).collect(Collectors.toList());
    }

    @Override
    public DbGroupVO findGroupById(Long groupId) {
        DbGroup group = dbGroupMapper.findById(groupId);
        return this.objectConversion(group);
    }

    @Override
    public DbGroupVO findGroupIdByName(String name, boolean createIfAbsent) {
        if (DEFAULT_GROUP.equals(name)) {
            return this.objectConversion(getDefaultGroup());
        }
        DbGroup group = dbGroupMapper.findByNameIgnoreCase(name);
        if (ObjectUtil.isNotNull(group)) {
            return this.objectConversion(group);
        }
        if (!createIfAbsent) {
            return this.objectConversion(getDefaultGroup());
        }
        long id = IdUtil.getSnowflakeNextId();
        DbGroup newGroup = new DbGroup();
        newGroup.setId(id);
        newGroup.setName(name);
        newGroup.setSort(1);
        this.save(newGroup);
        return this.objectConversion(newGroup);
    }

    @Override
    public DbGroupVO resolveGroupId(Long groupId) {
        DbGroup dbGroup = dbGroupMapper.findById(groupId);
        if (ObjectUtil.isNull(dbGroup)) {
            dbGroup = getDefaultGroup();;
        }
        return this.objectConversion(dbGroup);
    }

    @Override
    public void saveGroup(String name) {
        if (DEFAULT_GROUP.equals(name)) {
            throw new RuntimeException("默认连接组已存在");
        }
        if (dbGroupMapper.findByNameIgnoreCase(name) != null) {
            throw new RuntimeException("连接组【" + name + "】已存在");
        }
        long id = IdUtil.getSnowflakeNextId();
        DbGroup group = new DbGroup();
        group.setId(id);
        group.setName(name);
        group.setSort(1);
        this.save(group);
    }

    @Override
    public void renameGroup(String oldName, String newName) {
        if (StrUtil.isBlank(oldName) || DEFAULT_GROUP.equals(oldName)) {
            throw new RuntimeException("默认连接组不能重命名");
        }
        if (DEFAULT_GROUP.equals(newName)) {
            throw new RuntimeException("不能重命名为默认连接组");
        }
        DbGroup oldGroup = dbGroupMapper.findByName(oldName);
        if (oldGroup == null) {
            throw new RuntimeException("连接组【" + oldName + "】不存在");
        }
        DbGroup exists = dbGroupMapper.findByNameIgnoreCase(newName);
        if (exists != null && !ObjectUtil.equals(exists.getId(), oldGroup.getId())) {
            throw new RuntimeException("连接组【" + newName + "】已存在");
        }
        // 连接以 group_id 关联，重命名组无需修改 db_source
        dbGroupMapper.updateName(oldGroup.getId(), newName);
    }

    @Override
    @Transactional(rollbackFor = RuntimeException.class)
    public void deleteGroup(String name) {
        if (StrUtil.isBlank(name) || DEFAULT_GROUP.equals(name)) {
            throw new RuntimeException("默认连接组不能删除");
        }
        DbGroup group = dbGroupMapper.findByName(name);
        if (group == null) {
            throw new RuntimeException("连接组【" + name + "】不存在");
        }

        // 组内连接移入默认连接组，避免连接丢失
        dbSourceService.moveSourceToNewGroup(group.getId(), getDefaultGroup().getId());
        this.removeById(group.getId());
    }

    @Override
    public DbGroupVO defaultGroup() {
        return this.objectConversion(getDefaultGroup());
    }

    private DbGroup getDefaultGroup() {
        return dbGroupMapper.findByName(DEFAULT_GROUP);
    }

}
