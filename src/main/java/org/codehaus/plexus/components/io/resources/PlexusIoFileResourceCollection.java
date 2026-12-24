package org.codehaus.plexus.components.io.resources;

/*
 * Copyright 2007 The Codehaus Foundation.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import javax.inject.Named;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;

import org.codehaus.plexus.components.io.attributes.FileAttributes;
import org.codehaus.plexus.components.io.attributes.PlexusIoResourceAttributes;
import org.codehaus.plexus.components.io.attributes.SimpleResourceAttributes;
import org.codehaus.plexus.components.io.filemappers.PrefixFileMapper;
import org.codehaus.plexus.components.io.functions.PlexusIoResourceConsumer;
import org.codehaus.plexus.util.DirectoryScanner;

/**
 * Implementation of {@link PlexusIoResourceCollection} for the set
 * of files in a common directory.
 */
@Named(PlexusIoFileResourceCollection.ROLE_HINT)
public class PlexusIoFileResourceCollection extends AbstractPlexusIoResourceCollectionWithAttributes {
    /**
     * Role hint of this component
     */
    public static final String ROLE_HINT = "files";

    private File baseDir;

    private boolean isFollowingSymLinks = true;

    /**
     * @since 3.2.0
     */
    private Comparator<String> filenameComparator;

    public PlexusIoFileResourceCollection() {}

    @Override
    public PlexusIoResource resolve(final PlexusIoResource resource) throws IOException {
        return resource;
    }

    @Override
    public InputStream getInputStream(PlexusIoResource resource) throws IOException {
        return resource.getContents();
    }

    @Override
    public String getName(PlexusIoResource resource) {
        return resource.getName();
    }

    /**
     * @param baseDir The base directory of the file collection
     */
    public void setBaseDir(File baseDir) {
        this.baseDir = baseDir;
    }

    /**
     * @return Returns the file collections base directory.
     */
    public File getBaseDir() {
        return baseDir;
    }

    /**
     * @return Returns, whether symbolic links should be followed.
     * Defaults to true.
     */
    public boolean isFollowingSymLinks() {
        return isFollowingSymLinks;
    }

    /**
     * @param pIsFollowingSymLinks whether symbolic links should be followed
     */
    @SuppressWarnings({"UnusedDeclaration"})
    public void setFollowingSymLinks(boolean pIsFollowingSymLinks) {
        isFollowingSymLinks = pIsFollowingSymLinks;
    }

    public void setDefaultAttributes(
            final int uid,
            final String userName,
            final int gid,
            final String groupName,
            final int fileMode,
            final int dirMode) {
        setDefaultFileAttributes(createDefaults(uid, userName, gid, groupName, fileMode));

        setDefaultDirAttributes(createDefaults(uid, userName, gid, groupName, dirMode));
    }

    public void setOverrideAttributes(
            final int uid,
            final String userName,
            final int gid,
            final String groupName,
            final int fileMode,
            final int dirMode) {
        setOverrideFileAttributes(createDefaults(uid, userName, gid, groupName, fileMode));

        setOverrideDirAttributes(createDefaults(uid, userName, gid, groupName, dirMode));
    }

    private static PlexusIoResourceAttributes createDefaults(
            final int uid, final String userName, final int gid, final String groupName, final int mode) {
        return new SimpleResourceAttributes(
                uid, userName, gid, groupName, mode >= 0 ? mode : PlexusIoResourceAttributes.UNKNOWN_OCTAL_MODE);
    }

    @Override
    public void setPrefix(String prefix) {
        char nonSeparator = File.separatorChar == '/' ? '\\' : '/';
        super.setPrefix(prefix == null ? null : prefix.replace(nonSeparator, File.separatorChar));
    }

    private void addResources(
            List<PlexusIoResource> result, String[] resources, Set<String> dirsWithFiles, boolean select)
            throws IOException {

        final File dir = getBaseDir();
        for (String name : resources) {
            String sourceDir = name.replace('\\', '/');
            File f = new File(dir, sourceDir);

            FileAttributes fattrs = new FileAttributes(f, isFollowingSymLinks());
            PlexusIoResourceAttributes attrs = mergeAttributes(fattrs, fattrs.isDirectory());

            // File mappers reject the empty name of the base directory; only the prefix applies to it.
            String remappedName =
                    name.isEmpty() ? PrefixFileMapper.getMappedFileName(getPrefix(), name) : getName(name);

            PlexusIoResource resource =
                    ResourceFactory.createResource(f, remappedName, null, getStreamTransformer(), attrs);

            if (select && !isSelected(resource)) {
                continue;
            }
            result.add(resource);
            if (dirsWithFiles != null) {
                addParentDirs(dirsWithFiles, sourceDir);
            }
        }
    }

    private static void addParentDirs(Set<String> dirsWithFiles, String fileName) {
        int slash = fileName.lastIndexOf('/');
        while (slash >= 0) {
            dirsWithFiles.add(fileName.substring(0, slash));
            fileName = fileName.substring(0, slash);
            slash = fileName.lastIndexOf('/');
        }
        dirsWithFiles.add("");
    }

    @Override
    public Stream stream() {
        return new Stream() {
            @Override
            public void forEach(PlexusIoResourceConsumer resourceConsumer) throws IOException {
                Iterator<PlexusIoResource> resources = getResources();
                while (resources.hasNext()) {
                    PlexusIoResource next = resources.next();
                    if (isSelected(next)) {
                        resourceConsumer.accept(next);
                    }
                }
                if (resources instanceof Closeable) {
                    ((Closeable) resources).close();
                }
            }

            public void forEach(ExecutorService es, final PlexusIoResourceConsumer resourceConsumer)
                    throws IOException {
                Iterator<PlexusIoResource> resources = getResources();
                while (resources.hasNext()) {
                    final PlexusIoResource next = resources.next();
                    Callable future = new Callable() {
                        @Override
                        public Object call() throws Exception {
                            resourceConsumer.accept(next);
                            return this;
                        }
                    };
                    es.submit(future);
                }
                if (resources instanceof Closeable) {
                    ((Closeable) resources).close();
                }
            }
        };
    }

    @Override
    public Iterator<PlexusIoResource> getResources() throws IOException {
        final DirectoryScanner ds = scan();
        final Set<String> dirsWithFiles = new LinkedHashSet<>();
        dirsWithFiles.add("");
        final List<PlexusIoResource> files = new ArrayList<>();
        addResources(files, ds.getIncludedFiles(), dirsWithFiles, true);

        final List<PlexusIoResource> result = new ArrayList<>();
        String[] dirs = isIncludingEmptyDirectories() ? ds.getIncludedDirectories() : directoryNames(dirsWithFiles);
        addResources(result, dirs, null, true);
        result.addAll(files);
        return result.iterator();
    }

    @Override
    public long getLastModified() throws IOException {
        final Scanner ds = scan();
        final Set<String> dirsWithFiles = new LinkedHashSet<>();
        dirsWithFiles.add("");
        final List<PlexusIoResource> files = new ArrayList<>();
        addResources(files, ds.getIncludedFiles(), dirsWithFiles, true);

        // A directory is not necessarily a resource: include patterns need not match directory
        // names, and file selectors may reject them. Its timestamp still has to be considered,
        // because deleting the last file of a directory changes only that directory's timestamp.
        for (String dir : ds.getIncludedDirectories()) {
            dirsWithFiles.add(dir.replace('\\', '/'));
        }
        final List<PlexusIoResource> dirs = new ArrayList<>();
        addResources(dirs, directoryNames(dirsWithFiles), null, false);

        final List<PlexusIoResource> resources = new ArrayList<>(dirs);
        resources.addAll(files);
        long lastModified = maxLastModified(resources);

        // A directory that does not match the includes may have held a file before it was deleted.
        for (String dir : ds.getNotIncludedDirectories()) {
            Path path = new File(getBaseDir(), dir).toPath();
            if (!ds.couldHoldSelectedFile(dir) || !isFollowingSymLinks() && Files.isSymbolicLink(path)) {
                continue;
            }
            long l;
            try {
                l = Files.getLastModifiedTime(path).toMillis();
            } catch (NoSuchFileException e) {
                // deleted since the scan
                l = PlexusIoResource.UNKNOWN_MODIFICATION_DATE;
            }
            if (l == PlexusIoResource.UNKNOWN_MODIFICATION_DATE
                    || lastModified == PlexusIoResource.UNKNOWN_MODIFICATION_DATE) {
                return PlexusIoResource.UNKNOWN_MODIFICATION_DATE;
            }
            lastModified = Math.max(lastModified, l);
        }
        return lastModified;
    }

    private String[] directoryNames(Set<String> dirsWithFiles) {
        List<String> dirs = new ArrayList<>(dirsWithFiles);
        if (filenameComparator != null) {
            dirs.sort(filenameComparator);
        } else {
            dirs.sort(Comparator.naturalOrder());
        }
        return dirs.toArray(new String[0]);
    }

    private static long maxLastModified(List<PlexusIoResource> resources) {
        long lastModified = PlexusIoResource.UNKNOWN_MODIFICATION_DATE;
        for (PlexusIoResource resource : resources) {
            long l = resource.getLastModified();
            if (l == PlexusIoResource.UNKNOWN_MODIFICATION_DATE) {
                return PlexusIoResource.UNKNOWN_MODIFICATION_DATE;
            }
            if (l > lastModified) {
                lastModified = l;
            }
        }
        return lastModified;
    }

    private static class Scanner extends DirectoryScanner {
        @Override
        protected void slowScan() {
            // Only visits directories that cannot hold a file matching the includes.
        }

        boolean couldHoldSelectedFile(String dir) {
            if (!couldHoldIncluded(dir)) {
                return false;
            }
            for (String exclude : excludes) {
                // Other patterns may match the directory but not every file below it.
                if (exclude.endsWith(File.separator + "**") && matchPath(exclude, dir, isCaseSensitive)) {
                    return false;
                }
            }
            return true;
        }
    }

    private Scanner scan() {
        final Scanner ds = new Scanner();
        final File dir = getBaseDir();
        ds.setBasedir(dir);
        final String[] inc = getIncludes();
        if (inc != null && inc.length > 0) {
            ds.setIncludes(inc);
        }
        final String[] exc = getExcludes();
        if (exc != null && exc.length > 0) {
            ds.setExcludes(exc);
        }
        if (isUsingDefaultExcludes()) {
            ds.addDefaultExcludes();
        }
        ds.setCaseSensitive(isCaseSensitive());
        ds.setFollowSymlinks(isFollowingSymLinks());
        ds.setFilenameComparator(filenameComparator);
        ds.scan();
        return ds;
    }

    @Override
    public boolean isConcurrentAccessSupported() {
        return true;
    }

    /**
     * @since 3.2.0
     */
    public void setFilenameComparator(Comparator<String> filenameComparator) {
        this.filenameComparator = filenameComparator;
    }
}
