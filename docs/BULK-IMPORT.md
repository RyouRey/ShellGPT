# Bulk project import

This repository includes `.github/workflows/import-project-archive.yml`.

## Prepare the archive

1. Open the repository's GitHub page.
2. Open **Releases** and create a new release (for example tag `stage5-import-source`).
3. Attach the project ZIP as a release asset. Do not extract it or upload individual files.
4. Publish the release and copy the asset's direct download URL.
5. Calculate the ZIP's SHA-256 locally:
   - Linux/macOS: `sha256sum "ShellGPT Stage 5.zip"`
   - Windows PowerShell: `(Get-FileHash ".\ShellGPT Stage 5.zip" -Algorithm SHA256).Hash`

## Run the import

1. Open **Actions → Import ShellGPT project archive → Run workflow**.
2. Paste the direct GitHub Release asset URL into `archive_url`.
3. Paste the 64-character SHA-256 value into `sha256`.
4. Keep the default commit message or change it, then run the workflow.
5. Wait for the workflow to finish. It creates a branch named `import/shellgpt-stage5-<run-id>` and opens a Pull Request against `main`.
6. Review the changed files and merge the Pull Request when satisfied.

## Safety behavior

- Only HTTPS GitHub Release asset URLs are accepted.
- The supplied SHA-256 must match the downloaded ZIP.
- Download size is limited to 100 MiB; expanded contents are limited to 300 MiB.
- ZIP path traversal and symbolic links are rejected.
- The import is staged on a separate branch and proposed as a Pull Request; it does not push directly to `main`.
- The import workflow file itself is excluded from archive synchronization so it remains available for future imports.

## Permissions

The repository's Actions setting must allow the workflow token to write repository contents and create pull requests. If the workflow cannot push or open a PR, check **Settings → Actions → General → Workflow permissions** and allow read/write permissions for the workflow token.

The workflow validates that the archive has an Android project root containing `app/` and `settings.gradle.kts`. It does not build or test the APK; use a separate build workflow after reviewing the imported source.
