package cn.darkjrong.mybatis.generator.service.impl;

import cn.darkjrong.mybatis.generator.service.DbGroupService;
import cn.darkjrong.mybatis.generator.service.DbInitService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

import static cn.darkjrong.mybatis.generator.common.constants.Constant.DEFAULT_GROUP;

/**
 * 数据库初始化服务实现类
 *
 * @author Rong.Jia
 * @date 2026/12/23
 */
@Slf4j
@Service
public class DbInitServiceImpl implements DbInitService {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DbGroupService dbGroupService;

    @Override
    public void initSchema() {
        initGroupSchema();
        initSourceSchema();
    }

    @Override
    public void initDefaultGroup() {
        dbGroupService.findGroupIdByName(DEFAULT_GROUP, true);
    }

    private void initSourceSchema() {
        initGroupSchema();
        try {
            jdbcTemplate.execute("ALTER TABLE db_source ADD COLUMN group_id INTEGER(20)");
        } catch (DataAccessException e) {
            log.debug("db_source.group_id 已存在，跳过加列");
        }
        // 旧库兼容：若 db_source 仍存在 group_name 列，按组名映射迁移到 group_id
        try {
            List<String> legacyGroups = jdbcTemplate.queryForList(
                    "SELECT DISTINCT group_name FROM db_source WHERE group_name IS NOT NULL AND group_name <> ''",
                    String.class);
            for (String legacyName : legacyGroups) {
                dbGroupService.findGroupIdByName(legacyName, true);
            }
            jdbcTemplate.execute("UPDATE db_source SET group_id = COALESCE("
                    + "(SELECT g.id FROM db_group g WHERE g.name = db_source.group_name), 1) "
                    + "WHERE group_id IS NULL");
        } catch (DataAccessException e) {
            log.debug("旧 group_name 数据迁移跳过（可能已完成）: {}", e.getMessage());
        }
        try {
            jdbcTemplate.execute("UPDATE db_source SET group_id = 1 "
                    + "WHERE group_id IS NULL OR group_id NOT IN (SELECT id FROM db_group)");
        } catch (DataAccessException e) {
            log.warn("回填默认连接组失败: {}", e.getMessage());
        }
    }

    private void initGroupSchema() {
        try {
            jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS db_group "
                    + "(id INTEGER(20) NOT NULL PRIMARY KEY, name TEXT NOT NULL, sort INTEGER, "
                    + "parent_id INTEGER(20) DEFAULT 0)");
        } catch (DataAccessException e) {
            log.warn("初始化连接组表失败: {}", e.getMessage());
        }
        try {
            jdbcTemplate.execute("ALTER TABLE db_group ADD COLUMN parent_id INTEGER(20) DEFAULT 0");
        } catch (DataAccessException e) {
            log.debug("db_group.parent_id 已存在，跳过加列");
        }
        try {
            jdbcTemplate.execute("INSERT OR IGNORE INTO db_group (id, name, sort, parent_id) VALUES (1, '未分组', 0, 0)");
            jdbcTemplate.execute("UPDATE db_group SET parent_id = 0 WHERE parent_id IS NULL OR id = 1");
        } catch (DataAccessException e) {
            log.warn("初始化默认连接组失败: {}", e.getMessage());
        }
    }




}
