package cn.darkjrong.mybatis.generator.controller;

import cn.darkjrong.mybatis.generator.codegen.CodeGenParam;
import cn.darkjrong.mybatis.generator.codegen.CodeGenUtils;
import cn.darkjrong.mybatis.generator.codegen.DbType;
import cn.darkjrong.mybatis.generator.common.domain.*;
import cn.darkjrong.mybatis.generator.common.enums.ColumnType;
import cn.darkjrong.mybatis.generator.common.enums.FXMLPage;
import cn.darkjrong.mybatis.generator.common.pojo.dto.GeneratorConfigInfoDTO;
import cn.darkjrong.mybatis.generator.common.utils.AlertUtils;
import cn.darkjrong.mybatis.generator.common.utils.PathConfigUtils;
import cn.darkjrong.mybatis.generator.controller.base.BaseFxController;
import cn.darkjrong.mybatis.generator.factory.converts.names.NameConvert;
import cn.darkjrong.mybatis.generator.factory.converts.types.TypeConverts;
import cn.darkjrong.mybatis.generator.factory.meta.DatabaseMetaFactory;
import cn.darkjrong.mybatis.generator.service.GeneratorConfigInfoService;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.db.meta.Column;
import com.alibaba.fastjson.JSON;
import com.baomidou.mybatisplus.generator.config.rules.NamingStrategy;
import com.github.spring.boot.javafx.stereotype.ViewController;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.control.cell.TextFieldTableCell;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;

import java.awt.Desktop;
import java.io.File;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.*;

/**
 * 生成操作控制器
 *
 * @author Rong.Jia
 * @date 2025/01/24
 */
@Slf4j
@ViewController
public class GeneratorControlsController extends BaseFxController {

    @FXML
    private TextField mapperXmlFolderField;
    @FXML
    private CheckBox voCheckBox;
    @FXML
    private CheckBox dtoCheckBox;
    @FXML
    private CheckBox queryCheckBox;
    @FXML
    private CheckBox serviceCheckBox;
    @FXML
    private TextField mapperFolderField;
    @FXML
    private TextField entityFolderField;
    @FXML
    private TextField javaTargetProject;
    @FXML
    private TextField parentFolderField;
    @FXML
    private TextField mappingTargetProject;
    @FXML
    private TextField mapperNameField;
    @FXML
    private TextField projectFolderField;

    @FXML
    private TreeView<String> projectDirTreeView;

    @FXML
    private TextField dtoPathField;
    @FXML
    private TextField servicePathField;
    @FXML
    private TextField voPathField;
    @FXML
    private TextField queryPathField;

    @FXML
    private Button dtoBrowseButton;
    @FXML
    private Button serviceBrowseButton;
    @FXML
    private Button voBrowseButton;
    @FXML
    private Button queryBrowseButton;

    @FXML
    private CheckBox overrideXML;

    @FXML
    private CheckBox useLombokPlugin;

    @FXML
    private CheckBox useSchemaPrefix;

    @FXML
    private TextField authorField;

    @FXML
    private TableView<SelectedTable> selectedTableListView;

    @FXML
    private Label selectedCountLabel;

    @FXML
    private SplitPane treeConfigSplitPane;

    @FXML
    private VBox namingOptionsBox;
    @FXML
    private VBox namingSection;
    @FXML
    private VBox optionsSection;
    @FXML
    private FlowPane optionsFlowPane;
    @FXML
    private ScrollPane formScrollPane;

    @FXML
    private TableColumn<SelectedTable, String> tableNameColumn;
    @FXML
    private TableColumn<SelectedTable, String> tablePrefixNameColumn;
    @FXML
    private TableColumn<SelectedTable, String> tableClassNameColumn;
    @FXML
    private TableColumn<SelectedTable, String> tableKeyColumn;

    @FXML
    private TableColumn<SelectedTable, Void> tableActionsColumn;

    @Autowired
    private NameConvert nameConvert;

    @Autowired
    private DatabaseMetaFactory databaseMetaFactory;

    @Autowired
    private GeneratorConfigInfoService generatorConfigInfoService;

    private Set<SelectedTable> selectedTables = new HashSet<>();

    private final Map<TextField, PathConfigUtils.TargetKind> pathFieldKinds = new HashMap<>();
    private final Map<PathConfigUtils.TargetKind, TextField> pathKindFields = new HashMap<>();
    /** 记录输入框获焦时的文本，失焦时仅在内容确有变化才回显到目录树 */
    private final Map<TextField, String> focusStartValues = new HashMap<>();
    /** 仅记录被用户编辑或通过浏览选择过的输入框，其余初始化值不预显到目录树 */
    private final Set<TextField> echoedFields = new LinkedHashSet<>();
    private TextField activePathField;
    private boolean syncingPathValue;

    /** 并列展示「命名 / 生成选项」的容器（5:5 等分） */
    private final HBox namingOptionsRow = new HBox(12.0);
    /** 命名与生成选项之间的分隔线：并列时为竖线，上下排列时为横线（与生成物目录 / 命名之间一致） */
    private Separator namingOptionsSeparator;
    private Boolean namingOptionsParallel;

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        tableNameColumn.setCellValueFactory(new PropertyValueFactory<>("tableName"));
        tablePrefixNameColumn.setCellValueFactory(new PropertyValueFactory<>("tablePrefix"));
        tableClassNameColumn.setCellValueFactory(new PropertyValueFactory<>("className"));
        tableKeyColumn.setCellValueFactory(new PropertyValueFactory<>("pkName"));

        tablePrefixNameColumn.setCellFactory(TextFieldTableCell.forTableColumn());
        tablePrefixNameColumn.setOnEditCommit(event -> {
            SelectedTable selectedTable = event.getTableView().getItems().get(event.getTablePosition().getRow());
            String newValue = event.getNewValue();
            selectedTable.setTablePrefix(newValue);
            if (StrUtil.isNotBlank(newValue)) {
                String className = StrUtil.removePrefix(selectedTable.getTableName(), newValue);
                selectedTable.setClassName(StrUtil.upperFirst(StrUtil.toCamelCase(className)));
            } else {
                selectedTable.setClassName(StrUtil.upperFirst(StrUtil.toCamelCase(selectedTable.getTableName())));
            }
            selectedTableListView.refresh();
        });

        tableKeyColumn.setCellFactory(TextFieldTableCell.forTableColumn());
        tableKeyColumn.setOnEditCommit(event -> {
            event.getTableView().getItems().get(event.getTablePosition().getRow()).setPkName(event.getNewValue());
        });

        tableActionsColumn.setCellFactory(column -> {
            return new TableCell<SelectedTable, Void>() {
                private final Button editButton = new Button("定制列");
                private final Button deleteButton = new Button("删除");
                private final HBox hBox = new HBox(editButton, deleteButton);
                { // 初始化块，用于设置按钮事件处理程序和样式等
                    setAlignment(Pos.CENTER);
                    hBox.setAlignment(Pos.CENTER);
                    hBox.setSpacing(10); // 设置按钮之间的间距
                    editButton.setOnAction(event -> handleEditAction(getIndex(), getTableView()));
                    deleteButton.setOnAction(event -> handleDeleteAction(getIndex(), getTableView()));
                }
                @Override
                protected void updateItem(Void item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty) {
                        setGraphic(null);
                    } else {
                        setGraphic(hBox); // 设置单元格的图形为HBox，包含按钮
                    }
                }
            };
        });

        initPathConfig();
        initWorkspaceView();
    }

    private void initWorkspaceView() {
        // 项目目录树宽度由分隔条拖动决定，窗口缩放时保持拖动后的宽度
        if (treeConfigSplitPane != null && !treeConfigSplitPane.getItems().isEmpty()) {
            SplitPane.setResizableWithParent(treeConfigSplitPane.getItems().get(0), false);
            treeConfigSplitPane.setDividerPositions(0.38);
        }
        // 命名与生成选项：宽屏 5:5 并列（HBox hgrow 均分），窄屏自动折为上下两行
        if (formScrollPane != null && namingOptionsBox != null && namingSection != null && optionsSection != null) {
            // Toolkit 就绪后再创建 Separator（Control 子类不能在字段初始化阶段创建）
            namingOptionsSeparator = new Separator(Orientation.VERTICAL);
            namingOptionsRow.setAlignment(Pos.TOP_LEFT);
            HBox.setHgrow(namingSection, Priority.ALWAYS);
            HBox.setHgrow(optionsSection, Priority.ALWAYS);
            namingSection.setPrefWidth(1.0);
            optionsSection.setPrefWidth(1.0);
            formScrollPane.viewportBoundsProperty().addListener((obs, oldBounds, newBounds) -> {
                double available = Math.max(200.0, newBounds.getWidth() - 4.0);
                boolean parallel = available >= 560.0;
                if (!Objects.equals(parallel, namingOptionsParallel)) {
                    namingOptionsParallel = parallel;
                    if (parallel) {
                        namingOptionsSeparator.setOrientation(Orientation.VERTICAL);
                        namingOptionsSeparator.setPadding(new Insets(0, 2, 0, 2));
                        namingOptionsBox.getChildren().setAll(namingOptionsRow);
                        namingOptionsRow.getChildren().setAll(namingSection, namingOptionsSeparator, optionsSection);
                    } else {
                        namingOptionsRow.getChildren().clear();
                        namingOptionsSeparator.setOrientation(Orientation.HORIZONTAL);
                        namingOptionsSeparator.setPadding(new Insets(2, 0, 2, 0));
                        namingOptionsBox.getChildren().setAll(namingSection, namingOptionsSeparator, optionsSection);
                    }
                }
                if (optionsFlowPane != null) {
                    double sectionWidth = parallel ? (available - 28.0) / 2.0 : available;
                    optionsFlowPane.setPrefWrapLength(Math.max(200.0, sectionWidth - 2.0));
                }
            });
        }
        // 空表占位提示
        Label title = new Label("还没有选择数据表");
        title.getStyleClass().add("empty-title");
        Label hint = new Label("从左侧数据库树双击表名添加，或点击下方按钮快速选择");
        hint.getStyleClass().add("empty-hint");
        hint.setWrapText(true);
        Button link = new Button("前往选择表 →");
        link.getStyleClass().add("empty-link");
        link.setOnAction(event -> showSelectTableHint());
        VBox placeholder = new VBox(6, title, hint, link);
        placeholder.setAlignment(Pos.CENTER);
        placeholder.getStyleClass().add("empty-placeholder");
        selectedTableListView.setPlaceholder(placeholder);
        updateSelectedCount();
    }

    private void updateSelectedCount() {
        if (selectedCountLabel != null) {
            int size = selectedTableListView.getItems() == null ? 0 : selectedTableListView.getItems().size();
            selectedCountLabel.setText(String.valueOf(size));
        }
    }

    @FXML
    public void clearSelectedTables() {
        selectedTables.clear();
        selectedTableListView.getItems().clear();
        updateSelectedCount();
    }

    @FXML
    public void showSelectTableHint() {
        AlertUtils.showInfoAlert("请在左侧数据源树中展开连接，双击表名即可添加到已选列表");
    }

    @FXML
    public void expandAllTree() {
        expandTree(projectDirTreeView.getRoot(), true);
    }

    @FXML
    public void collapseAllTree() {
        TreeItem<String> root = projectDirTreeView.getRoot();
        if (root != null) {
            root.setExpanded(false);
            expandTree(root, false);
        }
    }

    private void expandTree(TreeItem<String> item, boolean expanded) {
        if (item == null) {
            return;
        }
        item.setExpanded(expanded);
        for (TreeItem<String> child : item.getChildren()) {
            expandTree(child, expanded);
        }
    }

    private void initPathConfig() {
        registerPathField(javaTargetProject, PathConfigUtils.TargetKind.JAVA_SOURCE);
        registerPathField(mappingTargetProject, PathConfigUtils.TargetKind.JAVA_RESOURCE);
        registerPathField(parentFolderField, PathConfigUtils.TargetKind.PARENT);
        registerPathField(entityFolderField, PathConfigUtils.TargetKind.ENTITY);
        registerPathField(mapperFolderField, PathConfigUtils.TargetKind.MAPPER);
        registerPathField(mapperXmlFolderField, PathConfigUtils.TargetKind.MAPPER_XML);
        registerPathField(dtoPathField, PathConfigUtils.TargetKind.DTO);
        registerPathField(servicePathField, PathConfigUtils.TargetKind.SERVICE);
        registerPathField(voPathField, PathConfigUtils.TargetKind.VO);
        registerPathField(queryPathField, PathConfigUtils.TargetKind.QUERY);

        bindGenerationRow(dtoCheckBox, dtoPathField, dtoBrowseButton);
        bindGenerationRow(serviceCheckBox, servicePathField, serviceBrowseButton);
        bindGenerationRow(voCheckBox, voPathField, voBrowseButton);
        bindGenerationRow(queryCheckBox, queryPathField, queryBrowseButton);

        setActiveField(parentFolderField);

        // 项目目录变更时恢复各路径/包名默认值，并清空回显；只有点击目录名（图标/文字区域）才回填
        projectFolderField.textProperty().addListener((observable, oldValue, newValue) -> {
            resetPathFields();
            PathConfigUtils.buildProjectTree(projectDirTreeView, newValue, this::onDirectoryNameClick);
            refreshTreeEcho(null);
        });
        if (StrUtil.isNotBlank(projectFolderField.getText())) {
            PathConfigUtils.buildProjectTree(projectDirTreeView, projectFolderField.getText(), this::onDirectoryNameClick);
        }
    }

    private void registerPathField(TextField field, PathConfigUtils.TargetKind kind) {
        pathFieldKinds.put(field, kind);
        pathKindFields.put(kind, field);
        field.focusedProperty().addListener((observable, oldValue, newValue) -> {
            if (field.isDisabled() || syncingPathValue) {
                return;
            }
            if (Boolean.TRUE.equals(newValue)) {
                setActiveField(field);
                focusStartValues.put(field, field.getText());
            } else {
                String before = focusStartValues.remove(field);
                if (before != null && !Objects.equals(before, field.getText())) {
                    echoedFields.add(field);
                    refreshTreeEcho(field);
                }
            }
        });
    }

    /**
     * 将已编辑/浏览选择过的输入框回显到目录树：补齐对应目录、标记配置项路径并滚动定位
     */
    private void refreshTreeEcho(TextField changedField) {
        String projectDir = projectFolderField.getText();
        if (StrUtil.isBlank(projectDir) || projectDirTreeView.getRoot() == null) {
            return;
        }
        PathConfigUtils.clearConfiguredMarks(projectDirTreeView);
        TreeItem<String> focusItem = null;
        for (TextField field : echoedFields) {
            if (field.isDisabled()) {
                continue;
            }
            Path target = PathConfigUtils.resolveFieldPath(field.getText(), pathFieldKinds.get(field), projectDir,
                    javaTargetProject.getText(), mappingTargetProject.getText(), parentFolderField.getText());
            if (target == null) {
                continue;
            }
            TreeItem<String> item = PathConfigUtils.ensurePath(projectDirTreeView, target, true);
            if (item != null && field == changedField) {
                focusItem = item;
            }
        }
        projectDirTreeView.refresh();
        if (focusItem != null) {
            int row = projectDirTreeView.getRow(focusItem);
            if (row >= 0) {
                projectDirTreeView.scrollTo(row);
            }
        }
    }

    private void bindGenerationRow(CheckBox checkBox, TextField field, Button browseButton) {
        field.disableProperty().bind(checkBox.selectedProperty().not());
        browseButton.disableProperty().bind(checkBox.selectedProperty().not());
    }

    private void setActiveField(TextField field) {
        if (activePathField != null) {
            activePathField.setStyle("");
        }
        activePathField = field;
        if (activePathField != null) {
            activePathField.setStyle("-fx-border-color: -fx-accent; -fx-border-width: 1.5;");
        }
    }

    @FXML
    public void markActiveField(MouseEvent event) {
        if (event.getSource() instanceof TextField) {
            TextField field = (TextField) event.getSource();
            if (!field.isDisabled()) {
                setActiveField(field);
            }
        }
    }

    @FXML
    public void browsePath(javafx.event.ActionEvent event) {
        Object source = event.getSource();
        if (!(source instanceof Button)) {
            return;
        }
        Object userData = ((Button) source).getUserData();
        if (!(userData instanceof String)) {
            return;
        }
        PathConfigUtils.TargetKind kind = PathConfigUtils.TargetKind.valueOf((String) userData);
        TextField target = pathKindFields.get(kind);
        DirectoryChooser directoryChooser = new DirectoryChooser();
        directoryChooser.setTitle("选择" + kind.name());
        String initialDir = initialDirFor(kind);
        if (StrUtil.isNotBlank(initialDir) && Files.isDirectory(Paths.get(initialDir))) {
            directoryChooser.setInitialDirectory(new File(initialDir));
        }
        File selectedFolder = directoryChooser.showDialog(getPrimaryStage());
        if (selectedFolder != null) {
            applySelectedDir(selectedFolder.getAbsolutePath(), kind, target);
        }
    }

    private void onDirectoryNameClick(String absoluteDir) {
        if (syncingPathValue || activePathField == null || activePathField.isDisabled()) {
            return;
        }
        PathConfigUtils.TargetKind kind = pathFieldKinds.get(activePathField);
        if (kind != null) {
            applySelectedDir(absoluteDir, kind, activePathField);
        }
    }

    private void applySelectedDir(String absoluteDir, PathConfigUtils.TargetKind kind, TextField target) {
        try {
            String value = PathConfigUtils.resolveValue(absoluteDir, kind,
                    projectFolderField.getText(), javaTargetProject.getText(),
                    mappingTargetProject.getText(), parentFolderField.getText());
            syncingPathValue = true;
            try {
                target.setText(value);
            } finally {
                syncingPathValue = false;
            }
            echoedFields.add(target);
            refreshTreeEcho(target);
        } catch (IllegalArgumentException e) {
            AlertUtils.showWarnAlert(e.getMessage());
        }
    }

    private String initialDirFor(PathConfigUtils.TargetKind kind) {
        String project = projectFolderField.getText();
        if (StrUtil.isBlank(project)) {
            return "";
        }
        Path projectPath = Paths.get(project).toAbsolutePath().normalize();
        if (kind == PathConfigUtils.TargetKind.JAVA_SOURCE
                || kind == PathConfigUtils.TargetKind.JAVA_RESOURCE) {
            return projectPath.toString();
        }
        String javaSrc = StrUtil.isBlank(javaTargetProject.getText()) ? "src/main/java" : javaTargetProject.getText();
        Path javaBase = projectPath.resolve(javaSrc).normalize();
        if (kind == PathConfigUtils.TargetKind.PARENT) {
            return javaBase.toString();
        }
        String resourceDir = StrUtil.isBlank(mappingTargetProject.getText()) ? "src/main/resources" : mappingTargetProject.getText();
        if (kind == PathConfigUtils.TargetKind.MAPPER_XML) {
            return projectPath.resolve(resourceDir).normalize().toString();
        }
        if (StrUtil.isNotBlank(parentFolderField.getText())) {
            return javaBase.resolve(parentFolderField.getText().replace('.', File.separatorChar)).normalize().toString();
        }
        return javaBase.toString();
    }

    @FXML
    public void resetPathConfig() {
        resetPathFields();
        projectDirTreeView.getSelectionModel().clearSelection();
        refreshTreeEcho(null);
    }

    /**
     * 恢复各路径/包名输入框默认值，并清除待回显与已回显状态
     */
    private void resetPathFields() {
        focusStartValues.clear();
        syncingPathValue = true;
        try {
            javaTargetProject.setText("src/main/java");
            mappingTargetProject.setText("src/main/resources");
            parentFolderField.setText("");
            entityFolderField.setText("common.pojo.entity");
            mapperFolderField.setText("mapper");
            mapperXmlFolderField.setText("mappers");
            dtoPathField.setText("common.pojo.dto");
            servicePathField.setText("service");
            voPathField.setText("common.pojo.vo");
            queryPathField.setText("common.pojo.query");
            mapperNameField.setText("Mapper");
        } finally {
            syncingPathValue = false;
        }
        echoedFields.clear();
    }

    @FXML
    public void chooseProjectFolder() {
        DirectoryChooser directoryChooser = new DirectoryChooser();
        File selectedFolder = directoryChooser.showDialog(getPrimaryStage());
        if (selectedFolder != null) {
            projectFolderField.setText(selectedFolder.getAbsolutePath());
        }
    }

    @FXML
    public void generateCode() {
        if (CollectionUtil.isEmpty(selectedTables)) {
            AlertUtils.showWarnAlert("请先在左侧选择数据库表");
            return;
        }
        if (!validateConfig()) return;
        try {
            for (SelectedTable selectedTable : selectedTables) {
                CodeGenParam param = new CodeGenParam();
                DataSource selectedDatabaseConfig = selectedTable.getSelectedDataSource();

                param.setProjectPath(projectFolderField.getText());
                param.setDbType(DbType.valueOf(selectedDatabaseConfig.getDbType().name()));
                param.setDatabase(selectedDatabaseConfig.getDatabaseName());
                param.setSchema(selectedDatabaseConfig.getSchemaName());
                param.setUsername(selectedDatabaseConfig.getUsername());
                param.setPassword(selectedDatabaseConfig.getPassword());
                param.setHost(selectedDatabaseConfig.getIp());
                param.setPort(selectedDatabaseConfig.getPort());
                param.setAuthor(authorField.getText());
                param.setEnableSchema(useSchemaPrefix.isSelected());
                param.setTablePrefix(selectedTable.getTablePrefix());
                param.setTableName(selectedTable.getTableName());
                param.setJavaSourcePath(javaTargetProject.getText());
                param.setParentPath(parentFolderField.getText());
                param.setEntityPath(entityFolderField.getText());
                param.setMapperPath(mapperFolderField.getText());
                param.setMapperSuffixName(mapperNameField.getText());
                param.setJavaResourcePath(mappingTargetProject.getText());
                param.setMapperXmlPath(mapperXmlFolderField.getText());
                param.setEnableLombok(useLombokPlugin.isSelected());
                param.setFileOverride(overrideXML.isSelected());
                param.setGenBaseService(serviceCheckBox.isSelected());
                param.setColumnOverrides(selectedTable.getColumnOverride());
                param.setIgnoredColumns(selectedTable.getIgnoredColumn());
                param.setColumnNameStrategy(selectedTable.getColumnNameStrategy());
                if (voCheckBox.isSelected()) {
                    param.setVoPath(voPathField.getText());
                }
                if (dtoCheckBox.isSelected()) {
                    param.setDtoPath(dtoPathField.getText());
                }
                if (queryCheckBox.isSelected()) {
                    param.setFilterDtoPath(dtoPathField.getText());
                    param.setQueryPath(queryPathField.getText());
                }
                if (serviceCheckBox.isSelected()) {
                    param.setServicePath(servicePathField.getText());
                }
                CodeGenUtils.codeGen(param);
            }
            selectedTableListView.getItems().clear();
            selectedTables.clear();
            updateSelectedCount();
            projectFolderField.clear();
            parentFolderField.clear();
            AlertUtils.showInfoAlert("生成成功");
        } catch (Exception e) {
            log.error(String.format("代码生成异常 【{}】", e.getMessage()), e);
            AlertUtils.showErrorAlert(e.getMessage());
        }
    }

    private Boolean validateConfig() {
        String projectFolder = projectFolderField.getText();
        if (StrUtil.isEmpty(projectFolder))  {
            AlertUtils.showErrorAlert("项目路径不能为空");
            return Boolean.FALSE;
        }
        if (StringUtils.isAnyEmpty(entityFolderField.getText(), mapperFolderField.getText(), mapperXmlFolderField.getText())) {
            AlertUtils.showErrorAlert("包名不能为空");
            return Boolean.FALSE;
        }
        return Boolean.TRUE;
    }

    @FXML
    public void saveGeneratorConfig() {
        TextInputDialog dialog = new TextInputDialog("");
        dialog.setTitle("保存当前配置");
        dialog.setContentText("请输入配置名称");
        Optional<String> result = dialog.showAndWait();
        if (result.isPresent()) {
            String name = result.get();
            if (StrUtil.isEmpty(name)) {
                AlertUtils.showErrorAlert("名称不能为空");
                return;
            }
            log.info("user choose name: {}", name);
            try {
                String projectFolder = projectFolderField.getText();
                String author = authorField.getText();
                Integer useSchema = useSchemaPrefix.isSelected() ? 1 : 0;
                String javaSourcePath = javaTargetProject.getText();
                String parentFolder = parentFolderField.getText();
                String entityFolder = entityFolderField.getText();
                String mapperFolder = mapperFolderField.getText();
                String mapperSuffixName = mapperNameField.getText();
                String javaResourcePath = mappingTargetProject.getText();
                String mapperXmlPath = mapperXmlFolderField.getText();
                Integer useLombok = useLombokPlugin.isSelected() ? 1 : 0;
                Integer overrideXml = overrideXML.isSelected() ? 1 : 0;
                Integer genBaseService = serviceCheckBox.isSelected() ? 1 : 0;
                Integer genVo = voCheckBox.isSelected() ? 1 : 0;
                Integer genDto = dtoCheckBox.isSelected() ? 1 : 0;
                Integer genQuery = queryCheckBox.isSelected() ? 1 : 0;

                GeneratorConfigInfoDTO generatorConfigInfoDTO = new GeneratorConfigInfoDTO();
                generatorConfigInfoDTO.setName(name);
                generatorConfigInfoDTO.setProjectPath(projectFolder);
                generatorConfigInfoDTO.setAuthor(author);
                generatorConfigInfoDTO.setJavaSourcePath(javaSourcePath);
                generatorConfigInfoDTO.setParentPath(parentFolder);
                generatorConfigInfoDTO.setEntityPackage(entityFolder);
                generatorConfigInfoDTO.setMapperPackage(mapperFolder);
                generatorConfigInfoDTO.setMapperSuffixName(mapperSuffixName);
                generatorConfigInfoDTO.setJavaResourcePath(javaResourcePath);
                generatorConfigInfoDTO.setMapperXmlPath(mapperXmlPath);
                generatorConfigInfoDTO.setGenVo(genVo);
                generatorConfigInfoDTO.setGenBaeService(genBaseService);
                generatorConfigInfoDTO.setGenDto(genDto);
                generatorConfigInfoDTO.setGenQuery(genQuery);
                generatorConfigInfoDTO.setDtoPath(dtoPathField.getText());
                generatorConfigInfoDTO.setServicePath(servicePathField.getText());
                generatorConfigInfoDTO.setVoPath(voPathField.getText());
                generatorConfigInfoDTO.setQueryPath(queryPathField.getText());
                generatorConfigInfoDTO.setUseLombokPlugin(useLombok);
                generatorConfigInfoDTO.setOverrideXml(overrideXml);
                generatorConfigInfoDTO.setUseSchemaPrefix(useSchema);
                generatorConfigInfoService.saveGeneratorConfigInfo(generatorConfigInfoDTO);
                AlertUtils.showErrorAlert("保存配置成功");
            } catch (Exception e) {
                log.error(String.format("保存配置失败, 【%s】", e.getMessage()), e);
                AlertUtils.showErrorAlert("保存配置失败");
            }
        }
    }

    @FXML
    public void openTargetFolder() {
        try {
            Desktop.getDesktop().browse(new File(projectFolderField.getText()).toURI());
        }catch (Exception e) {
            log.error(String.format("打开目录【%s】失败, 【%s】", projectFolderField.getText(), e.getMessage()), e);
            AlertUtils.showErrorAlert("打开目录失败，请检查目录是否填写正确" + e.getMessage());
        }
    }

    public void setField(DataSource selectedDatabaseConfig, String tableName) {
        SelectedTable selectedTable = new SelectedTable();
        selectedTable.setTableName(tableName);
        selectedTable.setUniqueCode(IdUtil.fastSimpleUUID());
        selectedTable.setClassName(StrUtil.upperFirst(StrUtil.toCamelCase(tableName)));
        selectedTable.setSelectedDataSource(selectedDatabaseConfig);
        if (selectedTables.stream().noneMatch(a -> StrUtil.equals(a.getTableName(), selectedTable.getTableName())
                        && StrUtil.equals(a.getSelectedDataSource().getJdbcUrl(), selectedDatabaseConfig.getJdbcUrl()))) {
            selectedTables.add(selectedTable);
        }
        displayTables();
    }

    private void displayTables() {
        if (CollUtil.isEmpty(selectedTables)) {
            log.error("***************** 没有选中的表跳过刷新表格 ******************");
            return;
        }
        selectedTableListView.setItems(FXCollections.observableList(CollectionUtil.newArrayList(selectedTables)));
        updateSelectedCount();
    }


    private void handleEditAction(int index, TableView<SelectedTable> table) {
        SelectedTable selectedTable = table.getItems().get(index);
        log.info("handleEditAction() selectedTable: {}", selectedTable);
        if (selectedTable == null) {
            AlertUtils.showWarnAlert("请先在左侧选择数据库表");
            return;
        }
        SelectTableColumnController selectTableColumnController = (SelectTableColumnController)showView("定制列", FXMLPage.SELECT_TABLE_COLUMN.getFxml());
        try {
            TableMeta tableMeta = databaseMetaFactory.getTableMeta(selectedTable.getSelectedDataSource(), selectedTable.getTableName());
            Map<String, Column> columns = tableMeta.getColumns();
            List<CustomTableColumn> customTableColumns = new ArrayList<>();
            columns.forEach((key, value) -> {
                CustomTableColumn customTableColumn = new CustomTableColumn();
                customTableColumn.setColumnName(value.getName());
                customTableColumn.setJdbcType(value.getTypeName());
                customTableColumn.setColumnComment(value.getComment());

                ColumnType columnType = TypeConverts.getTypeConvert(com.baomidou.mybatisplus.annotation.DbType.getDbType(selectedTable.getSelectedDataSource().getDbType().name()))
                        .processTypeConvert(value.getTypeName());
                customTableColumn.setJavaType(columnType.getPkg());
                customTableColumn.setPropertyName(nameConvert.propertyNameConvert(value.getName(),
                        NamingStrategy.underline_to_camel, null, null));
                customTableColumns.add(customTableColumn);
            });

            selectTableColumnController.setColumnList(FXCollections.observableList(customTableColumns));
            selectTableColumnController.setSelectedTable(selectedTable);
            selectTableColumnController.showDialogStage();
        } catch (Exception e) {
            log.error(String.format("【%s】设置定制列异常, 【%s】", JSON.toJSONString(selectedTable), e.getMessage()), e);
            AlertUtils.showErrorAlert(e.getMessage());
        }
    }

    private void handleDeleteAction(int index, TableView<SelectedTable> table) {
        SelectedTable selectedTable = table.getItems().get(index);
        log.info("delete selectedTable: {}", selectedTable);
        table.getItems().remove(selectedTable);
        selectedTables.removeIf(selected -> selected.equals(selectedTable));
        updateSelectedCount();
    }

    /**
     * SET 选中的表列
     *
     * @param selectedTable   所选表
     * @param columnOverrides 列覆盖
     * @param ignoredColumns  忽略列
     * @param columnNameStrategy 列名策略
     */
    public void setSelectTableColumn(SelectedTable selectedTable,
                                     List<ColumnOverride> columnOverrides,
                                     List<IgnoredColumn> ignoredColumns,
                                     NamingStrategy columnNameStrategy) {
        String uniqueCode = selectedTable.getUniqueCode();
        selectedTables.forEach(a -> {
            if (StrUtil.equals(uniqueCode, a.getUniqueCode())) {
                a.setColumnOverride(columnOverrides);
                a.setIgnoredColumn(ignoredColumns);
                a.setColumnNameStrategy(columnNameStrategy);
            }
        });
    }

    public void setGeneratorConfig(GeneratorConfig generatorConfig) {
        focusStartValues.clear();
        syncingPathValue = true;
        try {
            projectFolderField.setText(generatorConfig.getProjectPath());
            authorField.setText(generatorConfig.getAuthor());
            useSchemaPrefix.setSelected(parseBoolean(generatorConfig.getUseSchemaPrefix()));
            javaTargetProject.setText(generatorConfig.getJavaSourcePath());
            parentFolderField.setText(generatorConfig.getParentPath());
            entityFolderField.setText(defaultIfBlank(generatorConfig.getEntityPackage(), "common.pojo.entity"));
            mapperFolderField.setText(generatorConfig.getMapperPackage());
            mapperNameField.setText(generatorConfig.getMapperSuffixName());
            mappingTargetProject.setText(generatorConfig.getJavaResourcePath());
            mapperXmlFolderField.setText(generatorConfig.getMapperXmlPath());
            dtoPathField.setText(defaultIfBlank(generatorConfig.getDtoPath(), "common.pojo.dto"));
            servicePathField.setText(defaultIfBlank(generatorConfig.getServicePath(), "service"));
            voPathField.setText(defaultIfBlank(generatorConfig.getVoPath(), "common.pojo.vo"));
            queryPathField.setText(defaultIfBlank(generatorConfig.getQueryPath(), "common.pojo.query"));
            useLombokPlugin.setSelected(parseBoolean(generatorConfig.getUseLombokPlugin()));
            overrideXML.setSelected(parseBoolean(generatorConfig.getOverrideXml()));
            serviceCheckBox.setSelected(parseBoolean(generatorConfig.getGenBaeService()));
            voCheckBox.setSelected(parseBoolean(generatorConfig.getGenVo()));
            dtoCheckBox.setSelected(parseBoolean(generatorConfig.getGenDto()));
            queryCheckBox.setSelected(parseBoolean(generatorConfig.getGenQuery()));
        } finally {
            syncingPathValue = false;
        }
        echoedFields.clear();
        refreshTreeEcho(null);
    }

    private Boolean parseBoolean(Integer num) {
        return num == 1 ? Boolean.TRUE : Boolean.FALSE;
    }

    private String defaultIfBlank(String value, String defaultValue) {
        return StrUtil.isBlank(value) ? defaultValue : value;
    }



}
