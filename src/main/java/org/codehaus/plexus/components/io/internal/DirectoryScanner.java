package org.codehaus.plexus.components.io.internal;

/*
 * The Apache Software License, Version 1.1
 *
 * Copyright (c) 2000-2003 The Apache Software Foundation.  All rights
 * reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions
 * are met:
 *
 * 1. Redistributions of source code must retain the above copyright
 *    notice, this list of conditions and the following disclaimer.
 *
 * 2. Redistributions in binary form must reproduce the above copyright
 *    notice, this list of conditions and the following disclaimer in
 *    the documentation and/or other materials provided with the
 *    distribution.
 *
 * 3. The end-user documentation included with the redistribution, if
 *    any, must include the following acknowledgement:
 *       "This product includes software developed by the
 *        Apache Software Foundation (http://www.codehaus.org/)."
 *    Alternately, this acknowledgement may appear in the software itself,
 *    if and wherever such third-party acknowledgements normally appear.
 *
 * 4. The names "Ant" and "Apache Software
 *    Foundation" must not be used to endorse or promote products derived
 *    from this software without prior written permission. For written
 *    permission, please contact codehaus@codehaus.org.
 *
 * 5. Products derived from this software may not be called "Apache"
 *    nor may "Apache" appear in their names without prior written
 *    permission of the Apache Group.
 *
 * THIS SOFTWARE IS PROVIDED ``AS IS'' AND ANY EXPRESSED OR IMPLIED
 * WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES
 * OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED.  IN NO EVENT SHALL THE APACHE SOFTWARE FOUNDATION OR
 * ITS CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
 * SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
 * LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF
 * USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
 * OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT
 * OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF
 * SUCH DAMAGE.
 * ====================================================================
 *
 * This software consists of voluntary contributions made by many
 * individuals on behalf of the Apache Software Foundation.  For more
 * information on the Apache Software Foundation, please see
 * <http://www.codehaus.org/>.
 */

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Scans a directory tree for included files and directories, ported from {@code DirectoryScanner} of
 * plexus-utils 3.7.0.
 */
public class DirectoryScanner extends AbstractScanner {

    private static final String[] EMPTY_STRING_ARRAY = new String[0];

    private File basedir;

    private final List<String> filesIncluded = new ArrayList<>();

    private final List<String> dirsIncluded = new ArrayList<>();

    /** Directories that no include pattern matches. */
    protected final List<String> dirsNotIncluded = new ArrayList<>();

    private boolean followSymlinks = true;

    public void setBasedir(File basedir) {
        this.basedir = basedir;
    }

    public void setFollowSymlinks(boolean followSymlinks) {
        this.followSymlinks = followSymlinks;
    }

    /**
     * Scans the base directory.
     *
     * @throws IllegalStateException if the base directory is unset, missing or not a directory
     */
    public void scan() {
        if (basedir == null) {
            throw new IllegalStateException("No basedir set");
        }
        if (!basedir.exists()) {
            throw new IllegalStateException("basedir " + basedir + " does not exist");
        }
        if (!basedir.isDirectory()) {
            throw new IllegalStateException("basedir " + basedir + " is not a directory");
        }

        setupDefaultFilters();
        setupMatchPatterns();

        filesIncluded.clear();
        dirsIncluded.clear();
        dirsNotIncluded.clear();

        char[][] tokenizedEmpty = new char[0][];
        if (!isIncluded("", tokenizedEmpty)) {
            dirsNotIncluded.add("");
        } else if (!isExcluded("", tokenizedEmpty)) {
            dirsIncluded.add("");
        }
        scandir(basedir, "");
    }

    private void scandir(File dir, String vpath) {
        String[] newfiles = dir.list();

        if (newfiles == null) {
            // Unreadable, or no longer a directory: treat it as empty.
            newfiles = EMPTY_STRING_ARRAY;
        }

        if (!followSymlinks && Files.isSymbolicLink(dir.toPath())) {
            return;
        }

        if (filenameComparator != null) {
            Arrays.sort(newfiles, filenameComparator);
        }

        for (String newfile : newfiles) {
            String name = vpath + newfile;
            char[][] tokenizedName = SelectorUtils.tokenizePathToCharArray(name, File.separator);
            File file = new File(dir, newfile);
            if (file.isDirectory()) {
                boolean descend;
                if (!isIncluded(name, tokenizedName)) {
                    dirsNotIncluded.add(name);
                    descend = couldHoldIncluded(name);
                } else if (!isExcluded(name, tokenizedName)) {
                    dirsIncluded.add(name);
                    descend = true;
                } else {
                    descend = couldHoldIncluded(name);
                }
                if (descend) {
                    scandir(file, name + File.separator);
                }
            } else if (file.isFile()) {
                if (isIncluded(name, tokenizedName) && !isExcluded(name, tokenizedName)) {
                    filesIncluded.add(name);
                }
            }
        }
    }

    public String[] getIncludedFiles() {
        return filesIncluded.toArray(EMPTY_STRING_ARRAY);
    }

    public String[] getIncludedDirectories() {
        return dirsIncluded.toArray(EMPTY_STRING_ARRAY);
    }
}
