package cn.darkjrong.mybatis.generator.common.pojo.vo;

import lombok.Data;

/**
 * <p>
 * 数据库连接组 实体类
 * </p>
 *
 * @author Rong.Jia
 */
@Data
public class DbGroupVO {

    /**
     * 主键
     */
    private Long id;

    /**
     * 连接组名称
     */
    private String name;

    /**
     * 排序
     */
    private Integer sort;

    /**
     * 父连接组ID，0 表示顶级组
     */
    private Long parentId;

}
