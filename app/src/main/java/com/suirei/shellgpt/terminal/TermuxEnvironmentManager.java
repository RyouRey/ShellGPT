package com.suirei.shellgpt.terminal;

import android.content.Context;
import android.system.Os;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Installs the official Termux aarch64 bootstrap built specifically for
 * applicationId com.suirei.shellgpt. The bootstrap must be generated with
 * TERMUX_APP_PACKAGE=com.suirei.shellgpt; a stock com.termux bootstrap is
 * deliberately rejected because Termux binaries embed their prefix.
 */
public final class TermuxEnvironmentManager {
    private static final String TAG = "ShellGPT-Termux";
    private static final String ASSET_NAME = "bootstrap-aarch64.zip";
    private final Context context;
    private final File files;
    private final File prefix;
    private final File staging;
    private final File home;
    private final File tmp;

    public TermuxEnvironmentManager(Context context) {
        this.context = context.getApplicationContext();
        this.files = this.context.getFilesDir();
        this.prefix = new File(files, "usr");
        this.staging = new File(files, "usr-staging");
        this.home = new File(files, "home");
        this.tmp = new File(files, "tmp");
    }

    public File getPrefix() { return prefix; }
    public File getHome() { return home; }
    public boolean isInstalled() {
        return new File(prefix, "bin/bash").canExecute()
            && new File(prefix, "bin/apt").canExecute()
            && new File(prefix, "bin/pkg").exists()
            && new File(prefix, "etc/apt/sources.list").isFile();
    }

    public synchronized void installIfNeeded() throws Exception {
        if (isInstalled()) return;
        if (!"arm64-v8a".equalsIgnoreCase(android.os.Build.SUPPORTED_ABIS[0])) {
            throw new IllegalStateException("Bootstrap ShellGPT ini khusus ARM64 (arm64-v8a). ABI perangkat: "
                + android.os.Build.SUPPORTED_ABIS[0]);
        }
        deleteRecursively(staging);
        if (!staging.mkdirs() && !staging.isDirectory())
            throw new IllegalStateException("Tidak dapat membuat direktori staging: " + staging);

        List<String[]> symlinks = new ArrayList<>();
        try (InputStream asset = context.getAssets().open(ASSET_NAME);
             ZipInputStream zip = new ZipInputStream(asset)) {
            ZipEntry entry;
            byte[] buffer = new byte[32768];
            boolean sawSymlinks = false;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if (name.equals("SYMLINKS.txt")) {
                    sawSymlinks = true;
                    BufferedReader reader = new BufferedReader(new InputStreamReader(zip, StandardCharsets.UTF_8));
                    String line;
                    while ((line = reader.readLine()) != null) {
                        String[] parts = line.split("←", 2);
                        if (parts.length != 2) throw new IllegalStateException("Format symlink bootstrap tidak valid: " + line);
                        symlinks.add(parts);
                    }
                    continue;
                }
                File target = new File(staging, name);
                String rootPath = staging.getCanonicalPath() + File.separator;
                String targetPath = target.getCanonicalPath();
                if (!targetPath.equals(staging.getCanonicalPath()) && !targetPath.startsWith(rootPath))
                    throw new SecurityException("Path traversal dalam bootstrap: " + name);
                if (entry.isDirectory()) {
                    if (!target.mkdirs() && !target.isDirectory())
                        throw new IllegalStateException("Gagal membuat direktori " + target);
                } else {
                    File parent = target.getParentFile();
                    if (parent != null && !parent.mkdirs() && !parent.isDirectory())
                        throw new IllegalStateException("Gagal membuat direktori " + parent);
                    try (FileOutputStream out = new FileOutputStream(target)) {
                        int read;
                        while ((read = zip.read(buffer)) != -1) out.write(buffer, 0, read);
                    }
                    if (isExecutablePath(name)) Os.chmod(target.getAbsolutePath(), 0700);
                }
                zip.closeEntry();
            }
            if (!sawSymlinks || symlinks.isEmpty())
                throw new IllegalStateException("Bootstrap tidak memiliki SYMLINKS.txt");
        } catch (Exception e) {
            deleteRecursively(staging);
            throw e;
        }

        // Recreate Termux symlinks after all regular files have been extracted.
        for (String[] link : symlinks) {
            String target = link[0];
            String relativeLink = link[1].startsWith("./") ? link[1].substring(2) : link[1];
            File linkFile = new File(staging, relativeLink);
            String stagingPath = staging.getCanonicalPath() + File.separator;
            if (!linkFile.getCanonicalPath().startsWith(stagingPath))
                throw new SecurityException("Symlink path keluar dari prefix: " + relativeLink);
            File parent = linkFile.getParentFile();
            if (parent != null && !parent.mkdirs() && !parent.isDirectory())
                throw new IllegalStateException("Gagal membuat parent symlink");
            Os.symlink(target, linkFile.getAbsolutePath());
        }

        // A failed/partial old prefix is replaced only after staging completed.
        deleteRecursively(prefix);
        if (!staging.renameTo(prefix)) {
            deleteRecursively(staging);
            throw new IllegalStateException("Gagal memindahkan prefix staging ke " + prefix);
        }
        ensureDirectory(home);
        ensureDirectory(tmp);
        ensureDirectory(new File(prefix, "var/tmp"));
        ensureDirectory(new File(prefix, "var/cache/apt/archives/partial"));
        ensureDirectory(new File(prefix, "var/lib/apt/lists/partial"));
        if (!isInstalled())
            throw new IllegalStateException("Bootstrap diekstrak tetapi validasi bash/apt/pkg gagal");
        Log.i(TAG, "Termux bootstrap installed at " + prefix);
    }

    private boolean isExecutablePath(String path) {
        return path.startsWith("bin/")
            || path.startsWith("libexec/")
            || path.startsWith("lib/apt/apt-helper")
            || path.startsWith("lib/apt/methods/");
    }

    public String[] buildEnvironment() {
        String p = prefix.getAbsolutePath();
        String h = home.getAbsolutePath();
        String t = new File(prefix, "tmp").getAbsolutePath();
        String systemPath = "/system/bin:/system/xbin:/vendor/bin:/vendor/xbin:/product/bin";
        return new String[] {
            "HOME=" + h,
            "PREFIX=" + p,
            "TERMUX_PREFIX=" + p,
            "TERMUX_APP_PACKAGE=com.suirei.shellgpt",
            "TMPDIR=" + t,
            "TMP=" + t,
            "TEMP=" + t,
            "PWD=" + h,
            "SHELL=" + p + "/bin/bash",
            "TERM=xterm-256color",
            "COLORTERM=truecolor",
            "LANG=en_US.UTF-8",
            "PATH=" + p + "/bin:" + systemPath,
            "LD_PRELOAD=" + p + "/lib/libtermux-exec.so",
            "ANDROID_ROOT=/system",
            "ANDROID_DATA=/data",
            "ANDROID_RUNTIME_ROOT=/apex/com.android.runtime",
            "ANDROID_TZDATA_ROOT=/apex/com.android.tzdata"
        };
    }

    public String getLoginShell() { return new File(prefix, "bin/bash").getAbsolutePath(); }

    private static void ensureDirectory(File dir) throws Exception {
        if (!dir.mkdirs() && !dir.isDirectory()) throw new IllegalStateException("Tidak dapat membuat " + dir);
        Os.chmod(dir.getAbsolutePath(), 0700);
    }

    private static void deleteRecursively(File file) {
        if (file == null || (!file.exists() && !isSymlink(file))) return;
        if (file.isDirectory() && !isSymlink(file)) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteRecursively(child);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    private static boolean isSymlink(File file) {
        try { return android.system.OsConstants.S_ISLNK(Os.lstat(file.getAbsolutePath()).st_mode); }
        catch (Exception e) { return false; }
    }
}
