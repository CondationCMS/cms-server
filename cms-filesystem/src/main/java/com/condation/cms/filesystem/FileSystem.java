package com.condation.cms.filesystem;

/*-
 * #%L
 * CMS FileSystem
 * %%
 * Copyright (C) 2023 - 2026 CondationCMS
 * %%
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 * 
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 * 
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 * #L%
 */
import com.condation.cms.api.Constants;
import com.condation.cms.api.ModuleFileSystem;
import com.condation.cms.api.db.ContentNode;
import com.condation.cms.api.db.ContentQuery;
import com.condation.cms.api.db.DBFileSystem;
import com.condation.cms.api.db.cms.ReadOnlyFile;
import com.condation.cms.api.eventbus.events.ContentChangedEvent;
import com.condation.cms.api.eventbus.events.InvalidateContentCacheEvent;
import com.condation.cms.api.eventbus.events.InvalidateTemplateCacheEvent;
import com.condation.cms.api.eventbus.events.ReIndexContentMetaDataEvent;
import com.condation.cms.api.eventbus.events.TemplateChangedEvent;
import com.condation.cms.api.exceptions.AccessNotAllowedException;
import com.condation.cms.api.utils.PathUtil;
import com.condation.cms.filesystem.metadata.PageMetaData;
import com.condation.cms.filesystem.metadata.persistent.PersistentMetaData;
import com.condation.elements.events.api.EventBus;
import com.condation.elements.logging.MdcScope;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.FileVisitor;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDate;
import java.time.Duration;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

/**
 *
 * @author t.marx
 */
@Slf4j
public class FileSystem implements ModuleFileSystem, DBFileSystem {

    private static final Duration CONTENT_CHANGE_QUIET_PERIOD = Duration.ofMillis(200);

    private final String siteId;
    private final Path hostBaseDirectory;
    private final EventBus eventBus;
    final Function<Path, Map<String, Object>> contentParser;
    private Map<String, ?> indexFields;

    private MultiRootRecursiveWatcher fileWatcher;
    private ContentChangeCoordinator contentChangeCoordinator;
    private Path contentBase;

    @Getter
    private MetaData metaData;

    public FileSystem(
            String siteId,
            Path hostBaseDirectory,
            EventBus eventBus,
            Function<Path, Map<String, Object>> contentParser) {
        this(siteId, hostBaseDirectory, eventBus, contentParser, Map.of());
    }

    public FileSystem(
            String siteId,
            Path hostBaseDirectory,
            EventBus eventBus,
            Function<Path, Map<String, Object>> contentParser,
            Map<String, ?> indexFields) {
        this.siteId = siteId;
        this.hostBaseDirectory = hostBaseDirectory;
        this.eventBus = eventBus;
        this.contentParser = contentParser;
        this.indexFields = indexFields == null ? Map.of() : Map.copyOf(indexFields);
    }

    @Override
    public Path hostBase() {
        return hostBaseDirectory;
    }

    protected <T> ContentQuery<T> query(final BiFunction<ContentNode, Integer, T> nodeMapper) {
        return metaData.query(nodeMapper);
    }

    protected <T> ContentQuery<T> query(final String startURI, final BiFunction<ContentNode, Integer, T> nodeMapper) {
        return metaData.query(startURI, nodeMapper);
    }

    protected boolean isVisible(final String uri) {
        var node = metaData.byPath(uri);
        if (node.isEmpty()) {
            return false;
        }
        var n = node.get();
        return PageMetaData.isVisible(n);
    }

    @Override
    public Optional<Map<String, Object>> getMeta(final String uri) {
        var node = metaData.byPath(uri);
        if (node.isEmpty()) {
            return Optional.empty();
        }
        var n = node.get();
        return Optional.of(n.data());
    }

    public void shutdown() {
        if (fileWatcher != null) {
            fileWatcher.stop();
        }
        if (contentChangeCoordinator != null) {
            contentChangeCoordinator.close();
        }
        if (metaData != null) {
            try {
                metaData.close();
            } catch (IOException ex) {
                log.error("", ex);
                throw new RuntimeException(ex);
            }
        }
    }

    @Override
    public Path resolve(String path) {
        final Path resolved = hostBaseDirectory.resolve(path);
        if (!PathUtil.isChild(hostBaseDirectory, resolved)) {
            throw new AccessNotAllowedException("access outside host package not allowed");
        }
        return resolved;
    }

    @Override
    public String loadContent(final Path file) throws IOException {
        return loadContent(file, StandardCharsets.UTF_8);
    }

    @Override
    public List<String> loadLines(final Path file) throws IOException {
        return loadLines(file, StandardCharsets.UTF_8);
    }

    @Override
    public String loadContent(final Path file, final Charset charset) throws IOException {
        return Files.readString(file, charset);
    }

    @Override
    public List<String> loadLines(final Path file, final Charset charset) throws IOException {
        return Files.readAllLines(file, charset);
    }

    public List<ContentNode> listDirectories(final Path base, final String start) {
        var startPath = base.resolve(start);
        String folder = PathUtil.toRelativePath(startPath, contentBase);

        return listDirectories(folder);
    }

    public List<ContentNode> listDirectories(final String folder) {
        List<ContentNode> nodes = new ArrayList<>();

        if ("".equals(folder)) {
            metaData.getTree().values()
                    .stream()
                    .filter(node -> node.isDirectory())
                    .forEach((node) -> {
                        nodes.add(node);
                    });
        } else if (folder.contains("/")) {
            ContentNode node = null;
            var parts = folder.split("\\/");
            for (var part : parts) {
                if (node == null) {
                    node = metaData.getTree().get(part);
                } else {
                    node = node.children().get(part);
                }
            }
            if (node != null) {
                node.children().values()
                        .stream()
                        .filter(n -> n.isDirectory())
                        .forEach((n) -> {
                            nodes.add(n);
                        });
            }
        } else {
            metaData.getTree().get(folder).children().values()
                    .stream()
                    .filter(node -> node.isDirectory())
                    .forEach((node) -> {
                        nodes.add(node);
                    });
        }

        return nodes;
    }

    public List<ContentNode> listContent(final Path base, final String start) {
        var startPath = base.resolve(start);
        String folder = PathUtil.toRelativePath(startPath, contentBase);

        return listContent(folder);
    }

    public List<ContentNode> listContent(final String folder) {
        if ("".equals(folder)) {
            return metaData.listChildren("");
        } else {
            return metaData.listChildren(folder);
        }

    }

    public List<ContentNode> listSectionEntries(final Path contentFile) {
        return listSectionEntries(PathUtil.toRelativeFile(contentFile, contentBase));
    }

    public List<ContentNode> listSectionEntries(final String pagePath) {
        return metaData.listSectionEntries(pagePath);
    }

    private void addOrUpdateMetaData(Path file) {
        try {
            if (!Files.exists(file)) {
                return;
            }
            if (!PathUtil.isContentFile(file)) {
                return;
            }
            log.debug("update meta data for {}", file.toString());
            Map<String, Object> fileMeta = contentParser.apply(file);

            var uri = PathUtil.toRelativeFile(file, contentBase);

            var lastModified = LocalDate.ofInstant(Files.getLastModifiedTime(file).toInstant(), ZoneId.systemDefault());

            metaData.addFile(uri, fileMeta, lastModified);
        } catch (Exception e) {
            log.error(null, e);
        }
    }

    public void init() throws IOException {
        log.debug("init filesystem");

        this.metaData = new PersistentMetaData(this.hostBaseDirectory, indexFields);

        this.metaData.open();

        this.contentBase = resolve("content/");
        this.contentChangeCoordinator = new ContentChangeCoordinator(
                CONTENT_CHANGE_QUIET_PERIOD, this::processContentChanges);
        var templateBase = resolve("templates/");
        log.debug("init filewatcher");
        this.fileWatcher = new MultiRootRecursiveWatcher(siteId, List.of(contentBase, templateBase));
        fileWatcher.getPublisher(contentBase).subscribe(new MultiRootRecursiveWatcher.AbstractFileEventSubscriber() {
            @Override
            public void onNext(FileEvent item) {
                handleContentEvent(item);

                this.subscription.request(1);
            }
        });
        fileWatcher.getPublisher(templateBase).subscribe(new MultiRootRecursiveWatcher.AbstractFileEventSubscriber() {
            @Override
            public void onNext(FileEvent item) {
                MdcScope.forSite(siteId).run(() -> {
                    try {
                        eventBus.publish(new TemplateChangedEvent(item.file().toPath()));
                        eventBus.publish(new InvalidateTemplateCacheEvent());
                    } catch (Exception e) {
                        log.error("", e);
                    }
                });

                this.subscription.request(1);
            }
        });

        reInitFolder(contentBase);

        fileWatcher.start();

        eventBus.register(ReIndexContentMetaDataEvent.class, (event) -> {
            if (event.uri() == null) {
                contentChangeCoordinator.requestFullResync();
            } else {
                contentChangeCoordinator.submit(contentBase.resolve(event.uri()));
            }
        });
    }

    void handleContentEvent(FileEvent event) {
        if (event.type() == FileEvent.Type.OVERFLOW) {
            contentChangeCoordinator.requestFullResync();
        } else {
            contentChangeCoordinator.submit(event.file().toPath());
        }
    }

    @Override
    public void flushContentChanges() {
        contentChangeCoordinator.flushNow();
    }

    public void reindex(Map<String, ?> indexFields) {
        var fields = indexFields == null ? Map.<String, Object>of() : Map.copyOf(indexFields);
        if (metaData instanceof PersistentMetaData persistentMetaData) {
            persistentMetaData.configureIndexFields(fields);
        }
        this.indexFields = fields;
        contentChangeCoordinator.requestFullResync();
        contentChangeCoordinator.flushNow();
    }

    private void processContentChanges(boolean fullResync, Set<Path> paths) {
        MdcScope.forSite(siteId).run(() -> {
            try {
                if (fullResync) {
                    swapMetaData();
                    return;
                }

                var changedPaths = new LinkedHashSet<Path>();
                for (var path : paths) {
                    if (processContentPath(path)) {
                        changedPaths.add(path);
                    }
                }
                publishContentChanges(changedPaths);
            } catch (IOException ex) {
                log.error("error while processing content changes", ex);
            }
        });
    }

    private boolean processContentPath(Path path) throws IOException {
        if (Files.exists(path)) {
            if (Files.isDirectory(path)) {
                reInitFolder(path);
                return true;
            }
            if (PathUtil.isContentFile(path)) {
                addOrUpdateMetaData(path);
                return true;
            }
            return false;
        }

        var relativePath = PathUtil.toRelativeEntry(path, contentBase);
        if (metaData.byPath(relativePath).isEmpty() && metaData.findFolder(relativePath).isEmpty()) {
            return false;
        }
        metaData.removePath(relativePath);
        return true;
    }

    private void publishContentChanges(Collection<Path> paths) {
        if (paths.isEmpty()) {
            return;
        }
        paths.forEach(path -> eventBus.publish(new ContentChangedEvent(path)));
        eventBus.publish(new InvalidateContentCacheEvent());
    }

    private void swapMetaData() throws IOException {
        log.debug("rebuild metadata");
        metaData.clear();
        reInitFolder(contentBase);
        eventBus.publish(new ContentChangedEvent(contentBase));
        eventBus.publish(new InvalidateContentCacheEvent());
    }

    @Override
    public ReadOnlyFile contentBase() {
        var path = resolve(Constants.Folders.CONTENT);
        return new NIOReadOnlyFile(path, path);
    }

    @Override
    public ReadOnlyFile collectionsBase() {
        var path = resolve(Constants.Folders.COLLECTIONS);
        return new NIOReadOnlyFile(path, path);
    }

    @Override
    public ReadOnlyFile assetBase() {
        var path = resolve(Constants.Folders.ASSETS);
        return new NIOReadOnlyFile(path, path);
    }

    private void reInitFolder(final Path folder) throws IOException {

        if (metaData instanceof PersistentMetaData pMetaData) {
            pMetaData.startBatch();
        }
        try {
            long before = System.currentTimeMillis();
            Files.walkFileTree(folder, new FileVisitor<Path>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                    var uri = PathUtil.toRelativePath(dir, contentBase);

                    metaData.createDirectory(uri);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {

                    addOrUpdateMetaData(file);

                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exc) throws IOException {
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                    return FileVisitResult.CONTINUE;
                }
            });

            long after = System.currentTimeMillis();

            log.debug("loading metadata took " + (after - before) + "ms");
        } finally {
            if (metaData instanceof PersistentMetaData pMetaData) {
                pMetaData.stopBatch();
            }
        }
    }
}
