package cn.darkjrong.mybatis.generator.codegen;

import cn.darkjrong.mybatis.generator.common.domain.ColumnOverride;
import cn.darkjrong.mybatis.generator.common.domain.IgnoredColumn;
import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.generator.FastAutoGenerator;
import com.baomidou.mybatisplus.generator.config.DataSourceConfig;
import com.baomidou.mybatisplus.generator.config.OutputFile;
import com.baomidou.mybatisplus.generator.config.PackageConfig;
import com.baomidou.mybatisplus.generator.config.builder.ConfigBuilder;
import com.baomidou.mybatisplus.generator.config.builder.CustomFile;
import com.baomidou.mybatisplus.generator.config.builder.Service;
import com.baomidou.mybatisplus.generator.config.rules.DateType;
import com.baomidou.mybatisplus.generator.engine.VelocityTemplateEngine;
import com.xdcplus.mp.service.BaseService;
import com.xdcplus.mp.service.impl.BaseServiceImpl;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

public abstract class BaseCodeGenerator implements CodeGenerator {

    @Override
    public void codeGen(CodeGenParam param) {
        autoGenerator(param);
    }

    protected void autoGenerator(CodeGenParam param) {
        DataSourceConfig.Builder dsBuilder = new DataSourceConfig.Builder(getJdbcUrl(param), param.getUsername(), param.getPassword());
        dsBuilder.schema(param.getSchema());
        String basePath = getPath(param.getProjectPath(), param.getJavaSourcePath(), param.getParentPath());
        FastAutoGenerator.create(dsBuilder)
                .globalConfig(builder -> {
                    builder.author(param.getAuthor())
                            .disableOpenDir()
                            .dateType(DateType.SQL_PACK);
                    builder.outputDir(getPath(param.getProjectPath(), param.getJavaSourcePath()));
                })
                .packageConfig((builder) -> {
                    builder.parent(param.getParentPath());
                    Map<OutputFile, String> pathInfos = new HashMap<>();
                    pathInfos.put(OutputFile.xml, getPath(param.getProjectPath(), param.getJavaResourcePath(), param.getMapperXmlPath()));

                    if (StrUtil.isNotBlank(param.getModuleName())) {
                        builder.moduleName(param.getModuleName());
                    }
                    if (StrUtil.isNotBlank(param.getEntityPath())) {
                        builder.entity(param.getEntityPath());
                    }
                    if (StrUtil.isNotBlank(param.getMapperPath())) {
                        builder.mapper(param.getMapperPath());
                    }
                    if (StrUtil.isNotBlank(param.getServicePath())) {
                        builder.service(param.getServicePath());
                        builder.serviceImpl(param.getServicePath() + ".impl");
                    }
                    builder.pathInfo(pathInfos);
                })
                .injectionConfig(builder -> {
                    builder.beforeOutputFile((tableInfo, objectMap) -> {
                        ConfigBuilder configBuilder = (ConfigBuilder) objectMap.get("config");
                        Object packageObj = objectMap.get("package");
                        @SuppressWarnings("unchecked")
                        Map<String, Object> packageInfo = packageObj instanceof Map
                                ? new HashMap<>((Map<String, Object>) packageObj)
                                : new HashMap<String, Object>();
                        PackageConfig packageConfig = configBuilder.getPackageConfig();
                        if (StrUtil.isNotBlank(param.getDtoPath())) {
                            packageInfo.put("Dto", packageConfig.joinPackage(param.getDtoPath()));
                        }
                        if (StrUtil.isNotBlank(param.getFilterDtoPath())) {
                            packageInfo.put("FilterDTO", packageConfig.joinPackage(param.getFilterDtoPath()));
                        }
                        if (StrUtil.isNotBlank(param.getQueryPath())) {
                            packageInfo.put("Query", packageConfig.joinPackage(param.getQueryPath()));
                        }
                        if (StrUtil.isNotBlank(param.getVoPath())) {
                            packageInfo.put("Vo", packageConfig.joinPackage(param.getVoPath()));
                        }
                        objectMap.put("package", packageInfo);
                    });
                    if (StrUtil.isNotBlank(param.getDtoPath())) {
                        builder.customFile(buildCustomFile("DTO.java", "templates/vms/other/dto.java.vm",
                                getPath(basePath, param.getDtoPath()), param.getFileOverride()));
                    }
                    if (StrUtil.isNotBlank(param.getVoPath())) {
                        builder.customFile(buildCustomFile("VO.java", "templates/vms/other/vo.java.vm",
                                getPath(basePath, param.getVoPath()), param.getFileOverride()));
                    }
                    if (StrUtil.isNotBlank(param.getQueryPath())) {
                        builder.customFile(buildCustomFile("Query.java", "templates/vms/other/query.java.vm",
                                getPath(basePath, param.getQueryPath()), param.getFileOverride()));
                    }
                    if (StrUtil.isNotBlank(param.getFilterDtoPath())) {
                        builder.customFile(buildCustomFile("FilterDTO.java", "templates/vms/other/filterDTO.java.vm",
                                getPath(basePath, param.getFilterDtoPath()), param.getFileOverride()));
                    }
                })
                .templateConfig(builder -> {
                    builder.controller("templates/vms/controller.java.vm")
                            .service("templates/vms/service.java.vm")
                            .serviceImpl("templates/vms/serviceImpl.java.vm")
                            .mapper("templates/vms/mapper.java.vm")
                            .xml("templates/vms/mapper.xml.vm")
                            .entity("templates/vms/entity.java.vm");
                })
                .strategyConfig((builder) -> {
                    builder.addInclude(param.getTableName());
                    builder.addTablePrefix(param.getTablePrefix())
                            .mapperBuilder()
                            .enableBaseColumnList()
                            .enableBaseResultMap();

                    if (param.getEnableLombok()) {
                        builder.entityBuilder().enableLombok();
                    }
                    if (param.getEnableSchema()) {
                        builder.enableSchema();
                    }

                    Service.Builder serviceBuilder = builder.serviceBuilder();
                    serviceBuilder.formatServiceFileName("%sService");
                    if (param.getGenBaseService()) {
                        serviceBuilder.superServiceClass(BaseService.class)
                                .superServiceImplClass(BaseServiceImpl.class);
                    }

                    if (CollectionUtil.isNotEmpty(param.getIgnoredColumns())) {
                        String[] ignoreColumns = param.getIgnoredColumns()
                                .stream().map(IgnoredColumn::getColumnName)
                                .collect(Collectors.toList())
                                .toArray(new String[]{});
                        builder.entityBuilder().addIgnoreColumns(ignoreColumns);
                    }

                    if (CollectionUtil.isNotEmpty(param.getColumnOverrides())) {
                        builder.entityBuilder().nameConvert(new ColumnOverrideNameConvert(builder, param.getColumnOverrides()));
                    }

                    builder.mapperBuilder()
                            .formatMapperFileName("%s" + param.getMapperSuffixName());

                    builder.controllerBuilder()
                            .enableRestStyle();
                    if (param.getFileOverride()) {
                        builder.entityBuilder().enableFileOverride();
                        builder.serviceBuilder().enableFileOverride();
                        builder.mapperBuilder().enableFileOverride();
                        builder.controllerBuilder().enableFileOverride();
                    }
                })
                .templateEngine(new VelocityTemplateEngine())
                .execute();

    }

    private CustomFile buildCustomFile(String fileName, String templatePath, String dirPath, boolean fileOverride) {
        CustomFile.Builder builder = new CustomFile.Builder()
                .fileName(fileName)
                .templatePath(templatePath)
                .filePath(dirPath);
        if (fileOverride) {
            builder.enableFileOverride();
        }
        return builder.build();
    }

    protected abstract String getJdbcUrl(CodeGenParam param);

    protected String getPath(String first, String... more) {
        Path path = Paths.get(first, more);
        return StrUtil.replace(path.toString(), ".", "/");
    }

}
