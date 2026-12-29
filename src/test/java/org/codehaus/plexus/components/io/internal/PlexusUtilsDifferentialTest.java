package org.codehaus.plexus.components.io.internal;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.codehaus.plexus.components.io.attributes.PlexusIoResourceAttributeUtils;
import org.codehaus.plexus.components.io.internal.reference.PlexusUtilsReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Runs the ported scanning and matching code and the plexus-utils original over the same input.
 */
class PlexusUtilsDifferentialTest {

    private static final String[] SEGMENTS = {
        "a", "A", "b", "ab", "abc", "a.txt", "A.TXT", ".svn", ".git", "x~", "CVS", "", " ", "*", "**", "?", "a*", "*b",
        "*.txt", "a?c", "?*", "*?*", "***", "a*b*c", "\u0130", "i", "\u00df"
    };

    private static final String[] SPECIAL_PATTERNS = {
        "",
        "/",
        "\\",
        "**",
        "**/**",
        "**/",
        "a/",
        "a\\",
        " a/b ",
        "%ant[a/**]",
        "%ant[a/]",
        "%ant[**\\*.txt]",
        "%ant[]",
        "%ant[a",
        "%regex[.*]",
        "%regex[a/.*]",
        "%regex[a\\\\.*]",
        "%regex[.*\\.txt]",
        "%regex[(?i)A.*]",
        "%regex[]",
        "%regex[a",
        "%regex[(]",
        "%regex[(]x"
    };

    private static final String[][] SCAN_PATTERNS = {
        null,
        {},
        {""},
        {"**"},
        {"*"},
        {"**/*.txt"},
        {"**/*.TXT"},
        {"a/"},
        {"a\\**"},
        {"a/b/*"},
        {"**/b/**"},
        {"/a/**"},
        {" a/** "},
        {null, "*.txt"},
        {null},
        {"a/b/c.txt", "d/?.txt"},
        {"%ant[a/**/*.txt]"},
        {"%regex[.*\\.txt]"},
        {"%regex[a/b/.*]"},
        {"%regex[a\\\\\\\\b\\\\\\\\.*]"},
        {"nomatch/**"}
    };

    private static final String[] TREE = {
        "root.txt",
        "ROOT2.TXT",
        "a/a.txt",
        "a/b/c.txt",
        "a/b/c.bin",
        "a/b/deep/er/f.txt",
        "d/x.txt",
        "d/b/y.txt",
        ".svn/entries",
        ".git/config",
        "d/CVS/Root",
        "d/file~",
        "d/#tmp#",
        "d/.#lock",
        "d/%x%",
        "d/._mac",
        "d/.DS_Store",
        "e/BitKeeper/k",
        "e/ChangeSet",
        "e/-darcs-backup0"
    };

    private static final String[] EMPTY_DIRS = {"empty", "a/b/empty", "d/SCCS"};

    @TempDir
    Path tempDir;

    @Test
    void defaultExcludesAreTheSame() {
        assertArrayEquals(PlexusUtilsReference.defaultExcludes(), DirectoryScanner.getDefaultExcludes());
    }

    @Test
    void patternsMatchTheSameNames() {
        Random random = new Random(42);
        List<String> patterns = new ArrayList<>(Arrays.asList(SPECIAL_PATTERNS));
        patterns.addAll(Arrays.asList(PlexusUtilsReference.defaultExcludes()));
        List<String> names = new ArrayList<>(Arrays.asList("", "/", "\\", "a/b.txt", "a\\b.txt", ".svn/entries"));
        for (int i = 0; i < 500; i++) {
            patterns.add(randomPath(random));
        }
        for (int i = 0; i < 400; i++) {
            names.add(randomPath(random));
        }

        for (String pattern : patterns) {
            String[] one = {pattern};
            for (String name : names) {
                for (boolean caseSensitive : new boolean[] {true, false}) {
                    Supplier<String> message = () -> "[" + pattern + "] [" + name + "] " + caseSensitive;
                    assertEquals(
                            outcome(() -> PlexusUtilsReference.matches(one, name, caseSensitive)),
                            outcome(() -> MatchPatterns.from(one).matches(name, caseSensitive)),
                            message);
                    assertEquals(
                            outcome(() -> PlexusUtilsReference.matchesPatternStart(one, name, caseSensitive)),
                            outcome(() -> MatchPatterns.from(one).matchesPatternStart(name, caseSensitive)),
                            message);
                    assertEquals(
                            outcome(() -> PlexusUtilsReference.matchPath(pattern, name, caseSensitive)),
                            outcome(() -> SelectorUtils.matchPath(pattern, name, caseSensitive)),
                            message);
                }
            }
        }
        assertEquals(
                PlexusUtilsReference.matches(new String[0], "a", true),
                MatchPatterns.from().matches("a", true));
    }

    @Test
    void scansReturnTheSameEntries() throws IOException {
        Path base = createTree(tempDir.resolve("tree"));
        for (String[] includes : SCAN_PATTERNS) {
            for (String[] excludes : SCAN_PATTERNS) {
                compareScans(base.toFile(), includes, excludes);
            }
        }
    }

    @Test
    void scansFollowSymbolicLinksTheSameWay() throws IOException {
        Path base = createTree(tempDir.resolve("tree"));
        Path outside = createTree(tempDir.resolve("outside"));
        link(base.resolve("fileLink.txt"), outside.resolve("root.txt"));
        link(base.resolve("dirLink"), outside.resolve("a"));
        link(base.resolve("broken"), tempDir.resolve("missing"));
        link(base.resolve("d/loop"), base.resolve("d"));
        Path baseLink = tempDir.resolve("baseLink");
        link(baseLink, base);

        String[][] patterns = {null, {"**/*.txt"}, {"dirLink/**"}, {"d/loop/*"}, {"*Link*"}};
        for (Path dir : Arrays.asList(base, baseLink)) {
            for (String[] includes : patterns) {
                for (String[] excludes : patterns) {
                    compareScans(dir.toFile(), includes, excludes);
                }
            }
            compareNames(dir.toFile());
        }
    }

    @Test
    void unusableBaseDirectoriesFailTheSameWay() throws IOException {
        File file = Files.createFile(tempDir.resolve("file")).toFile();
        for (File base : Arrays.asList(null, tempDir.resolve("missing").toFile(), file, new File(""))) {
            assertEquals(
                    outcome(() -> PlexusUtilsReference.scan(base, null, null, false, true, true, null)),
                    outcome(() -> scan(base, null, null, false, true, true, null)),
                    String.valueOf(base));
        }
    }

    @Test
    void unreadableDirectoriesAreTreatedTheSameWay() throws IOException {
        Path base = createTree(tempDir.resolve("tree"));
        assumeTrue(base.getFileSystem().supportedFileAttributeViews().contains("posix"));
        Path locked = base.resolve("a");
        Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("---------"));
        try {
            assumeFalse(Files.isReadable(locked), "running with permissions that ignore the mode");
            compareScans(base.toFile(), null, null);
            compareScans(locked.toFile(), null, null);
            compareNames(base.toFile());
        } finally {
            Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("rwx------"));
        }
    }

    @Test
    void fileAttributesAreListedForTheSamePathsInTheSameOrder() throws IOException {
        compareNames(createTree(tempDir.resolve("tree")).toFile());
        compareNames(Files.createDirectory(tempDir.resolve("nothing")).toFile());
    }

    private static void compareNames(File base) throws IOException {
        Map<String, ?> attributes = PlexusIoResourceAttributeUtils.getFileAttributesByPath(base, true);
        assertEquals(
                withoutDeepLoops(PlexusUtilsReference.fileAndDirectoryNames(base)),
                withoutDeepLoops(attributes.keySet()));
    }

    private static void compareScans(File base, String[] includes, String[] excludes) {
        List<Comparator<String>> comparators = Arrays.asList(null, Collections.reverseOrder());
        for (boolean defaultExcludes : new boolean[] {true, false}) {
            for (boolean caseSensitive : new boolean[] {true, false}) {
                for (boolean followSymlinks : new boolean[] {true, false}) {
                    for (Comparator<String> comparator : comparators) {
                        assertEquals(
                                outcome(() -> withoutDeepLoops(PlexusUtilsReference.scan(
                                        base,
                                        includes,
                                        excludes,
                                        defaultExcludes,
                                        caseSensitive,
                                        followSymlinks,
                                        comparator))),
                                outcome(() -> withoutDeepLoops(scan(
                                        base,
                                        includes,
                                        excludes,
                                        defaultExcludes,
                                        caseSensitive,
                                        followSymlinks,
                                        comparator))),
                                () -> base + " includes " + Arrays.toString(includes) + " excludes "
                                        + Arrays.toString(excludes) + " " + defaultExcludes + " " + caseSensitive
                                        + " " + followSymlinks + " " + comparator);
                    }
                }
            }
        }
    }

    private static List<List<String>> scan(
            File base,
            String[] includes,
            String[] excludes,
            boolean defaultExcludes,
            boolean caseSensitive,
            boolean followSymlinks,
            Comparator<String> comparator) {
        DirectoryScanner scanner = new DirectoryScanner();
        if (base != null) {
            scanner.setBasedir(base);
        }
        scanner.setIncludes(includes);
        scanner.setExcludes(excludes);
        if (defaultExcludes) {
            scanner.addDefaultExcludes();
        }
        scanner.setCaseSensitive(caseSensitive);
        scanner.setFollowSymlinks(followSymlinks);
        scanner.setFilenameComparator(comparator);
        scanner.scan();

        List<String> potentialParents = new ArrayList<>();
        for (String dir : scanner.dirsNotIncluded) {
            if (scanner.couldHoldIncluded(dir)) {
                potentialParents.add(dir);
            }
        }
        return Arrays.asList(
                Arrays.asList(scanner.getIncludedFiles()),
                Arrays.asList(scanner.getIncludedDirectories()),
                potentialParents);
    }

    private static List<List<String>> withoutDeepLoops(List<List<String>> scan) {
        return scan.stream().map(PlexusUtilsDifferentialTest::withoutDeepLoops).collect(Collectors.toList());
    }

    /**
     * Drops the paths that pass {@code d/loop} more than ten times. Near the limit of 40 links in a path, two
     * identical scans do not always see the same files on Linux.
     */
    private static List<String> withoutDeepLoops(Collection<String> paths) {
        return paths.stream()
                .filter(path -> path.split("loop", -1).length <= 11)
                .collect(Collectors.toList());
    }

    /** The result of a call, or the type and message of what it threw. */
    private static Object outcome(Supplier<?> call) {
        try {
            return call.get();
        } catch (RuntimeException e) {
            return e.getClass().getName() + ": " + e.getMessage();
        }
    }

    private static String randomPath(Random random) {
        String[] separators = {"/", "/", "\\", File.separator};
        StringBuilder path = new StringBuilder();
        if (random.nextInt(10) == 0) {
            path.append(separators[random.nextInt(separators.length)]);
        }
        int length = 1 + random.nextInt(4);
        for (int i = 0; i < length; i++) {
            if (i > 0) {
                path.append(separators[random.nextInt(separators.length)]);
            }
            path.append(SEGMENTS[random.nextInt(SEGMENTS.length)]);
        }
        if (random.nextInt(10) == 0) {
            path.append(separators[random.nextInt(separators.length)]);
        }
        return path.toString();
    }

    private static Path createTree(Path base) throws IOException {
        for (String name : TREE) {
            Path file = base.resolve(name);
            Files.createDirectories(file.getParent());
            Files.createFile(file);
        }
        for (String name : EMPTY_DIRS) {
            Files.createDirectories(base.resolve(name));
        }
        return base;
    }

    private static void link(Path link, Path target) throws IOException {
        try {
            Files.createSymbolicLink(link, target);
        } catch (UnsupportedOperationException | FileSystemException e) {
            assumeTrue(false, "symbolic links are not available: " + e);
        }
    }
}
