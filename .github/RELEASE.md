# Lalapo release setup

Lalapo releases are published from tags on `main`.

- Stable: tag `v<version>` (for example `v0.20.0.1`).
- Preview: tag `r<commit-count>` (for example `r1234`). Preview tags are published as GitHub prereleases.
- Stable builds publish universal, arm64-v8a, armeabi-v7a, x86, x86_64, and FOSS APKs.
- Preview builds publish universal and ABI-specific preview APKs.

## Allocate an APK version code

1. Check the APKs already distributed through GitHub Releases or any other channel. For each relevant APK, use Android SDK's `apkanalyzer manifest application-id <apk>` and `apkanalyzer manifest version-code <apk>` to confirm its package and version code. Compare codes only within the same application ID. For a tag that builds multiple application IDs, check each one; the workflow uses one code for all of them.
2. Choose a fresh decimal integer greater than both `2031852413` and the highest code already distributed for any application ID in the build. The maximum is `2100000000`. If the distribution history cannot be verified or no valid higher code is available, do not distribute the APK or push a release tag. The workflows check the numeric range but do not track previously used codes.
3. For **Build Stable APK (Manual)** on `main`, enter the code in the required `version_code` input. This workflow produces an APK artifact without publishing a release. For a **tagged stable or preview release**, set the repository Actions variable `LALAPO_RELEASE_VERSION_CODE` to the chosen value before pushing the tag. Update it for each new release.

## Required repository secrets

- `SIGNING_KEY` — base64-encoded Android signing keystore.
- `KEY_STORE_PASSWORD` — keystore password.
- `ALIAS` — signing key alias.
- `KEY_PASSWORD` — signing key password.
- `CLIENT_SECRETS_TEXT` — contents of `client_secrets.json` used by Google Drive integration.

The workflow uses the repository-provided `GITHUB_TOKEN` to create the GitHub Release.

Do not commit signing keys, passwords, or OAuth client secrets to the repository.
