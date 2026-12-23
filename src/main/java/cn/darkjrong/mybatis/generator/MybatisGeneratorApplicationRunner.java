package cn.darkjrong.mybatis.generator;

import cn.darkjrong.mybatis.generator.service.DbInitService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class MybatisGeneratorApplicationRunner implements ApplicationRunner {

    @Autowired
    private DbInitService dbInitService;

    @Override
    public void run(ApplicationArguments args) {
        log.info("Mybatis Generator GUI Start...");
        dbInitService.initSchema();
        dbInitService.initDefaultGroup();
    }
}
