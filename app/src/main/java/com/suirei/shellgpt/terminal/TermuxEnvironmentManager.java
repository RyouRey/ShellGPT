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
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Installs the ShellGPT-specific Termux bootstrap into the app-private prefix. */
public final class TermuxEnvironmentManager {
    private static final String TAG = "ShellGPT-Termux";
    private static final String ASSET_NAME = "bootstrap-aarch64.zip";
    private static final String CHECKSUM_ASSET_NAME = "bootstrap-aarch64.sha256";
    private static final String APP_PACKAGE = "com.suirei.shellgpt";

    private final Context context;
    private final File files;
    private final File prefix;
    private final File staging;
    private final File backup;
    private final File home;
    private final File tmp;

    public TermuxEnvironmentManager(Context context) {
        this.context = context.getApplicationContext();
        this.files = this.context.getFilesDir();
        this.prefix = new File(files, "usr");
        this.staging = new File(files, "usr-staging");
        this.backup = new File(files, "usr-backup");
        this.home = new File(files, "home");
        this.tmp = new File(prefix, "tmp");
    }

    public File getPrefix() { return prefix; }
    public File getHome() { return home; }

    public boolean isInstalled() {
        return new File(prefix, "bin/bash").canExecute()
            && new File(prefix, "bin/apt").canExecute()
            && new File(prefix, "bin/dpkg").canExecute()
            && new File(prefix, "bin/pkg").canExecute()
            && new File(prefix, "etc/apt/sources.list").isFile()
            && new File(prefix, "lib/libtermux-exec.so").exists();
    }

    public synchronized void installIfNeeded() throws Exception {
        recoverPreviousPrefix();
        if (isInstalled()) return;
        String[] supportedAbis = android.os.Build.SUPPORTED_ABIS;
        if (supportedAbis.length == 0 || !"arm64-v8a".equalsIgnoreCase(supportedAbis[0])) {
            String abi = supportedAbis.length == 0 ? "unknown" : supportedAbis[0];
            throw new IllegalStateException("Bootstrap ShellGPT ini khusus ARM64 (arm64-v8a). ABI perangkat: " + abi);
        }

        verifyBootstrapChecksum();
        deleteRecursively(staging);
        deleteRecursively(backup);
        if (!staging.mkdirs() && !staging.isDirectory()) {
            throw new IllegalStateException("Tidak dapat membuat direktori staging: " + staging);
        }

        try {
            List<String[]> symlinks = extractArchive();
            restoreSymlinks(symlinks);
            promoteStaging();
            ensureDirectory(home);
            ensureDirectory(tmp);
            ensureDirectory(new File(prefix, "var/tmp"));
            ensureDirectory(new File(prefix, "var/cache/apt/archives/partial"));
            ensureDirectory(new File(prefix, "var/lib/apt/lists/partial"));

            if (!isInstalled()) {
                throw new IllegalStateException("Bootstrap diekstrak tetapi validasi bash/apt/dpkg/pkg/libtermux-exec gagal");
            }
            deleteRecursively(backup);
            Log.i(TAG, "Termux bootstrap installed at " + prefix);
        } catch (Exception e) {
            deleteRecursively(staging);
            if (backup.exists()) {
                deleteRecursively(prefix);
                backup.renameTo(prefix);
            } else if (!staging.exists()) {
                // No old prefix was moved, and staging was already promoted.
                deleteRecursively(prefix);
            }
            throw e;
        }
    }

    private void recoverPreviousPrefix() throws Exception {
        if (!backup.exists() && !isSymlink(backup)) return;
        if (isInstalled()) {
            // The new prefix passed its health check before the process stopped.
            deleteRecursively(backup);
            return;
        }
        deleteRecursively(prefix);
        if (!backup.renameTo(prefix)) {
            throw new IllegalStateException("Gagal memulihkan prefix sebelumnya dari backup");
        }
        // If the restored prefix is still incomplete, installIfNeeded() will
        // replace it through the normal staging/rollback path below.
    }

    private void verifyBootstrapChecksum() throws Exception {
        String expected;
        try (InputStream checksum = context.getAssets().open(CHECKSUM_ASSET_NAME);
             BufferedReader reader = new BufferedReader(new InputStreamReader(checksum, StandardCharsets.UTF_8))) {
            String line = reader.readLine();
            if (line == null || line.trim().isEmpty()) {
                throw new IllegalStateException("File checksum bootstrap kosong: " + CHECKSUM_ASSET_NAME);
            }
            expected = line.trim().split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        }
        if (!expected.matches("[0-9a-f]{64}")) {
            throw new IllegalStateException("Format SHA-256 bootstrap tidak valid");
        }

        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = context.getAssets().open(ASSET_NAME)) {
            byte[] buffer = new byte[65536];
            int read;
            while ((read = input.read(buffer)) != -1) digest.update(buffer, 0, read);
        }
        StringBuilder actual = new StringBuilder(64);
        for (byte value : digest.digest()) actual.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        if (!expected.contentEquals(actual)) {
            throw new SecurityException("SHA-256 bootstrap tidak cocok. Arsip ditolak agar prefix tidak terpasang dalam keadaan rusak atau berubah.");
        }
    }

    private List<String[]> extractArchive() throws Exception {
        List<String[]> symlinks = new ArrayList<>();
        boolean sawSymlinks = false;
        try (InputStream asset = context.getAssets().open(ASSET_NAME);
             ZipInputStream zip = new ZipInputStream(asset)) {
            ZipEntry entry;
            byte[] buffer = new byte[32768];
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if ("SYMLINKS.txt".equals(name)) {
                    if (sawSymlinks) throw new IllegalStateException("Bootstrap memiliki SYMLINKS.txt duplikat");
                    sawSymlinks = true;
                    BufferedReader reader = new BufferedReader(new InputStreamReader(zip, StandardCharsets.UTF_8));
                    String line;
                    while ((line = reader.readLine()) != null) {
                        String[] parts = line.split("←", 2);
                        if (parts.length != 2 || parts[0].trim().isEmpty() || parts[1].trim().isEmpty()) {
                            throw new IllegalStateException("Format symlink bootstrap tidak valid: " + line);
                        }
                        symlinks.add(new String[]{parts[0], parts[1]});
                    }
                    continue;
                }

                File target = resolveArchivePath(staging, name);
                if (entry.isDirectory()) {
                    if (!target.mkdirs() && !target.isDirectory()) {
                        throw new IllegalStateException("Gagal membuat direktori " + target);
                    }
                } else {
                    File parent = target.getParentFile();
                    if (parent != null && !parent.mkdirs() && !parent.isDirectory()) {
                        throw new IllegalStateException("Gagal membuat direktori " + parent);
                    }
                    try (FileOutputStream out = new FileOutputStream(target)) {
                        int read;
                        while ((read = zip.read(buffer)) != -1) out.write(buffer, 0, read);
                    }
                    if (isExecutablePath(name)) Os.chmod(target.getAbsolutePath(), 0700);
                }
                zip.closeEntry();
            }
        }
        if (!sawSymlinks || symlinks.isEmpty()) {
            throw new IllegalStateException("Bootstrap tidak memiliki SYMLINKS.txt yang valid");
        }
        return symlinks;
    }

    private File resolveArchivePath(File root, String name) throws Exception {
        if (name == null || name.isEmpty() || name.indexOf('\\\\') >= 0 || name.indexOf('\0') >= 0) {
            throw new SecurityException("Nama entry bootstrap tidak valid");
        }
        Path relative = Paths.get(name).normalize();
        if (relative.isAbsolute() || relative.startsWith("..") || relative.toString().isEmpty()) {
            throw new SecurityException("Path traversal dalam bootstrap: " + name);
        }
        Path rootPath = root.toPath().toAbsolutePath().normalize();
        Path targetPath = rootPath.resolve(relative).normalize();
        if (!targetPath.startsWith(rootPath)) {
            throw new SecurityException("Path bootstrap keluar dari staging: " + name);
        }
        return targetPath.toFile();
    }

    private void restoreSymlinks(List<String[]> symlinks) throws Exception {
        // Canonicalize the app-private path because Android may expose the same
        // app data directory as either /data/data or /data/user/0.
        Path finalPrefix = prefix.getCanonicalFile().toPath().toAbsolutePath().normalize();
        for (String[] link : symlinks) {
            String target = link[0].trim();
            String relativeLink = link[1].trim();
            if (relativeLink.startsWith("./")) relativeLink = relativeLink.substring(2);
            File linkFile = resolveArchivePath(staging, relativeLink);
            Path linkPath = linkFile.toPath().toAbsolutePath().normalize();

            Path resolvedTarget;
            if (target.startsWith("/")) {
                resolvedTarget = new File(target).getCanonicalFile().toPath().toAbsolutePath().normalize();
            } else {
                Path finalLinkPath = finalPrefix.resolve(staging.toPath().relativize(linkPath)).normalize();
                Path parent = finalLinkPath.getParent();
                if (parent == null) throw new SecurityException("Parent symlink bootstrap tidak valid: " + relativeLink);
                resolvedTarget = parent.resolve(target).normalize();
            }
            if (!resolvedTarget.startsWith(finalPrefix)) {
                throw new SecurityException("Target symlink keluar dari prefix ShellGPT: " + target);
            }

            File parent = linkFile.getParentFile();
            if (parent != null && !parent.mkdirs() && !parent.isDirectory()) {
                throw new IllegalStateException("Gagal membuat parent symlink: " + parent);
            }
            if (linkFile.exists() || isSymlink(linkFile)) {
                throw new IllegalStateException("Path symlink sudah ditempati entry lain: " + relativeLink);
            }
            Os.symlink(target, linkFile.getAbsolutePath());
        }
    }

    private void promoteStaging() throws Exception {
        boolean hadPreviousPrefix = prefix.exists() || isSymlink(prefix);
        if (hadPreviousPrefix && !prefix.renameTo(backup)) {
            throw new IllegalStateException("Gagal mengamankan prefix lama sebelum instalasi");
        }
        if (!staging.renameTo(prefix)) {
            throw new IllegalStateException("Gagal memindahkan prefix staging ke " + prefix);
        }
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
        String t = tmp.getAbsolutePath();
        String systemPath = "/system/bin:/system/xbin:/vendor/bin:/vendor/xbin:/product/bin";
        return new String[] {
            "HOME=" + h,
            "PREFIX=" + p,
            "TERMUX_PREFIX=" + p,
            "TERMUX_APP_PACKAGE=" + APP_PACKAGE,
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
