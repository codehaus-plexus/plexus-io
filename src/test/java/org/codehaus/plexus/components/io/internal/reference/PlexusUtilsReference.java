package org.codehaus.plexus.components.io.internal.reference;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import org.codehaus.plexus.util.DirectoryScanner;
import org.codehaus.plexus.util.FileUtils;
import org.codehaus.plexus.util.MatchPatterns;
import org.codehaus.plexus.util.SelectorUtils;

/**
 * The plexus-utils behaviour that the classes in the internal package replace. It lives apart from the
 * test because the class names are the same.
 */
public final class PlexusUtilsReference {

    private PlexusUtilsReference() {}

    public static String[] defaultExcludes() {
        return FileUtils.getDefaultExcludes();
    }

    public static boolean matches(String[] patterns, String name, boolean caseSensitive) {
        return MatchPatterns.from(patterns).matches(name, caseSensitive);
    }

    public static boolean matchesPatternStart(String[] patterns, String name, boolean caseSensitive) {
        return MatchPatterns.from(patterns).matchesPatternStart(name, caseSensitive);
    }

    public static boolean matchPath(String pattern, String name, boolean caseSensitive) {
        return SelectorUtils.matchPath(pattern, name, caseSensitive);
    }

    public static List<String> fileAndDirectoryNames(File directory) throws IOException {
        return FileUtils.getFileAndDirectoryNames(directory, null, null, true, true, true, true);
    }

    /**
     * Runs a scan and returns the included files, the included directories and the directories that
     * are not included but could hold an included file.
     */
    public static List<List<String>> scan(
            File basedir,
            String[] includes,
            String[] excludes,
            boolean defaultExcludes,
            boolean caseSensitive,
            boolean followSymlinks,
            Comparator<String> comparator) {
        Scanner scanner = new Scanner();
        if (basedir != null) {
            scanner.setBasedir(basedir);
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

        List<List<String>> result = new ArrayList<>();
        result.add(Arrays.asList(scanner.getIncludedFiles()));
        result.add(Arrays.asList(scanner.getIncludedDirectories()));
        result.add(scanner.potentialParents());
        return result;
    }

    private static final class Scanner extends DirectoryScanner {
        List<String> potentialParents() {
            List<String> result = new ArrayList<>();
            for (String dir : dirsNotIncluded) {
                if (couldHoldIncluded(dir)) {
                    result.add(dir);
                }
            }
            return result;
        }
    }
}
