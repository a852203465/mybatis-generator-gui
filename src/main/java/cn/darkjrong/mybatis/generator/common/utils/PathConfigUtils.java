package cn.darkjrong.mybatis.generator.common.utils;

import cn.hutool.core.util.StrUtil;
import javafx.collections.ObservableList;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.util.Callback;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * 内联配置区路径选择与换算工具
 *
 * @author Rong.Jia
 */
public final class PathConfigUtils {

    private static final Set<String> EXCLUDED_DIRS = new HashSet<>(Arrays.asList(
            ".git", ".svn", ".idea", ".vscode", "target", "node_modules", ".mvn", "out"));

    private static final String JAVA_PACKAGE_SEGMENT = "[A-Za-z_$][A-Za-z0-9_$]*";

    private static final String[] STANDARD_RELATIVE_DIRS = {"src/main/java", "src/main/resources"};

    private PathConfigUtils() {
    }

    /**
     * 路径配置项类型
     */
    public enum TargetKind {
        PROJECT,
        JAVA_SOURCE,
        JAVA_RESOURCE,
        PARENT,
        ENTITY,
        MAPPER,
        MAPPER_XML,
        DTO,
        SERVICE,
        VO,
        QUERY
    }

    /**
     * 构建项目目录树（懒加载子目录，仅显示目录；层级缩进 + 彩色文件夹图标）
     */
    public static void buildProjectTree(TreeView<String> treeView, String projectDir) {
        buildProjectTree(treeView, projectDir, null);
    }

    /**
     * 构建项目目录树，并注册「点击目录名回填」回调
     * 仅点击文件夹图标/目录名才触发回调；点击展开/折叠箭头只操作目录展开状态
     */
    public static void buildProjectTree(TreeView<String> treeView, String projectDir,
                                        Consumer<String> onDirectoryClick) {
        if (StrUtil.isBlank(projectDir)) {
            treeView.setRoot(null);
            return;
        }
        Path rootPath = Paths.get(projectDir).toAbsolutePath().normalize();
        TreeItem<String> root = new LazyDirTreeItem(rootPath.toString(), rootPath);
        treeView.setRoot(root);
        treeView.setShowRoot(true);
        ensureStandardDirs(root, rootPath);
        // 默认只展开根节点，后续每次点箭头只展开下一层
        root.setExpanded(true);
        treeView.setCellFactory(new Callback<TreeView<String>, TreeCell<String>>() {
            @Override
            public TreeCell<String> call(TreeView<String> param) {
                return new TreeCell<String>() {
                    {
                        setGraphicTextGap(6.0);
                        addEventHandler(MouseEvent.MOUSE_PRESSED, event -> {
                            if (isDisclosureClick(this, event)) {
                                event.consume();
                            }
                        });
                        addEventHandler(MouseEvent.MOUSE_RELEASED, event -> {
                            if (isDisclosureClick(this, event)) {
                                event.consume();
                            }
                        });
                        setOnMouseClicked(event -> {
                            if (event.getButton() != MouseButton.PRIMARY || onDirectoryClick == null) {
                                return;
                            }
                            if (isDisclosureClick(this, event)) {
                                return;
                            }
                            TreeItem<String> item = getTreeItem();
                            if (item != null && item.getValue() != null) {
                                onDirectoryClick.accept(item.getValue());
                            }
                        });
                    }

                    @Override
                    protected void updateItem(String item, boolean empty) {
                        super.updateItem(item, empty);
                        if (empty || item == null) {
                            setText(null);
                            setGraphic(null);
                            setTooltip(null);
                            return;
                        }
                        Path path = Paths.get(item);
                        String name = path.getFileName() == null ? path.toString() : path.getFileName().toString();
                        String fullPath;
                        if (path.equals(rootPath)) {
                            fullPath = name;
                        } else {
                            fullPath = rootPath.relativize(path).toString().replace(File.separatorChar, '/');
                        }
                        TreeItem<String> treeItem = getTreeItem();
                        boolean virtual = treeItem instanceof VirtualDirTreeItem;
                        boolean configured = virtual && ((VirtualDirTreeItem) treeItem).isConfigured();
                        getStyleClass().remove("config-path-cell");
                        if (configured) {
                            getStyleClass().add("config-path-cell");
                        }
                        setText(name);
                        setGraphic(folderIcon(name, path.equals(rootPath), virtual && !configured));
                        if (virtual) {
                            setTooltip(new Tooltip(fullPath + (configured ? "（配置项对应目录）" : "（未创建，可选中回填）")));
                        } else {
                            setTooltip(new Tooltip(fullPath));
                        }
                    }
                };
            }
        });
    }

    /**
     * 根据右侧输入框的直接输入，换算出该配置项对应的绝对目录
     *
     * @return 无法换算或不在项目目录内时返回 null
     */
    public static Path resolveFieldPath(String value, TargetKind kind, String projectDir,
                                        String javaSourcePath, String javaResourcePath, String parentPath) {
        if (StrUtil.isBlank(value) || kind == null || kind == TargetKind.PROJECT || StrUtil.isBlank(projectDir)) {
            return null;
        }
        Path project = Paths.get(projectDir).toAbsolutePath().normalize();
        String trimmed = value.trim();
        if (kind == TargetKind.JAVA_SOURCE || kind == TargetKind.JAVA_RESOURCE) {
            return withinProject(project, project.resolve(trimmed).normalize(), project);
        }
        String javaSrc = StrUtil.isBlank(javaSourcePath) ? "src/main/java" : javaSourcePath;
        Path javaBase = project.resolve(javaSrc).normalize();
        if (kind == TargetKind.PARENT) {
            return withinProject(project, javaBase.resolve(toPath(trimmed)).normalize(), project);
        }
        String resourceDir = StrUtil.isBlank(javaResourcePath) ? "src/main/resources" : javaResourcePath;
        Path resourceBase = project.resolve(resourceDir).normalize();
        if (kind == TargetKind.MAPPER_XML) {
            return withinProject(project, resourceBase.resolve(trimmed.replace('/', File.separatorChar)
                    .replace('\\', File.separatorChar)).normalize(), project);
        }
        Path parentBase = javaBase;
        if (StrUtil.isNotBlank(parentPath)) {
            parentBase = javaBase.resolve(toPath(parentPath.trim())).normalize();
        }
        if (kind == TargetKind.ENTITY || kind == TargetKind.MAPPER || kind == TargetKind.DTO
                || kind == TargetKind.SERVICE || kind == TargetKind.VO || kind == TargetKind.QUERY) {
            return withinProject(project, parentBase.resolve(toPath(trimmed)).normalize(), project);
        }
        return null;
    }

    private static String toPath(String packageName) {
        return packageName.replace('.', File.separatorChar)
                .replace('/', File.separatorChar)
                .replace('\\', File.separatorChar);
    }

    private static Path withinProject(Path project, Path target, Path root) {
        if (!target.startsWith(root) || target.equals(root)) {
            return null;
        }
        return target;
    }

    /**
     * 在目录树中补齐并展开指定绝对目录，标记为配置项对应路径
     */
    public static TreeItem<String> ensurePath(TreeView<String> treeView, Path target, boolean configured) {
        TreeItem<String> root = treeView.getRoot();
        if (root == null || target == null) {
            return null;
        }
        Path rootPath = Paths.get(root.getValue());
        if (!target.startsWith(rootPath) || target.equals(rootPath)) {
            return null;
        }
        String relative = rootPath.relativize(target).toString();
        TreeItem<String> parent = root;
        Path current = rootPath;
        for (String segment : relative.split(Pattern.quote(File.separator))) {
            if (StrUtil.isBlank(segment)) {
                continue;
            }
            current = current.resolve(segment);
            parent.setExpanded(true);
            TreeItem<String> matched = findChild(parent, current.toString());
            if (matched == null) {
                matched = new VirtualDirTreeItem(current.toString(), current);
                insertSorted(parent, matched);
            }
            if (configured && matched instanceof VirtualDirTreeItem) {
                ((VirtualDirTreeItem) matched).setConfigured(true);
            }
            parent = matched;
        }
        // 只展开到目标目录的父级，目标目录本身保持折叠，避免连带展开其子孙
        return parent;
    }

    private static TreeItem<String> findChild(TreeItem<String> parent, String path) {
        for (TreeItem<String> child : parent.getChildren()) {
            if (path.equals(child.getValue())) {
                return child;
            }
        }
        return null;
    }

    /**
     * 清除所有「配置项对应目录」标记
     */
    public static void clearConfiguredMarks(TreeView<String> treeView) {
        clearConfiguredMarks(treeView.getRoot());
    }

    private static void clearConfiguredMarks(TreeItem<String> item) {
        if (item == null) {
            return;
        }
        if (item instanceof VirtualDirTreeItem) {
            ((VirtualDirTreeItem) item).setConfigured(false);
        }
        for (TreeItem<String> child : item.getChildren()) {
            clearConfiguredMarks(child);
        }
    }

    /**
     * 判断鼠标是否点在项目树的展开/折叠箭头上
     */
    private static boolean isDisclosureClick(TreeCell<?> cell, MouseEvent event) {
        double sceneX = event.getSceneX();
        Node disclosure = cell.lookup(".tree-disclosure-node");
        if (disclosure != null) {
            Bounds bounds = disclosure.localToScene(disclosure.getBoundsInLocal());
            if (sceneX <= bounds.getMaxX() + 1) {
                return true;
            }
        }
        Node graphic = cell.getGraphic();
        if (graphic != null) {
            Bounds graphicBounds = graphic.localToScene(graphic.getBoundsInLocal());
            if (sceneX <= graphicBounds.getMinX() + 1) {
                return true;
            }
        }
        Node target = event.getTarget() instanceof Node ? (Node) event.getTarget() : null;
        while (target != null && target != cell) {
            if (target.getStyleClass().contains("tree-disclosure-node")
                    || target.getStyleClass().contains("arrow")) {
                return true;
            }
            target = target.getParent();
        }
        return false;
    }

    /**
     * 补齐标准源码/资源目录：若树中不存在 src/main/java、src/main/resources 则加入虚拟目录节点
     */
    private static void ensureStandardDirs(TreeItem<String> root, Path rootPath) {
        for (String relative : STANDARD_RELATIVE_DIRS) {
            TreeItem<String> parent = root;
            Path current = rootPath;
            for (String segment : relative.split("/")) {
                current = current.resolve(segment);
                TreeItem<String> matched = null;
                // 先触发父节点懒加载，避免重复添加已存在的真实目录
                for (TreeItem<String> child : parent.getChildren()) {
                    if (current.toString().equals(child.getValue())) {
                        matched = child;
                        break;
                    }
                }
                if (matched == null) {
                    matched = new VirtualDirTreeItem(current.toString(), current);
                    insertSorted(parent, matched);
                }
                parent = matched;
            }
        }
    }

    private static void insertSorted(TreeItem<String> parent, TreeItem<String> child) {
        ObservableList<TreeItem<String>> children = parent.getChildren();
        String name = nodeName(child.getValue());
        int index = 0;
        while (index < children.size()
                && nodeName(children.get(index).getValue()).compareToIgnoreCase(name) <= 0) {
            index++;
        }
        children.add(index, child);
    }

    private static String nodeName(String value) {
        Path path = Paths.get(value);
        return path.getFileName() == null ? value : path.getFileName().toString();
    }

    /**
     * 仿 IDE 目录图标：彩色文件夹（SVG 矢量绘制）
     */
    private static StackPane folderIcon(String name, boolean isRoot, boolean virtual) {
        Color color = folderColor(name, isRoot);
        if (virtual) {
            color = color.desaturate().brighter();
        }
        Color tabColor = color.darker();

        SVGPath tab = new SVGPath();
        tab.setContent("M 1 3 L 6 3 L 7.6 4.8 L 14.5 4.8 L 14.5 6.5 L 1 6.5 Z");
        tab.setFill(tabColor);

        SVGPath body = new SVGPath();
        body.setContent("M 1 5.4 L 15 5.4 L 15 13.8 L 1 13.8 Z");
        body.setFill(color);

        StackPane pane = new StackPane(tab, body);
        pane.setPrefSize(16, 16);
        pane.setMaxSize(16, 16);
        pane.setMinSize(16, 16);
        pane.setAlignment(Pos.CENTER);
        return pane;
    }

    private static Color folderColor(String name, boolean isRoot) {
        String n = name.toLowerCase();
        if (isRoot || "src".equals(n)) {
            return Color.web("#4989C8");
        }
        if ("main".equals(n) || "test".equals(n) || "mapper".equals(n) || "mappers".equals(n)
                || "common".equals(n)) {
            return Color.web("#55AE57");
        }
        if ("java".equals(n) || "resources".equals(n)) {
            return Color.web("#9966CC");
        }
        if ("controller".equals(n)) {
            return Color.web("#D9534F");
        }
        if ("service".equals(n) || "serviceimpl".equals(n) || "impl".equals(n)) {
            return Color.web("#4A90D9");
        }
        return Color.web("#F0B43C");
    }

    /**
     * 根据选中的绝对目录与配置类型，计算应回填到输入框的值
     *
     * @throws IllegalArgumentException 目录不在基准范围内或包名不合法时抛出
     */
    public static String resolveValue(String selectedDir, TargetKind kind, String projectDir,
                                      String javaSourcePath, String javaResourcePath, String parentPath) {
        if (StrUtil.isBlank(selectedDir)) {
            throw new IllegalArgumentException("请先选择目录");
        }
        Path selected = Paths.get(selectedDir).toAbsolutePath().normalize();
        if (kind == TargetKind.PROJECT) {
            return selected.toString();
        }
        if (StrUtil.isBlank(projectDir)) {
            throw new IllegalArgumentException("请先设置项目目录");
        }
        Path project = Paths.get(projectDir).toAbsolutePath().normalize();
        if (!selected.startsWith(project)) {
            throw new IllegalArgumentException("所选目录不在项目目录内：" + project);
        }
        if (!Files.isDirectory(selected) && !isTreeSelectableVirtualDir(project, selected, javaSourcePath, javaResourcePath)) {
            throw new IllegalArgumentException("所选路径不是目录：" + selectedDir);
        }

        // 存放目录（Java/资源）：回填相对项目目录的路径
        if (kind == TargetKind.JAVA_SOURCE || kind == TargetKind.JAVA_RESOURCE) {
            return toRelative(project, selected, false);
        }

        String javaSrc = StrUtil.isBlank(javaSourcePath) ? "src/main/java" : javaSourcePath;
        Path javaBase = project.resolve(javaSrc).normalize();

        // 父级包名：基准是 Java 存放目录
        if (kind == TargetKind.PARENT) {
            requireWithin(selected, javaBase);
            return toPackage(javaBase, selected);
        }

        // XML 包名：基准是资源存放目录
        if (kind == TargetKind.MAPPER_XML) {
            String resourceDir = StrUtil.isBlank(javaResourcePath) ? "src/main/resources" : javaResourcePath;
            Path resourceBase = project.resolve(resourceDir).normalize();
            requireWithin(selected, resourceBase);
            return toRelative(resourceBase, selected, false);
        }

        // 包名类：基准是 Java 存放目录 + 父级包名
        Path parentBase = javaBase;
        if (StrUtil.isNotBlank(parentPath)) {
            parentBase = javaBase.resolve(parentPath.replace('.', File.separatorChar)).normalize();
        }
        requireWithin(selected, parentBase);
        return toPackage(parentBase, selected);
    }

    /**
     * 判断是否为目录树中可点选回填的虚拟目录（标准源码/资源目录及其下的配置包路径）
     */
    private static boolean isTreeSelectableVirtualDir(Path project, Path selected,
                                                      String javaSourcePath, String javaResourcePath) {
        String relative = project.relativize(selected).toString().replace(File.separatorChar, '/');
        if ("".equals(relative) || "src".equals(relative) || "src/main".equals(relative)) {
            return true;
        }
        String javaSrc = StrUtil.isBlank(javaSourcePath) ? "src/main/java" : javaSourcePath.replace('\\', '/');
        String resourceDir = StrUtil.isBlank(javaResourcePath) ? "src/main/resources" : javaResourcePath.replace('\\', '/');
        return relative.equals(javaSrc) || relative.startsWith(javaSrc + "/")
                || relative.equals(resourceDir) || relative.startsWith(resourceDir + "/");
    }

    private static void requireWithin(Path selected, Path base) {
        if (!selected.startsWith(base)) {
            throw new IllegalArgumentException("所选目录必须位于 " + base + " 内");
        }
    }

    private static String toRelative(Path base, Path selected, boolean asPackage) {
        String relative = base.relativize(selected).toString()
                .replace(File.separatorChar, asPackage ? '.' : '/');
        if (StrUtil.isBlank(relative)) {
            return "";
        }
        if (asPackage) {
            validatePackageName(relative);
        }
        return relative;
    }

    private static String toPackage(Path base, Path selected) {
        String relative = toRelative(base, selected, true);
        if (StrUtil.isBlank(relative)) {
            throw new IllegalArgumentException("请选择基准目录的子目录，不能选择基准目录本身");
        }
        return relative;
    }

    private static void validatePackageName(String packageName) {
        for (String segment : packageName.split("\\.")) {
            if (!segment.matches(JAVA_PACKAGE_SEGMENT)) {
                throw new IllegalArgumentException("目录名不是合法的 Java 包名段：" + segment);
            }
        }
    }

    /**
     * 每次展开某节点时收起其所有子孙，保证点击箭头只展开当前层的下一级
     */
    private static void attachOneLevelExpansion(TreeItem<String> item) {
        item.expandedProperty().addListener((observable, oldValue, newValue) -> {
            if (Boolean.TRUE.equals(newValue)) {
                collapseDescendants(item);
            }
        });
    }

    private static void collapseDescendants(TreeItem<String> item) {
        for (TreeItem<String> child : item.getChildren()) {
            child.setExpanded(false);
            collapseDescendants(child);
        }
    }

    /**
     * 虚拟目录节点（磁盘上尚未创建，提供展示与点选回填）
     */
    private static class VirtualDirTreeItem extends TreeItem<String> {

        private final Path path;
        private boolean configured;

        VirtualDirTreeItem(String value, Path path) {
            super(value);
            this.path = path;
            attachOneLevelExpansion(this);
        }

        Path getPath() {
            return path;
        }

        boolean isConfigured() {
            return configured;
        }

        void setConfigured(boolean configured) {
            this.configured = configured;
        }

        @Override
        public boolean isLeaf() {
            return getChildren().isEmpty();
        }
    }

    /**
     * 懒加载目录节点
     */
    private static class LazyDirTreeItem extends TreeItem<String> {

        private final Path path;
        private boolean childrenLoaded;

        LazyDirTreeItem(String value, Path path) {
            super(value);
            this.path = path;
            attachOneLevelExpansion(this);
        }

        @Override
        public boolean isLeaf() {
            if (!childrenLoaded) {
                loadChildren();
            }
            return getChildren().isEmpty();
        }

        @Override
        public ObservableList<TreeItem<String>> getChildren() {
            if (!childrenLoaded) {
                loadChildren();
            }
            return super.getChildren();
        }

        private void loadChildren() {
            if (childrenLoaded) {
                return;
            }
            childrenLoaded = true;
            File[] files = path.toFile().listFiles();
            if (files == null) {
                return;
            }
            List<File> dirs = new ArrayList<>();
            for (File file : files) {
                if (file.isDirectory() && !file.isHidden() && !EXCLUDED_DIRS.contains(file.getName())) {
                    dirs.add(file);
                }
            }
            dirs.sort(Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
            for (File dir : dirs) {
                super.getChildren().add(new LazyDirTreeItem(dir.getAbsolutePath(), dir.toPath()));
            }
        }
    }

}
