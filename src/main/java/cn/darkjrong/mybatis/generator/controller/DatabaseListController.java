package cn.darkjrong.mybatis.generator.controller;

import cn.darkjrong.mybatis.generator.common.domain.DataSource;
import cn.darkjrong.mybatis.generator.common.enums.FXMLPage;
import cn.darkjrong.mybatis.generator.common.pojo.vo.DbGroupVO;
import cn.darkjrong.mybatis.generator.common.pojo.vo.DbSourceVO;
import cn.darkjrong.mybatis.generator.common.utils.AlertUtils;
import cn.darkjrong.mybatis.generator.common.utils.DataSourceUtils;
import cn.darkjrong.mybatis.generator.controller.base.BaseFxController;
import cn.darkjrong.mybatis.generator.factory.meta.DatabaseMetaFactory;
import cn.darkjrong.mybatis.generator.service.DbGroupService;
import cn.darkjrong.mybatis.generator.service.DbSourceService;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.github.spring.boot.javafx.stereotype.ViewController;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.cell.TextFieldTreeCell;
import javafx.scene.image.ImageView;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TransferMode;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.URL;
import java.util.*;
import java.util.stream.Collectors;

import static cn.darkjrong.mybatis.generator.common.constants.Constant.DEFAULT_GROUP;
import static cn.darkjrong.mybatis.generator.common.constants.Constant.DRAG_CONNECTION_PREFIX;
import static cn.darkjrong.mybatis.generator.common.constants.Constant.DRAG_GROUP_PREFIX;

/**
 * 数据库列表控制器
 *
 * @author Rong.Jia
 * @date 2025/01/24
 */
@Slf4j
@ViewController
public class DatabaseListController extends BaseFxController {

    @FXML
    private TreeView<String> leftDBTree;

    @FXML
    public TextField filterTreeBox;

    @Autowired
    private GeneratorControlsController generatorControlsController;

    @Autowired
    private DatabaseMetaFactory databaseMetaFactory;

    @Autowired
    private DbSourceService dbSourceService;

    @Autowired
    private DbGroupService dbGroupService;

    /** 从连接组右键「新建连接」进入时，预选的所属连接组ID */
    private Long pendingGroupId;

    /** 当前正在拖动的数据源连接 */
    private DataSource draggingConnection;

    /** 当前正在拖动的连接组ID */
    private Long draggingGroupId;

    /** 拖动连接组时不可放置的目标组集合（自身及其所有后代） */
    private Set<Long> forbiddenDropTargets = Collections.emptySet();

    /** 折叠的连接组ID集合，重建树后恢复展开状态 */
    private final Set<Long> collapsedGroupIds = new HashSet<>();

    private enum NodeKind { BLANK, GROUP, CONNECTION, TABLE }

    /** 连接组节点的图形附加数据，用于区分节点类型并保存组信息 */
    private static class GroupMeta {
        private final Long groupId;
        private final String name;
        private final Long parentId;

        private GroupMeta(Long groupId, String name, Long parentId) {
            this.groupId = groupId;
            this.name = name;
            this.parentId = parentId;
        }
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        leftDBTree.setShowRoot(false);
        leftDBTree.setRoot(new TreeItem<>());
        filterTreeBox.addEventHandler(KeyEvent.KEY_PRESSED, ev -> {
            if (ev.getCode() == KeyCode.ENTER) {
                displayAllExpandedTables(leftDBTree.getRoot());
                ev.consume();
            }
        });
        leftDBTree.setCellFactory((TreeView<String> tv) -> {
            TreeCell<String> cell = new TextFieldTreeCell<String>() {
                @Override
                public void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    getStyleClass().removeAll("db-group-cell", "db-conn-cell",
                            "db-group-drop-target", "db-group-drop-reject",
                            "db-conn-dragging", "db-group-dragging");
                    setTooltip(null);
                    if (!empty && getTreeItem() != null) {
                        NodeKind kind = nodeKind(getTreeItem());
                        if (kind == NodeKind.GROUP) {
                            getStyleClass().add("db-group-cell");
                            setTooltip(new Tooltip("拖动可调整层级，右键可添加子连接组"));
                        } else if (kind == NodeKind.CONNECTION) {
                            getStyleClass().add("db-conn-cell");
                            setTooltip(new Tooltip("拖动到连接组可移动分组"));
                        }
                    }
                }
            };

            cell.addEventHandler(MouseEvent.MOUSE_CLICKED, event -> {
                TreeItem<String> treeItem = cell.getTreeItem();
                NodeKind kind = nodeKind(treeItem);
                if (event.getButton() == MouseButton.SECONDARY) {
                    buildContextMenu(kind, treeItem).show(cell, event.getScreenX(), event.getScreenY());
                    event.consume();
                    return;
                }
                if (event.getButton() != MouseButton.PRIMARY || treeItem == null) {
                    return;
                }
                if (kind == NodeKind.CONNECTION && event.getClickCount() == 2) {
                    treeItem.setExpanded(true);
                    displayTables(treeItem);
                } else if (kind == NodeKind.TABLE && event.getClickCount() == 1) {
                    DataSource selectedDatabaseConfig = (DataSource) treeItem.getParent().getGraphic().getUserData();
                    generatorControlsController.setField(selectedDatabaseConfig, treeItem.getValue());
                }
            });

            // 拖动连接或连接组到目标连接组完成分组 / 层级调整
            cell.setOnDragDetected(event -> {
                TreeItem<String> treeItem = cell.getTreeItem();
                NodeKind kind = nodeKind(treeItem);
                ClipboardContent content = new ClipboardContent();
                if (kind == NodeKind.CONNECTION) {
                    draggingConnection = (DataSource) treeItem.getGraphic().getUserData();
                    content.putString(DRAG_CONNECTION_PREFIX + draggingConnection.getSourceId()
                            + ":" + draggingConnection.getName());
                    cell.startDragAndDrop(TransferMode.MOVE).setContent(content);
                    cell.getStyleClass().add("db-conn-dragging");
                    event.consume();
                } else if (kind == NodeKind.GROUP) {
                    GroupMeta meta = (GroupMeta) treeItem.getGraphic().getUserData();
                    if (isDefaultGroup(meta)) {
                        return;
                    }
                    draggingGroupId = meta.groupId;
                    forbiddenDropTargets = collectForbiddenTargets(meta.groupId);
                    content.putString(DRAG_GROUP_PREFIX + meta.groupId);
                    cell.startDragAndDrop(TransferMode.MOVE).setContent(content);
                    cell.getStyleClass().add("db-group-dragging");
                    event.consume();
                }
            });

            cell.setOnDragOver(event -> {
                TreeItem<String> treeItem = cell.getTreeItem();
                if (nodeKind(treeItem) != NodeKind.GROUP) {
                    return;
                }
                GroupMeta target = (GroupMeta) treeItem.getGraphic().getUserData();
                if (isConnectionDrag(event.getDragboard())) {
                    event.acceptTransferModes(TransferMode.MOVE);
                    cell.getStyleClass().add("db-group-drop-target");
                    cell.getStyleClass().remove("db-group-drop-reject");
                    event.consume();
                } else if (isGroupDrag(event.getDragboard())) {
                    if (forbiddenDropTargets.contains(target.groupId)) {
                        cell.getStyleClass().add("db-group-drop-reject");
                        cell.getStyleClass().remove("db-group-drop-target");
                    } else {
                        event.acceptTransferModes(TransferMode.MOVE);
                        cell.getStyleClass().add("db-group-drop-target");
                        cell.getStyleClass().remove("db-group-drop-reject");
                    }
                    event.consume();
                }
            });

            cell.setOnDragEntered(event -> {
                // dragOver 已处理高亮，避免 dragEntered 覆盖非法目标红标
                event.consume();
            });

            cell.setOnDragExited(event -> {
                cell.getStyleClass().removeAll("db-group-drop-target", "db-group-drop-reject");
                event.consume();
            });

            cell.setOnDragDropped(event -> {
                TreeItem<String> targetItem = cell.getTreeItem();
                boolean done = false;
                if (nodeKind(targetItem) == NodeKind.GROUP) {
                    GroupMeta targetGroup = (GroupMeta) targetItem.getGraphic().getUserData();
                    if (isConnectionDrag(event.getDragboard())) {
                        DataSource dragged = draggingConnection;
                        draggingConnection = null;
                        moveConnectionToGroup(dragged, targetGroup);
                        done = true;
                    } else if (isGroupDrag(event.getDragboard())
                            && !forbiddenDropTargets.contains(targetGroup.groupId)) {
                        Long draggedGroupId = draggingGroupId;
                        draggingGroupId = null;
                        moveGroupToParent(draggedGroupId, targetGroup);
                        done = true;
                    }
                }
                event.setDropCompleted(done);
                clearDragStyles();
                event.consume();
            });

            cell.setOnDragDone(event -> {
                draggingConnection = null;
                draggingGroupId = null;
                forbiddenDropTargets = Collections.emptySet();
                clearDragStyles();
                event.consume();
            });
            return cell;
        });
        // 列表空白处右键
        leftDBTree.addEventHandler(MouseEvent.MOUSE_CLICKED, event -> {
            if (event.getButton() == MouseButton.SECONDARY && !event.isConsumed()) {
                buildContextMenu(NodeKind.BLANK, null).show(leftDBTree, event.getScreenX(), event.getScreenY());
                event.consume();
            }
        });
        loadLeftDBTree();
    }

    private NodeKind nodeKind(TreeItem<String> treeItem) {
        if (treeItem == null || treeItem.getGraphic() == null) {
            return NodeKind.BLANK;
        }
        Object userData = treeItem.getGraphic().getUserData();
        if (userData instanceof GroupMeta) {
            return NodeKind.GROUP;
        }
        if (userData instanceof DataSource) {
            return NodeKind.CONNECTION;
        }
        return NodeKind.TABLE;
    }

    private boolean isConnectionDrag(Dragboard dragboard) {
        return draggingConnection != null && hasDragPrefix(dragboard, DRAG_CONNECTION_PREFIX);
    }

    private boolean isGroupDrag(Dragboard dragboard) {
        return draggingGroupId != null && hasDragPrefix(dragboard, DRAG_GROUP_PREFIX);
    }

    private boolean hasDragPrefix(Dragboard dragboard, String prefix) {
        return dragboard != null && dragboard.hasString() && dragboard.getString().startsWith(prefix);
    }

    private void clearDragStyles() {
        for (String style : new String[]{"db-group-drop-target", "db-group-drop-reject",
                "db-conn-dragging", "db-group-dragging"}) {
            leftDBTree.lookupAll("." + style).forEach(node -> node.getStyleClass().remove(style));
        }
    }

    private Set<Long> collectForbiddenTargets(Long groupId) {
        Set<Long> forbidden = new HashSet<>();
        forbidden.add(groupId);
        try {
            for (DbGroupVO group : dbGroupService.findAll()) {
                if (group.getId() != null && dbGroupService.isDescendant(groupId, group.getId())) {
                    forbidden.add(group.getId());
                }
            }
        } catch (Exception e) {
            log.error("计算连接组可放置范围失败", e);
        }
        return forbidden;
    }

    private boolean isDefaultGroup(GroupMeta meta) {
        return meta == null || DEFAULT_GROUP.equals(meta.name) || Objects.equals(meta.groupId, 1L);
    }

    private void moveConnectionToGroup(DataSource dataSource, GroupMeta targetGroup) {
        if (dataSource == null || targetGroup == null) {
            return;
        }
        DbGroupVO defaultGroup = dbGroupService.defaultGroup();
        Long oldGroupId = dataSource.getGroupId() == null ? defaultGroup.getId() : dataSource.getGroupId();
        if (oldGroupId.equals(targetGroup.groupId)) {
            return;
        }
        try {
            dbSourceService.moveSourceToGroup(dataSource.getSourceId(), targetGroup.groupId);
            loadLeftDBTree();
        } catch (Exception e) {
            log.error("拖动连接分组失败, 连接【{}】, 目标组【{}】", dataSource.getName(), targetGroup.name, e);
            AlertUtils.showErrorAlert("移动连接失败：" + e.getMessage());
        }
    }

    private void moveGroupToParent(Long groupId, GroupMeta targetGroup) {
        if (groupId == null || targetGroup == null) {
            return;
        }
        try {
            dbGroupService.moveGroup(groupId, targetGroup.groupId);
            loadLeftDBTree();
        } catch (Exception e) {
            log.error("拖动连接组失败, 组【{}】, 目标组【{}】", groupId, targetGroup.name, e);
            AlertUtils.showErrorAlert("移动连接组失败：" + e.getMessage());
        }
    }

    private ContextMenu buildContextMenu(NodeKind kind, TreeItem<String> treeItem) {
        ContextMenu contextMenu = new ContextMenu();
        if (kind == NodeKind.BLANK || kind == NodeKind.GROUP) {
            GroupMeta meta = kind == NodeKind.GROUP
                    ? (GroupMeta) treeItem.getGraphic().getUserData() : null;
            MenuItem addGroup = new MenuItem(kind == NodeKind.GROUP ? "添加子连接组" : "添加顶级连接组");
            addGroup.setOnAction(e -> promptAddGroup(meta == null ? 0L : meta.groupId));

            MenuItem newConnection = new MenuItem("新建连接");
            newConnection.setOnAction(e -> {
                if (meta != null) {
                    pendingGroupId = meta.groupId;
                }
                showView("新建数据库连接", FXMLPage.NEW_CONNECTION.getFxml());
            });
            contextMenu.getItems().addAll(addGroup, newConnection);

            if (meta != null) {
                boolean isDefault = isDefaultGroup(meta);
                MenuItem renameGroup = new MenuItem("重命名组");
                renameGroup.setDisable(isDefault);
                renameGroup.setOnAction(e -> promptRenameGroup(meta.groupId));

                MenuItem deleteGroup = new MenuItem("删除组");
                deleteGroup.setDisable(isDefault);
                deleteGroup.setOnAction(e -> confirmDeleteGroup(meta));

                contextMenu.getItems().addAll(new SeparatorMenuItem(), renameGroup, deleteGroup);
            } else {
                MenuItem refresh = new MenuItem("刷新列表");
                refresh.setOnAction(e -> loadLeftDBTree());
                contextMenu.getItems().add(refresh);
            }
        } else if (kind == NodeKind.CONNECTION) {
            MenuItem closeConn = new MenuItem("关闭连接");
            closeConn.setOnAction(e -> treeItem.getChildren().clear());

            MenuItem copyConn = new MenuItem("复制连接");
            copyConn.setOnAction(e -> {
                DataSource selectedConfig = (DataSource) treeItem.getGraphic().getUserData();
                TabPaneController controller = (TabPaneController) showView("复制数据库连接", FXMLPage.NEW_CONNECTION.getFxml());
                controller.setConfig(selectedConfig, Boolean.TRUE);
                controller.showDialogStage();
            });

            MenuItem editConn = new MenuItem("编辑连接");
            editConn.setOnAction(e -> {
                DataSource selectedConfig = (DataSource) treeItem.getGraphic().getUserData();
                TabPaneController controller = (TabPaneController) showView("编辑数据库连接", FXMLPage.NEW_CONNECTION.getFxml());
                controller.setConfig(selectedConfig, Boolean.FALSE);
                controller.showDialogStage();
            });

            MenuItem deleteConn = new MenuItem("删除连接");
            deleteConn.setOnAction(e -> {
                DataSource dataSource = (DataSource) treeItem.getGraphic().getUserData();
                try {
                    dbSourceService.delete(dataSource.getSourceId());
                    this.loadLeftDBTree();
                } catch (Exception ex) {
                    AlertUtils.showErrorAlert("Delete connection failed! Reason: " + ex.getMessage());
                }
            });
            contextMenu.getItems().addAll(copyConn, editConn, closeConn, new SeparatorMenuItem(), deleteConn);
        }
        return contextMenu;
    }

    private void promptAddGroup(Long parentId) {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle(parentId != null && parentId > 0 ? "添加子连接组" : "添加顶级连接组");
        dialog.setHeaderText(null);
        dialog.setContentText("请输入连接组名称：");
        Optional<String> result = dialog.showAndWait();
        if (!result.isPresent()) {
            return;
        }
        String name = result.get().trim();
        if (StrUtil.isBlank(name)) {
            AlertUtils.showWarnAlert("连接组名称不能为空");
            return;
        }
        try {
            dbGroupService.saveGroup(name, parentId);
            loadLeftDBTree();
        } catch (Exception e) {
            AlertUtils.showErrorAlert(e.getMessage());
        }
    }

    private void promptRenameGroup(Long groupId) {
        DbGroupVO group = dbGroupService.findGroupById(groupId);
        if (group == null || DEFAULT_GROUP.equals(group.getName())) {
            AlertUtils.showWarnAlert("默认连接组不能重命名");
            return;
        }
        String oldName = group.getName();
        TextInputDialog dialog = new TextInputDialog(oldName);
        dialog.setTitle("重命名连接组");
        dialog.setHeaderText(null);
        dialog.setContentText("请输入新的连接组名称：");
        Optional<String> result = dialog.showAndWait();
        if (!result.isPresent()) {
            return;
        }
        String newName = result.get().trim();
        if (StrUtil.isBlank(newName)) {
            AlertUtils.showWarnAlert("连接组名称不能为空");
            return;
        }
        if (oldName.equals(newName)) {
            return;
        }
        try {
            dbGroupService.renameGroup(groupId, newName);
            loadLeftDBTree();
        } catch (Exception e) {
            AlertUtils.showErrorAlert(e.getMessage());
        }
    }

    private void confirmDeleteGroup(GroupMeta meta) {
        if (isDefaultGroup(meta)) {
            AlertUtils.showWarnAlert("默认连接组不能删除");
            return;
        }
        Alert alert = AlertUtils.buildConfirmationAlert(
                "确定删除连接组「" + meta.name + "」吗？\n子连接组与组内连接将上移一级，不会被删除。");
        Optional<ButtonType> result = alert.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.OK) {
            try {
                dbGroupService.deleteGroup(meta.groupId);
                loadLeftDBTree();
            } catch (Exception e) {
                AlertUtils.showErrorAlert(e.getMessage());
            }
        }
    }

    public Long consumePendingGroupId() {
        Long groupId = pendingGroupId;
        pendingGroupId = null;
        return groupId;
    }

    private void displayAllExpandedTables(TreeItem<String> item) {
        if (item == null) {
            return;
        }
        if (nodeKind(item) == NodeKind.CONNECTION && item.isExpanded()) {
            displayTables(item);
        }
        for (TreeItem<String> child : item.getChildren()) {
            displayAllExpandedTables(child);
        }
    }

    private void displayTables(TreeItem<String> treeItem) {
        if (nodeKind(treeItem) != NodeKind.CONNECTION) {
            return;
        }
        if (!treeItem.isExpanded()) {
            return;
        }
        DataSource dataSource = (DataSource) treeItem.getGraphic().getUserData();
        try {
            String filter = filterTreeBox.getText();
            log.info("filter: {}", filter);
            List<String> tables = databaseMetaFactory.getTables(dataSource);
            if (StrUtil.isNotBlank(filter)) {
                tables = tables.stream()
                        .filter(a -> StrUtil.containsIgnoreCase(a, filter))
                        .collect(Collectors.toList());
            }
            if (CollUtil.isNotEmpty(tables)) {
                tables = tables.stream()
                        .sorted(Comparator.comparing(a -> a))
                        .collect(Collectors.toList());
                ObservableList<TreeItem<String>> children = treeItem.getChildren();
                children.clear();
                for (String tableName : tables) {
                    TreeItem<String> newTreeItem = new TreeItem<>();
                    ImageView imageView = new ImageView("static/icons/table.png");
                    imageView.setFitHeight(16);
                    imageView.setFitWidth(16);
                    newTreeItem.setGraphic(imageView);
                    newTreeItem.setValue(tableName);
                    children.add(newTreeItem);
                }
            } else if (StrUtil.isNotBlank(filter)) {
                treeItem.getChildren().clear();
            }
            if (StrUtil.isNotBlank(filter)) {
                ImageView imageView = new ImageView("static/icons/filter.png");
                imageView.setFitHeight(16);
                imageView.setFitWidth(16);
                imageView.setUserData(treeItem.getGraphic().getUserData());
                treeItem.setGraphic(imageView);
            } else {
                ImageView dbImage = new ImageView("static/icons/computer.png");
                dbImage.setFitHeight(16);
                dbImage.setFitWidth(16);
                dbImage.setUserData(treeItem.getGraphic().getUserData());
                treeItem.setGraphic(dbImage);
            }
        } catch (Exception e) {
            log.error(String.format("加载表树异常, 【%s】", e.getMessage()), e);
            AlertUtils.showErrorAlert(e.getMessage());
        }
    }

    public void loadLeftDBTree() {
        TreeItem<String> rootTreeItem = leftDBTree.getRoot();
        recordCollapsedGroups(rootTreeItem);
        rootTreeItem.getChildren().clear();
        try {
            List<DbGroupVO> groups = dbGroupService.findAll();
            List<DbSourceVO> sources = dbSourceService.findAll();
            DbGroupVO defaultGroup = dbGroupService.defaultGroup();
            long defaultGroupId = defaultGroup == null ? 1L : defaultGroup.getId();

            Map<Long, DbGroupVO> groupById = new LinkedHashMap<>();
            Map<Long, List<DbGroupVO>> childGroups = new HashMap<>();
            Map<Long, List<DbSourceVO>> sourcesByGroup = new HashMap<>();
            for (DbGroupVO group : groups) {
                if (group.getId() == null) {
                    continue;
                }
                groupById.put(group.getId(), group);
                long parentId = group.getParentId() == null ? 0L : group.getParentId();
                childGroups.computeIfAbsent(parentId, key -> new ArrayList<>()).add(group);
            }
            for (DbSourceVO source : sources) {
                long groupId = source.getGroupId() == null ? defaultGroupId : source.getGroupId();
                if (!groupById.containsKey(groupId)) {
                    groupId = defaultGroupId;
                }
                sourcesByGroup.computeIfAbsent(groupId, key -> new ArrayList<>()).add(source);
            }

            // 递归统计每个组（含所有后代组）的连接总数
            Map<Long, Integer> totalCounts = new HashMap<>();
            for (Long groupId : groupById.keySet()) {
                countSourcesRecursive(groupId, groupById, childGroups, sourcesByGroup, totalCounts, new HashSet<>());
            }

            // 顶级组：parent_id = 0 或父组不存在（防御脏数据）
            List<DbGroupVO> topGroups = new ArrayList<>();
            for (DbGroupVO group : groups) {
                long parentId = group.getParentId() == null ? 0L : group.getParentId();
                if (parentId == 0L || !groupById.containsKey(parentId)) {
                    topGroups.add(group);
                }
            }
            for (DbGroupVO group : topGroups) {
                rootTreeItem.getChildren().add(
                        buildGroupItem(group, groupById, childGroups, sourcesByGroup, totalCounts));
            }
        } catch (Exception e) {
            log.error("connect db failed, reason", e);
            AlertUtils.showErrorAlert(e.getMessage() + "\n" + ExceptionUtils.getStackTrace(e));
        }
    }

    private void recordCollapsedGroups(TreeItem<String> item) {
        collapsedGroupIds.clear();
        collectCollapsedGroups(item);
    }

    private void collectCollapsedGroups(TreeItem<String> item) {
        if (item == null) {
            return;
        }
        if (nodeKind(item) == NodeKind.GROUP) {
            GroupMeta meta = (GroupMeta) item.getGraphic().getUserData();
            if (!item.isExpanded()) {
                collapsedGroupIds.add(meta.groupId);
            }
        }
        for (TreeItem<String> child : item.getChildren()) {
            collectCollapsedGroups(child);
        }
    }

    private int countSourcesRecursive(Long groupId, Map<Long, DbGroupVO> groupById,
                                      Map<Long, List<DbGroupVO>> childGroups,
                                      Map<Long, List<DbSourceVO>> sourcesByGroup,
                                      Map<Long, Integer> totalCounts, Set<Long> visiting) {
        if (totalCounts.containsKey(groupId)) {
            return totalCounts.get(groupId);
        }
        if (!visiting.add(groupId)) {
            return 0;
        }
        int count = sourcesByGroup.getOrDefault(groupId, Collections.emptyList()).size();
        for (DbGroupVO child : childGroups.getOrDefault(groupId, Collections.emptyList())) {
            if (child.getId() != null && groupById.containsKey(child.getId())) {
                count += countSourcesRecursive(child.getId(), groupById, childGroups, sourcesByGroup, totalCounts, visiting);
            }
        }
        visiting.remove(groupId);
        totalCounts.put(groupId, count);
        return count;
    }

    private TreeItem<String> buildGroupItem(DbGroupVO group, Map<Long, DbGroupVO> groupById,
                                            Map<Long, List<DbGroupVO>> childGroups,
                                            Map<Long, List<DbSourceVO>> sourcesByGroup,
                                            Map<Long, Integer> totalCounts) {
        Long groupId = group.getId();
        long parentId = group.getParentId() == null ? 0L : group.getParentId();
        TreeItem<String> groupItem = new TreeItem<>();
        int total = totalCounts.getOrDefault(groupId, 0);
        groupItem.setValue(group.getName() + "  (" + total + ")");
        ImageView groupImage = new ImageView("static/icons/database.png");
        groupImage.setFitHeight(16);
        groupImage.setFitWidth(16);
        groupImage.setUserData(new GroupMeta(groupId, group.getName(), parentId));
        groupItem.setGraphic(groupImage);
        groupItem.setExpanded(!collapsedGroupIds.contains(groupId));

        // 子组在前，直属连接在后，二者可同时存在
        for (DbGroupVO child : childGroups.getOrDefault(groupId, Collections.emptyList())) {
            if (child.getId() != null && groupById.containsKey(child.getId())) {
                groupItem.getChildren().add(
                        buildGroupItem(child, groupById, childGroups, sourcesByGroup, totalCounts));
            }
        }
        for (DbSourceVO dbSourceVO : sourcesByGroup.getOrDefault(groupId, Collections.emptyList())) {
            TreeItem<String> treeItem = new TreeItem<>();
            treeItem.setValue(dbSourceVO.getName());
            ImageView dbImage = new ImageView("static/icons/computer.png");
            dbImage.setFitHeight(16);
            dbImage.setFitWidth(16);
            dbImage.setUserData(DataSourceUtils.getDataSource(dbSourceVO));
            treeItem.setGraphic(dbImage);
            groupItem.getChildren().add(treeItem);
        }
        return groupItem;
    }

}
