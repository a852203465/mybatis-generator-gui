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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
        String groupName = StrUtil.isBlank(name) ? DEFAULT_GROUP : name.trim();
        if (DEFAULT_GROUP.equals(groupName)) {
            return this.objectConversion(getDefaultGroup());
        }
        DbGroup group = dbGroupMapper.findByNameIgnoreCase(groupName);
        if (ObjectUtil.isNotNull(group)) {
            return this.objectConversion(group);
        }
        if (!createIfAbsent) {
            return this.objectConversion(getDefaultGroup());
        }
        long id = insertGroup(groupName, 0L);
        return this.objectConversion(dbGroupMapper.findById(id));
    }

    @Override
    public DbGroupVO resolveGroupId(Long groupId) {
        DbGroup dbGroup = dbGroupMapper.findById(groupId);
        if (ObjectUtil.isNull(dbGroup)) {
            dbGroup = getDefaultGroup();
        }
        return this.objectConversion(dbGroup);
    }

    @Override
    public void saveGroup(String name) {
        saveGroup(name, 0L);
    }

    @Override
    public long saveGroup(String name, Long parentId) {
        String groupName = normalizeName(name);
        if (DEFAULT_GROUP.equals(groupName)) {
            throw new RuntimeException("默认连接组已存在");
        }
        long normalizedParentId = normalizeParentId(parentId);
        if (normalizedParentId > 0 && dbGroupMapper.findById(normalizedParentId) == null) {
            throw new RuntimeException("父连接组不存在");
        }
        if (dbGroupMapper.findByNameIgnoreCaseAndParent(groupName, normalizedParentId) != null) {
            throw new RuntimeException("同级下连接组【" + groupName + "】已存在");
        }
        return insertGroup(groupName, normalizedParentId);
    }

    @Override
    public void renameGroup(String oldName, String newName) {
        if (StrUtil.isBlank(oldName) || DEFAULT_GROUP.equals(oldName)) {
            throw new RuntimeException("默认连接组不能重命名");
        }
        DbGroup oldGroup = dbGroupMapper.findByName(oldName);
        if (oldGroup == null) {
            throw new RuntimeException("连接组【" + oldName + "】不存在");
        }
        renameGroup(oldGroup.getId(), newName);
    }

    @Override
    public void renameGroup(Long groupId, String newName) {
        DbGroup group = dbGroupMapper.findById(groupId);
        if (group == null) {
            throw new RuntimeException("连接组不存在");
        }
        if (isDefaultGroup(group)) {
            throw new RuntimeException("默认连接组不能重命名");
        }
        String target = normalizeName(newName);
        if (DEFAULT_GROUP.equals(target)) {
            throw new RuntimeException("不能重命名为默认连接组");
        }
        DbGroup exists = dbGroupMapper.findByNameIgnoreCaseAndParent(target, normalizeParentId(group.getParentId()));
        if (exists != null && !ObjectUtil.equals(exists.getId(), group.getId())) {
            throw new RuntimeException("同级下连接组【" + target + "】已存在");
        }
        // 连接以 group_id 关联，重命名组无需修改 db_source
        dbGroupMapper.updateName(group.getId(), target);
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
        deleteGroup(group.getId());
    }

    @Override
    @Transactional(rollbackFor = RuntimeException.class)
    public void deleteGroup(Long groupId) {
        DbGroup group = dbGroupMapper.findById(groupId);
        if (group == null) {
            throw new RuntimeException("连接组不存在");
        }
        if (isDefaultGroup(group)) {
            throw new RuntimeException("默认连接组不能删除");
        }
        long parentId = normalizeParentId(group.getParentId());
        if (parentId > 0 && dbGroupMapper.findById(parentId) == null) {
            parentId = 0L;
        }
        long fallbackGroupId = parentId > 0 ? parentId : getDefaultGroup().getId();
        // 子组与直属连接上移一级，不级联删除
        dbGroupMapper.updateChildrenParentId(groupId, parentId);
        dbSourceService.moveSourceToNewGroup(groupId, fallbackGroupId);
        dbGroupMapper.deleteById(groupId);
    }

    @Override
    @Transactional(rollbackFor = RuntimeException.class)
    public void moveGroup(Long groupId, Long newParentId) {
        DbGroup group = dbGroupMapper.findById(groupId);
        if (group == null) {
            throw new RuntimeException("连接组不存在");
        }
        if (isDefaultGroup(group)) {
            throw new RuntimeException("默认连接组不能移动");
        }
        long targetParentId = normalizeParentId(newParentId);
        if (targetParentId == group.getId() || isDescendant(group.getId(), targetParentId)) {
            throw new RuntimeException("不能将连接组移动到自身或其子组下");
        }
        if (targetParentId > 0 && dbGroupMapper.findById(targetParentId) == null) {
            throw new RuntimeException("目标连接组不存在");
        }
        DbGroup exists = dbGroupMapper.findByNameIgnoreCaseAndParent(group.getName(), targetParentId);
        if (exists != null && !ObjectUtil.equals(exists.getId(), group.getId())) {
            throw new RuntimeException("目标组下已存在同名连接组【" + group.getName() + "】");
        }
        dbGroupMapper.updateParentId(group.getId(), targetParentId);
    }

    @Override
    public boolean isDescendant(Long ancestorId, Long groupId) {
        if (ancestorId == null || groupId == null || ancestorId <= 0 || groupId <= 0) {
            return false;
        }
        Set<Long> visited = new HashSet<>();
        Long currentId = groupId;
        while (currentId != null && currentId > 0 && visited.add(currentId)) {
            if (ancestorId.equals(currentId)) {
                return false;
            }
            DbGroup current = dbGroupMapper.findById(currentId);
            if (current == null) {
                return false;
            }
            currentId = normalizeParentId(current.getParentId());
            if (ancestorId.equals(currentId)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public String findGroupPath(Long groupId) {
        DbGroup group = dbGroupMapper.findById(groupId);
        if (group == null) {
            return DEFAULT_GROUP;
        }
        List<String> names = new java.util.ArrayList<>();
        Set<Long> visited = new HashSet<>();
        DbGroup current = group;
        while (current != null && visited.add(current.getId())) {
            names.add(current.getName());
            long parentId = normalizeParentId(current.getParentId());
            current = parentId > 0 ? dbGroupMapper.findById(parentId) : null;
        }
        Collections.reverse(names);
        return String.join(" / ", names);
    }

    @Override
    public Map<Long, String> findGroupPaths() {
        Map<Long, String> paths = new LinkedHashMap<>();
        for (DbGroup group : dbGroupMapper.findAll()) {
            paths.put(group.getId(), findGroupPath(group.getId()));
        }
        return paths;
    }

    @Override
    public DbGroupVO defaultGroup() {
        return this.objectConversion(getDefaultGroup());
    }

    private long insertGroup(String name, Long parentId) {
        long id = IdUtil.getSnowflakeNextId();
        DbGroup group = new DbGroup();
        group.setId(id);
        group.setName(name);
        group.setParentId(normalizeParentId(parentId));
        group.setSort(1);
        dbGroupMapper.insert(group);
        return id;
    }

    private String normalizeName(String name) {
        if (StrUtil.isBlank(name)) {
            throw new RuntimeException("连接组名称不能为空");
        }
        return name.trim();
    }

    private long normalizeParentId(Long parentId) {
        return ObjectUtil.isNull(parentId) || parentId <= 0 ? 0L : parentId;
    }

    private boolean isDefaultGroup(DbGroup group) {
        return group != null && (DEFAULT_GROUP.equals(group.getName()) || ObjectUtil.equals(group.getId(), 1L));
    }

    private DbGroup getDefaultGroup() {
        DbGroup group = dbGroupMapper.findByName(DEFAULT_GROUP);
        if (group == null) {
            group = dbGroupMapper.findById(1L);
        }
        return group;
    }

}
