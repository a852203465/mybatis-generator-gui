package cn.darkjrong.mybatis.generator.service;

/**
 * db初始化服务
 *
 * @author Rong.Jia
 * @date 2026/12/23
 */
public interface DbInitService {

    /**
     * 初始化模式
     */
    void initSchema();

    /**
     * init默认组
     */
    void initDefaultGroup();






}
