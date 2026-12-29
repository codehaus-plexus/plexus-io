package org.codehaus.plexus.components.io.internal;

import java.io.File;

/**
 * A list of patterns to be matched, ported from {@code MatchPatterns} of plexus-utils 3.7.0.
 */
public final class MatchPatterns {
    private final MatchPattern[] patterns;

    private MatchPatterns(MatchPattern[] patterns) {
        this.patterns = patterns;
    }

    public static MatchPatterns from(String... sources) {
        MatchPattern[] patterns = new MatchPattern[sources.length];
        for (int i = 0; i < sources.length; i++) {
            patterns[i] = new MatchPattern(sources[i]);
        }
        return new MatchPatterns(patterns);
    }

    public boolean matches(String name, boolean isCaseSensitive) {
        return matches(name, SelectorUtils.tokenizePathToCharArray(name, File.separator), isCaseSensitive);
    }

    boolean matches(String name, char[][] tokenizedName, boolean isCaseSensitive) {
        for (MatchPattern pattern : patterns) {
            if (pattern.matchPath(name, tokenizedName, isCaseSensitive)) {
                return true;
            }
        }
        return false;
    }

    boolean matchesPatternStart(String name, boolean isCaseSensitive) {
        for (MatchPattern pattern : patterns) {
            if (pattern.matchPatternStart(name, isCaseSensitive)) {
                return true;
            }
        }
        return false;
    }
}
