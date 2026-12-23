# MyBatis Generator GUI

基于 **Spring Boot + JavaFX 8 + MyBatis-Plus Generator** 的桌面端代码生成器。通过可视化界面连接数据库、选择表和字段、配置目录与包名，一键生成后端常用代码，无需手写配置文件。

## 主要功能

- **多数据库支持**：MySQL、Oracle、SQL Server、PostgreSQL、SQLite，内置各数据库的 JDBC 驱动、类型映射与表元数据读取。
- **连接管理**：新建、编辑、复制、删除数据库连接，连接信息持久化到本地 SQLite。
- **多级连接组**：左侧数据库连接树采用 `db_group.parent_id` 自引用层级结构，同一连接组下可同时包含子连接组与直属连接，支持任意层级嵌套；组名后显示含所有后代的连接总数。
  - 右键空白处「添加顶级连接组 / 新建连接 / 刷新列表」，右键连接组「添加子连接组 / 新建连接 / 重命名组 / 删除组」（默认「未分组」不可重命名/删除）；删除组时子组与直属连接上移一级，不级联删除。
  - 支持拖拽分组：连接与连接组均可拖到任意目标组，拖组时自身及后代标红拒绝以防环；连接弹窗中「所属连接组」以层级路径（如 `生产环境 / 华东区`）选择，也可直接输入新名称自动创建顶级组。
- **可调整界面布局**：顶栏展示应用信息与服务状态，工作区卡片化；左侧数据库连接区默认 300px、右下项目目录树默认 55%（最小 260px），均可通过 SplitPane 分隔条拖动调宽；「配置列表」弹框按实体类展示全部字段并支持左右滚动。
- **表与字段配置**：按库/表筛选，支持表前缀、忽略字段、自定义 Java 属性名（Column Override）、Lombok、Schema 前缀、Controller REST 风格等。
- **目录与命名配置（内联面板）**：
  - 左侧为常驻的项目目录树（IDE 风格层级缩进、折叠箭头、彩色文件夹图标），自动补齐 `src/main/java`、`src/main/resources`；项目目录不存在时也可显示并点选虚拟目录。
  - 右侧统一配置 Java/资源存放目录、父级包名、实体类包名（默认 `common.pojo.entity`）、Mapper 包名与接口后缀名、XML 包名，以及 DTO / BaseService / VO / Query 四个生成物目录（勾选后才允许配置）。
  - 输入框可直接编辑，**失焦时**才将对应目录回显并高亮到目录树；也可点击「浏览」或单击目录树中的目录名回填当前激活输入框，展开/折叠箭头仅操作目录。
  - 切换项目目录或点击「恢复默认」时，所有路径/包名恢复默认值并清空回显。
- **生成物**：Entity、Mapper、Mapper XML、Controller、Service、ServiceImpl、DTO、VO、Query、FilterDTO（跟随 DTO 目录），基于 Velocity 模板；勾选「生成BaseService」时 Service/ServiceImpl 继承 `BaseService` / `BaseServiceImpl`。
- **配置持久化**：数据源与生成配置保存在本地 SQLite，支持配置列表复用。

## 技术栈

| 类别 | 版本 / 组件 |
| --- | --- |
| JDK | 1.8（JavaFX 8 内置于 Oracle JDK 8） |
| Spring Boot | 2.5.15 |
| UI | JavaFX 8、JFoenix 9.0.10、FXTrayIcon 3.3.1 |
| 代码生成 | MyBatis-Plus Generator 3.5.3.2、Velocity 2.4.1 |
| 本地存储 | SQLite（sqlite-jdbc） |
| 工具库 | Hutool 5.7.22、Fastjson 2.0.53、commons-lang3 |

## 环境要求

- **JDK 8**（项目编译与运行目标均为 Java 8，需包含 JavaFX 8，即 `jfxrt.jar`）
- Maven 3.x
- 本机需有图形桌面环境（JavaFX 应用）

## 构建与运行

### 方式一：IDE 中运行

以主类 `cn.darkjrong.mybatis.generator.MybatisGeneratorApplication` 启动（Spring Boot 初始化完成后再拉起 JavaFX 主窗口）。

### 方式二：Maven 打包后运行

```bash
mvn clean package
java -jar target/mybatis-generator-gui.jar
```

> 若本机 Maven `settings.xml` 中存在默认激活的高版本 JDK profile，导致编译出现 `-source 17` 等错误，可在打包命令中显式指定：
>
> ```bash
> mvn clean package -Dmaven.compiler.source=8 -Dmaven.compiler.target=8 -Dmaven.compiler.compilerVersion=1.8
> ```

### 方式三：构建原生安装包

项目配置了 `javafx-maven-plugin`（主类同为 `MybatisGeneratorApplication`），可在安装本机打包工具后执行：

```bash
mvn jfx:build-native
```

## 使用流程

1. **整理连接组（可选）**：在左侧数据库连接树空白处或连接组上右键添加顶级/子连接组，也可直接拖动连接或连接组到目标组调整层级；连接组右键「新建连接」会自动预选该组。
2. **新建连接**：填写数据库类型、主机、端口、库名/ Schema、账号密码，在「所属连接组」选择层级路径（或输入新组名），测试并保存。
3. **选择表**：在左侧数据库树展开目标连接，勾选需要生成的表；可进一步进入字段配置，设置忽略列和 Java 属性名覆盖。
4. **配置项目目录**：设置「项目目录」，右侧配置区自动显示项目树；按需设置存放目录、父级包名、实体类包名、Mapper/XML 包名，以及勾选需要生成的 DTO / BaseService / VO / Query 与各自目录。
5. **生成代码**：确认「接口后缀名」等命名选项及 Lombok、文件覆盖等生成选项，点击「代码生成」。

> 目录树交互说明：点击目录名（或文件夹图标）会回填到当前激活的输入框；点击展开/折叠箭头只操作目录层级，每次只展开下一层；输入框修改后需离开输入框（失焦）才回显到目录树。

## 本地数据存储

- 数据库文件：Windows 下为 `C:/mggui/mggui.db`，其他平台为运行目录下的 `mggui.db`。
- 表结构：`src/main/resources/sqls/main.sql`
  - `db_source`：保存数据库连接，通过 `group_id` 关联所属连接组。
  - `db_group`：连接组表，`parent_id` 自引用实现多级树（0 表示顶级，默认组 `id=1`「未分组」）。
  - `generator_config_info`：保存生成配置。
  - 应用启动时由 `spring.sql.init.mode=always` 与 `DbInitServiceImpl` 初始化；旧库中的 `db_source.group_name` 会自动迁移为 `group_id`，并补齐 `db_group.parent_id`，无需手动处理。
- 日志配置：`src/main/resources/logback.xml`，运行日志输出到项目根目录 `logs/`。

## 目录结构

```text
src/main/java/cn/darkjrong/mybatis/generator/
├── MybatisGeneratorApplication.java      # Spring Boot 启动入口
├── MybatisGeneratorFxApplication.java    # JavaFX 主窗口、托盘图标
├── codegen/                              # 代码生成核心（BaseCodeGenerator、ColumnOverrideNameConvert、各数据库 URL 实现）
├── common/                               # 配置、常量、枚举、领域对象、DTO/VO/Query、工具类（PathConfigUtils 等）
├── controller/                           # 各 FXML 页面控制器
├── factory/                              # 数据库元数据处理器、类型与命名转换
├── mapper/  service/                     # SQLite 本地持久化 Mapper / Service（DbGroup、DbSource、DbInit 等）
src/main/resources/
├── views/                                # FXML 界面文件
├── static/css/style.css                  # 界面样式（顶栏、卡片、分隔条、连接组树与项目目录树）
├── templates/vms/                        # Velocity 代码生成模板
├── templates/ftls/                       # FreeMarker 模板
├── mappers/                              # 本地库 Mapper XML
├── sqls/main.sql                         # SQLite 建表脚本
└── application.yml                       # 应用配置
```

## 常见问题

- **启动白屏**：Windows 下 JavaFX 8 默认 D3D9Ex 管线偶发不绘制画面。`MybatisGeneratorFxApplication.main()` 中已设置 `System.setProperty("prism.order", "sw")` 强制软件渲染；若直接以 `MybatisGeneratorFxApplication` 作为启动类，请在 VM 参数中添加 `-Dprism.order=sw`。
- **FilterDTO 目录**：FilterDTO 固定跟随 DTO 目录生成，不单独配置。
- **新增配置字段**：调整 `generator_config_info` 表结构时，注意已存在的本地库需同步补列，否则读取历史配置会报字段不存在。
- **旧库连接分组迁移**：升级后首次启动会自动给 `db_group` 补 `parent_id`、给 `db_source` 补 `group_id`，并按旧 `group_name` 建组回填；旧 `group_name` 列仅作过渡保留，不再读写。
