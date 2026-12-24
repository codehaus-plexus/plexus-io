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

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;

import org.codehaus.plexus.components.io.filemappers.FileMapper;
import org.codehaus.plexus.components.io.filemappers.PrefixFileMapper;
import org.codehaus.plexus.components.io.fileselectors.FileSelector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Arrays.asList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlexusIoFileResourceCollectionTest {
    private static final File SYMLINKS = new File("src/test/resources/symlinks/src");

    @Test
    void nullPrefixMeansNoPrefix() {
        PlexusIoFileResourceCollection collection = new PlexusIoFileResourceCollection();

        collection.setPrefix(null);

        assertNull(collection.getPrefix());
    }

    @Test
    void prefixUsesThePlatformSeparator() {
        PlexusIoFileResourceCollection collection = new PlexusIoFileResourceCollection();
        char other = File.separatorChar == '/' ? '\\' : '/';

        collection.setPrefix("a" + other + "b" + other);

        assertEquals("a" + File.separatorChar + "b" + File.separatorChar, collection.getPrefix());
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void followedSymlinkToFileIsCollectedAsFile() throws Exception {
        PlexusIoFileResourceCollection collection = collection(true, "symR");

        PlexusIoResource resource = single(collection);

        assertFalse(resource.isSymbolicLink(), "symR should not be reported as a symbolic link");
        assertInstanceOf(PlexusIoFileResource.class, resource);
        assertEquals("This file is a source. r r r filemode\n", contentOf(resource));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void unfollowedSymlinkToFileIsCollectedAsSymlink() throws Exception {
        PlexusIoFileResourceCollection collection = collection(false, "symR");

        PlexusIoResource resource = single(collection);

        assertTrue(resource.isSymbolicLink(), "symR should be reported as a symbolic link");
        assertInstanceOf(PlexusIoSymlinkResource.class, resource);
        assertEquals("fileR.txt", ((PlexusIoSymlinkResource) resource).getSymlinkDestination());
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void followedSymlinkToDirectoryIsTraversed() throws Exception {
        PlexusIoFileResourceCollection collection = collection(true, "symDir/**");

        List<PlexusIoResource> resources = all(collection);

        assertEquals(asList("symDir", "symDir/targetFile.txt"), names(resources));
        for (PlexusIoResource resource : resources) {
            assertFalse(resource.isSymbolicLink(), resource.getName() + " should not be reported as a symbolic link");
        }
        assertInstanceOf(PlexusIoFileResource.class, resources.get(1));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void unfollowedSymlinkToDirectoryIsNotTraversed() throws Exception {
        PlexusIoFileResourceCollection collection = collection(false, "symDir/**");

        List<PlexusIoResource> resources = all(collection);

        assertEquals(asList("symDir"), names(resources));
        assertTrue(resources.get(0).isSymbolicLink());
    }

    /**
     * A dangling symbolic link has no attributes to follow. Collecting it must not fail the whole scan.
     */
    @Test
    @DisabledOnOs(OS.WINDOWS)
    void danglingSymlinkDoesNotBreakCollection(@TempDir Path tempDir) throws Exception {
        Files.write(tempDir.resolve("aRegularFile.txt"), "content\n".getBytes(UTF_8));
        Files.createSymbolicLink(tempDir.resolve("dangling"), Paths.get("noSuchFile.txt"));

        PlexusIoFileResourceCollection collection = new PlexusIoFileResourceCollection();
        collection.setBaseDir(tempDir.toFile());
        collection.setFollowingSymLinks(true);

        List<String> names = new ArrayList<>();
        for (Iterator<PlexusIoResource> it = collection.getResources(); it.hasNext(); ) {
            names.add(it.next().getName());
        }

        assertTrue(names.contains("aRegularFile.txt"), "regular files must still be collected, got " + names);
    }

    @Test
    void includingEmptyDirectoriesFalseKeepsOnlyDirectoriesWithFiles(@TempDir Path tempDir) throws Exception {
        Path src = Files.createDirectories(tempDir.resolve("src/main/java"));
        Files.createDirectories(tempDir.resolve("empty"));
        Files.createDirectories(tempDir.resolve("src/empty"));
        Files.write(src.resolve("A.java"), "class A {}".getBytes(UTF_8));

        PlexusIoFileResourceCollection collection = collection(tempDir, false);

        assertEquals(
                new HashSet<>(asList("", "src", "src/main", "src/main/java", "src/main/java/A.java")),
                new HashSet<>(names(all(collection))));
    }

    @Test
    void includingEmptyDirectoriesTrueKeepsAllDirectories(@TempDir Path tempDir) throws Exception {
        Path src = Files.createDirectories(tempDir.resolve("src/main/java"));
        Files.createDirectories(tempDir.resolve("empty"));
        Files.createDirectories(tempDir.resolve("src/empty"));
        Files.write(src.resolve("A.java"), "class A {}".getBytes(UTF_8));

        PlexusIoFileResourceCollection collection = collection(tempDir, true);

        assertEquals(
                new HashSet<>(
                        asList("", "src", "src/main", "src/main/java", "src/main/java/A.java", "empty", "src/empty")),
                new HashSet<>(names(all(collection))));
    }

    @Test
    void includingEmptyDirectoriesFalseWithIncludesKeepsDirectoriesWithFiles(@TempDir Path tempDir) throws Exception {
        Path src = Files.createDirectories(tempDir.resolve("src/main/java"));
        Files.createDirectories(tempDir.resolve("empty"));
        Path file = src.resolve("A.java");
        Files.write(file, "class A {}".getBytes(UTF_8));
        long old = 1_000_000_000_000L;
        for (Path path : asList(
                tempDir, tempDir.resolve("empty"), tempDir.resolve("src"), tempDir.resolve("src/main"), src, file)) {
            Files.setLastModifiedTime(path, FileTime.fromMillis(old));
        }

        PlexusIoFileResourceCollection collection = collection(tempDir, false);
        collection.setIncludes(new String[] {"**/*.java"});

        assertEquals(
                new HashSet<>(asList("", "src", "src/main", "src/main/java", "src/main/java/A.java")),
                new HashSet<>(names(all(collection))));
        assertEquals(old, collection.getLastModified());

        Files.delete(file);

        assertTrue(collection.getLastModified() > old, "deleting the only java file must make the collection newer");
    }

    @Test
    void includingEmptyDirectoriesTrueWithIncludesNoticesDeletedFile(@TempDir Path tempDir) throws Exception {
        Path src = Files.createDirectories(tempDir.resolve("src/main/java"));
        Path file = src.resolve("A.java");
        Files.write(file, "class A {}".getBytes(UTF_8));
        long old = 1_000_000_000_000L;
        for (Path path : asList(tempDir, tempDir.resolve("src"), tempDir.resolve("src/main"), src, file)) {
            Files.setLastModifiedTime(path, FileTime.fromMillis(old));
        }

        PlexusIoFileResourceCollection collection = collection(tempDir, true);
        collection.setIncludes(new String[] {"**/*.java"});

        assertEquals(old, collection.getLastModified());

        Files.delete(file);

        assertTrue(collection.getLastModified() > old, "deleting the only java file must make the collection newer");
    }

    @Test
    void lastModifiedIgnoresDirectoriesThatCannotHoldSelectedFiles(@TempDir Path tempDir) throws Exception {
        long old = 1_000_000_000_000L;
        Path file = Files.createDirectories(tempDir.resolve("src")).resolve("A.java");
        Files.write(file, "class A {}".getBytes(UTF_8));
        // not matched by the includes, excluded by the user, excluded by default
        Files.createDirectories(tempDir.resolve("vendor"));
        Files.createDirectories(tempDir.resolve("src/build"));
        Files.createDirectories(tempDir.resolve("src/.git"));
        for (Path path : asList(file, file.getParent(), tempDir)) {
            Files.setLastModifiedTime(path, FileTime.fromMillis(old));
        }

        PlexusIoFileResourceCollection collection = collection(tempDir, true);
        collection.setIncludes(new String[] {"src/**/*.java"});
        collection.setExcludes(new String[] {"src/build/**"});

        assertEquals(old, collection.getLastModified());
    }

    @Test
    void lastModifiedNoticesDeletedFileWhenExcludesDoNotMatchIt(@TempDir Path tempDir) throws Exception {
        long old = 1_000_000_000_000L;
        for (boolean includingEmptyDirectories : new boolean[] {true, false}) {
            for (String exclude : asList("src/build", "src/*", "**/* *")) {
                Path src = Files.createDirectories(tempDir.resolve("src"));
                Path file = Files.createDirectories(src.resolve("build")).resolve("A.java");
                Files.write(file, "class A {}".getBytes(UTF_8));
                for (Path path : asList(file, file.getParent(), src, tempDir)) {
                    Files.setLastModifiedTime(path, FileTime.fromMillis(old));
                }

                PlexusIoFileResourceCollection collection = collection(tempDir, includingEmptyDirectories);
                collection.setIncludes(new String[] {"**/*.java"});
                collection.setExcludes(new String[] {exclude});
                assertEquals(old, collection.getLastModified());

                Files.delete(file);

                assertTrue(collection.getLastModified() > old, "missed the deletion with the exclude " + exclude);
            }
        }
    }

    @Test
    void lastModifiedIncludesDirectoriesRejectedBySelectors(@TempDir Path tempDir) throws Exception {
        Path src = Files.createDirectories(tempDir.resolve("src"));
        Path file = src.resolve("A.java");
        Files.write(file, "class A {}".getBytes(UTF_8));
        long old = 1_000_000_000_000L;
        for (Path path : asList(tempDir, src, file)) {
            Files.setLastModifiedTime(path, FileTime.fromMillis(old));
        }

        PlexusIoFileResourceCollection collection = collection(tempDir, false);
        collection.setFileSelectors(new FileSelector[] {fileInfo -> !fileInfo.isDirectory()});

        assertEquals(asList("src/A.java"), names(all(collection)));
        assertEquals(old, collection.getLastModified());

        long newer = Math.max(System.currentTimeMillis(), old) + 60_000;
        Files.setLastModifiedTime(src, FileTime.fromMillis(newer));

        assertTrue(collection.getLastModified() >= newer, "a deselected directory's timestamp must still count");
    }

    @Test
    void includingEmptyDirectoriesFalseWorksWithFileMapper(@TempDir Path tempDir) throws Exception {
        Path src = Files.createDirectories(tempDir.resolve("src"));
        Files.write(src.resolve("A.java"), "class A {}".getBytes(UTF_8));
        PrefixFileMapper mapper = new PrefixFileMapper();
        mapper.setPrefix("pre/");

        PlexusIoFileResourceCollection collection = collection(tempDir, false);
        collection.setFileMappers(new FileMapper[] {mapper});

        assertEquals(new HashSet<>(asList("", "pre/src", "pre/src/A.java")), new HashSet<>(names(all(collection))));
        assertTrue(collection.getLastModified() > 0);
    }

    @Test
    void directoryOrderFollowsFilenameComparator(@TempDir Path tempDir) throws Exception {
        Path src = Files.createDirectories(tempDir.resolve("src"));
        Files.write(src.resolve("A.java"), "class A {}".getBytes(UTF_8));

        PlexusIoFileResourceCollection collection = collection(tempDir, false);
        collection.setFilenameComparator(Comparator.reverseOrder());

        assertEquals(asList("src", "", "src/A.java"), names(all(collection)));
    }

    @Test
    void lastModifiedIncludesDirectoriesWithoutFiles(@TempDir Path tempDir) throws Exception {
        Path empty = Files.createDirectories(tempDir.resolve("empty"));
        Files.write(tempDir.resolve("A.java"), "class A {}".getBytes(UTF_8));
        PlexusIoFileResourceCollection collection = collection(tempDir, false);

        long before = collection.getLastModified();
        long newer = Math.max(System.currentTimeMillis(), before) + 60_000;
        Files.setLastModifiedTime(empty, FileTime.fromMillis(newer));

        assertTrue(
                collection.getLastModified() > before,
                "changing a directory without files must make the collection newer");
    }

    @Test
    void emptyCollectionHasKnownLastModified(@TempDir Path tempDir) throws Exception {
        long old = 1_000_000_000_000L;
        Files.setLastModifiedTime(tempDir, FileTime.fromMillis(old));

        PlexusIoFileResourceCollection collection = collection(tempDir, false);

        assertEquals(old, collection.getLastModified());
    }

    @Test
    void deletingLastFileChangesLastModified(@TempDir Path tempDir) throws Exception {
        Path src = Files.createDirectories(tempDir.resolve("src"));
        Path file = src.resolve("A.java");
        Files.write(file, "class A {}".getBytes(UTF_8));
        long old = 1_000_000_000_000L;
        Files.setLastModifiedTime(tempDir, FileTime.fromMillis(old));
        Files.setLastModifiedTime(src, FileTime.fromMillis(old));
        Files.setLastModifiedTime(file, FileTime.fromMillis(old));

        PlexusIoFileResourceCollection collection = collection(tempDir, false);

        assertEquals(old, collection.getLastModified());
        Files.delete(file);

        assertTrue(collection.getLastModified() > old, "deleting the last file must make the collection newer");
    }

    private static PlexusIoFileResourceCollection collection(Path baseDir, boolean includingEmptyDirectories) {
        PlexusIoFileResourceCollection collection = new PlexusIoFileResourceCollection();
        collection.setBaseDir(baseDir.toFile());
        collection.setIncludingEmptyDirectories(includingEmptyDirectories);
        return collection;
    }

    private static PlexusIoFileResourceCollection collection(boolean followSymlinks, String include) {
        PlexusIoFileResourceCollection collection = new PlexusIoFileResourceCollection();
        collection.setBaseDir(SYMLINKS);
        collection.setFollowingSymLinks(followSymlinks);
        collection.setIncludes(new String[] {include});
        return collection;
    }

    private static List<PlexusIoResource> all(PlexusIoFileResourceCollection collection) throws Exception {
        List<PlexusIoResource> resources = new ArrayList<>();
        for (Iterator<PlexusIoResource> it = collection.getResources(); it.hasNext(); ) {
            resources.add(it.next());
        }
        return resources;
    }

    private static PlexusIoResource single(PlexusIoFileResourceCollection collection) throws Exception {
        List<PlexusIoResource> resources = all(collection);
        assertEquals(1, resources.size(), "expected exactly one resource, got " + resources);
        return resources.get(0);
    }

    private static List<String> names(List<PlexusIoResource> resources) {
        List<String> names = new ArrayList<>();
        for (PlexusIoResource resource : resources) {
            names.add(resource.getName().replace('\\', '/'));
        }
        return names;
    }

    private static String contentOf(PlexusIoResource resource) throws Exception {
        try (InputStream in = resource.getContents()) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), UTF_8);
        }
    }
}
