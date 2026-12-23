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

    /** 从连接组右键「新建连接」进入时，预选的所属连接组 */
    private String pendingGroupName;

    /** 当前正在拖动的数据源连接 */
    private DataSource draggingConnection;

    private enum NodeKind { BLANK, GROUP, CONNECTION, TABLE }

    /** 连接组节点的图形附加数据，用于区分节点类型并保存组ID与组名 */
    private static class GroupMeta {
        private final Long groupId;
        private final String name;

        private GroupMeta(Long groupId, String name) {
            this.groupId = groupId;
            this.name = name;
        }
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        leftDBTree.setShowRoot(false);
        leftDBTree.setRoot(new TreeItem<>());
        filterTreeBox.addEventHandler(KeyEvent.KEY_PRESSED, ev -> {
            if (ev.getCode() == KeyCode.ENTER) {
                leftDBTree.getRoot().getChildren().stream()
                        .filter(TreeItem::isExpanded)
                        .flatMap(group -> group.getChildren().stream())
                        .filter(TreeItem::isExpanded)
                        .forEach(this::displayTables);
                ev.consume();
            }
        });
        leftDBTree.setCellFactory((TreeView<String> tv) -> {
            TreeCell<String> cell = new TextFieldTreeCell<String>() {
                @Override
                public void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    getStyleClass().removeAll("db-group-cell", "db-conn-cell",
                            "db-group-drop-target", "db-conn-dragging");
                    setTooltip(null);
                    if (!empty && getTreeItem() != null) {
                        NodeKind kind = nodeKind(getTreeItem());
                        if (kind == NodeKind.GROUP) {
                            getStyleClass().add("db-group-cell");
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

            // 拖动连接节点到连接组节点完成分组
            cell.setOnDragDetected(event -> {
                TreeItem<String> treeItem = cell.getTreeItem();
                if (nodeKind(treeItem) != NodeKind.CONNECTION) {
                    return;
                }
                draggingConnection = (DataSource) treeItem.getGraphic().getUserData();
                Dragboard dragboard = cell.startDragAndDrop(TransferMode.MOVE);
                ClipboardContent content = new ClipboardContent();
                content.putString(DRAG_CONNECTION_PREFIX + draggingConnection.getSourceId()
                        + ":" + draggingConnection.getName());
                dragboard.setContent(content);
                cell.getStyleClass().add("db-conn-dragging");
                event.consume();
            });

            cell.setOnDragOver(event -> {
                if (isConnectionDrag(event.getDragboard()) && nodeKind(cell.getTreeItem()) == NodeKind.GROUP) {
                    event.acceptTransferModes(TransferMode.MOVE);
                    cell.getStyleClass().add("db-group-drop-target");
                    event.consume();
                }
            });

            cell.setOnDragEntered(event -> {
                if (isConnectionDrag(event.getDragboard()) && nodeKind(cell.getTreeItem()) == NodeKind.GROUP) {
                    cell.getStyleClass().add("db-group-drop-target");
                    event.consume();
                }
            });

            cell.setOnDragExited(event -> {
                cell.getStyleClass().remove("db-group-drop-target");
                event.consume();
            });

            cell.setOnDragDropped(event -> {
                TreeItem<String> targetItem = cell.getTreeItem();
                if (isConnectionDrag(event.getDragboard()) && nodeKind(targetItem) == NodeKind.GROUP) {
                    DataSource dragged = draggingConnection;
                    GroupMeta targetGroup = (GroupMeta) targetItem.getGraphic().getUserData();
                    draggingConnection = null;
                    moveConnectionToGroup(dragged, targetGroup);
                    event.setDropCompleted(true);
                } else {
                    event.setDropCompleted(false);
                }
                clearDragStyles();
                event.consume();
            });

            cell.setOnDragDone(event -> {
                draggingConnection = null;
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
        return draggingConnection != null
                && dragboard != null
                && dragboard.hasString()
                && dragboard.getString().startsWith(DRAG_CONNECTION_PREFIX);
    }

    private void clearDragStyles() {
        leftDBTree.lookupAll(".db-group-drop-target")
                .forEach(node -> node.getStyleClass().remove("db-group-drop-target"));
        leftDBTree.lookupAll(".db-conn-dragging")
                .forEach(node -> node.getStyleClass().remove("db-conn-dragging"));
    }

    private void moveConnectionToGroup(DataSource dataSource, GroupMeta targetGroup) {
        if (dataSource == null || targetGroup == null) {
            return;
        }
        DbGroupVO dbGroupVO = dbGroupService.defaultGroup();
        Long oldGroupId = dataSource.getGroupId() == null ? dbGroupVO.getId() : dataSource.getGroupId();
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

    private ContextMenu buildContextMenu(NodeKind kind, TreeItem<String> treeItem) {
        ContextMenu contextMenu = new ContextMenu();
        if (kind == NodeKind.BLANK || kind == NodeKind.GROUP) {
            MenuItem addGroup = new MenuItem("添加连接组");
            addGroup.setOnAction(e -> promptAddGroup());
            MenuItem newConnection = new MenuItem("新建连接");
            newConnection.setOnAction(e -> {
                if (kind == NodeKind.GROUP) {
                    pendingGroupName = ((GroupMeta) treeItem.getGraphic().getUserData()).name;
                }
                showView("新建数据库连接", FXMLPage.NEW_CONNECTION.getFxml());
            });
            contextMenu.getItems().addAll(addGroup, newConnection);
            if (kind == NodeKind.GROUP) {
                MenuItem renameGroup = new MenuItem("重命名组");
                renameGroup.setOnAction(e -> promptRenameGroup(treeItem));
                MenuItem deleteGroup = new MenuItem("删除组");
                deleteGroup.setOnAction(e -> confirmDeleteGroup(treeItem));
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

    private void promptAddGroup() {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("添加连接组");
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
            dbGroupService.saveGroup(name);
            loadLeftDBTree();
        } catch (Exception e) {
            AlertUtils.showErrorAlert(e.getMessage());
        }
    }

    private void promptRenameGroup(TreeItem<String> treeItem) {
        String oldName = ((GroupMeta) treeItem.getGraphic().getUserData()).name;
        if (DEFAULT_GROUP.equals(oldName)) {
            AlertUtils.showWarnAlert("默认连接组不能重命名");
            return;
        }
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
            dbGroupService.renameGroup(oldName, newName);
            loadLeftDBTree();
        } catch (Exception e) {
            AlertUtils.showErrorAlert(e.getMessage());
        }
    }

    private void confirmDeleteGroup(TreeItem<String> treeItem) {
        String groupName = ((GroupMeta) treeItem.getGraphic().getUserData()).name;
        if (DEFAULT_GROUP.equals(groupName)) {
            AlertUtils.showWarnAlert("默认连接组不能删除");
            return;
        }
        Alert alert = AlertUtils.buildConfirmationAlert(
                "确定删除连接组「" + groupName + "」吗？\n组内连接将移入「未分组」，不会被删除。");
        Optional<ButtonType> result = alert.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.OK) {
            try {
                dbGroupService.deleteGroup(groupName);
                loadLeftDBTree();
            } catch (Exception e) {
                AlertUtils.showErrorAlert(e.getMessage());
            }
        }
    }

    public String consumePendingGroupName() {
        String name = pendingGroupName;
        pendingGroupName = null;
        return name;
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
        rootTreeItem.getChildren().clear();
        try {
            List<DbSourceVO> sources = dbSourceService.findAll();
            List<DbGroupVO> dbGroups = dbGroupService.findAll();
            Map<Long, String> groupNames = CollUtil.isEmpty(dbGroups)
                    ? Collections.emptyMap()
                    : dbGroups.stream().collect(Collectors.toMap(DbGroupVO::getId, DbGroupVO::getName));
            Map<Long, List<DbSourceVO>> groupedSources = new LinkedHashMap<>();
            for (Long groupId : groupNames.keySet()) {
                groupedSources.put(groupId, new ArrayList<>());
            }
            for (DbSourceVO dbSourceVO : sources) {
                DbGroupVO defaultGroup = dbGroupService.defaultGroup();
                Long groupId = dbSourceVO.getGroupId() == null ? defaultGroup.getId() : dbSourceVO.getGroupId();
                groupedSources.computeIfAbsent(groupId, key -> new ArrayList<>()).add(dbSourceVO);
            }
            for (Map.Entry<Long, List<DbSourceVO>> entry : groupedSources.entrySet()) {
                Long groupId = entry.getKey();
                String groupName = groupNames.getOrDefault(groupId, DEFAULT_GROUP);
                List<DbSourceVO> groupSources = entry.getValue();
                TreeItem<String> groupItem = new TreeItem<>();
                groupItem.setValue(groupName + "  (" + groupSources.size() + ")");
                ImageView groupImage = new ImageView("static/icons/database.png");
                groupImage.setFitHeight(16);
                groupImage.setFitWidth(16);
                groupImage.setUserData(new GroupMeta(groupId, groupName));
                groupItem.setGraphic(groupImage);
                groupItem.setExpanded(true);
                rootTreeItem.getChildren().add(groupItem);

                for (DbSourceVO dbSourceVO : groupSources) {
                    TreeItem<String> treeItem = new TreeItem<>();
                    treeItem.setValue(dbSourceVO.getName());
                    ImageView dbImage = new ImageView("static/icons/computer.png");
                    dbImage.setFitHeight(16);
                    dbImage.setFitWidth(16);
                    dbImage.setUserData(DataSourceUtils.getDataSource(dbSourceVO));
                    treeItem.setGraphic(dbImage);
                    groupItem.getChildren().add(treeItem);
                }
            }
        } catch (Exception e) {
            log.error("connect db failed, reason", e);
            AlertUtils.showErrorAlert(e.getMessage() + "\n" + ExceptionUtils.getStackTrace(e));
        }
    }

}
