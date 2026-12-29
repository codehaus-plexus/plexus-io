package org.codehaus.plexus.components.io.internal;

/*
 * Copyright The Codehaus Foundation.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import java.io.File;

/**
 * A pattern that is tokenized once, ported from {@code MatchPattern} of plexus-utils 3.7.0.
 */
final class MatchPattern {
    private final String source;

    private final String regexPattern;

    private final char[][] tokenized;

    MatchPattern(String source) {
        regexPattern = SelectorUtils.isRegexPrefixedPattern(source) ? SelectorUtils.stripRegexHandler(source) : null;
        this.source = SelectorUtils.isAntPrefixedPattern(source) ? SelectorUtils.stripAntHandler(source) : source;
        tokenized = SelectorUtils.tokenizePathToCharArray(this.source, File.separator);
    }

    boolean matchPath(String str, char[][] strDirs, boolean isCaseSensitive) {
        if (regexPattern != null) {
            return str.matches(regexPattern);
        } else {
            return SelectorUtils.matchAntPathPattern(tokenized, strDirs, isCaseSensitive);
        }
    }

    boolean matchPatternStart(String str, boolean isCaseSensitive) {
        if (regexPattern != null) {
            // Regular expressions cannot be matched partially, so any directory may hold a match.
            return true;
        } else {
            String altStr = str.replace('\\', '/');

            return matchPatternStart(str, File.separator, isCaseSensitive)
                    || matchPatternStart(altStr, "/", isCaseSensitive);
        }
    }

    private boolean matchPatternStart(String str, String separator, boolean isCaseSensitive) {
        // A pattern and a name must agree on whether they start with a separator.
        if (str.startsWith(separator) != source.startsWith(separator)) {
            return false;
        }
        return SelectorUtils.matchAntPathPatternStart(tokenized, str, separator, isCaseSensitive);
    }
}
