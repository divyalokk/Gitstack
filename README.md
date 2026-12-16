![Banner](assets/banner.png)

<div align="center">


## Gitstack

**A native Git client and code editor for Android.**
Clone, edit, commit and push GitHub repositories straight from your phone.

[![Latest release](https://img.shields.io/github/v/release/divyalokk/Gitstack?style=for-the-badge&logo=github)](https://github.com/divyalokk/Gitstack/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/divyalokk/Gitstack/total?style=for-the-badge&logo=android&logoColor=white)](https://github.com/divyalokk/Gitstack/releases)
[![License: MIT](https://img.shields.io/github/license/divyalokk/Gitstack?style=for-the-badge)](LICENSE)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
[![Release (signed APK)](https://github.com/divyalokk/Gitstack/actions/workflows/release.yml/badge.svg)](https://github.com/divyalokk/Gitstack/actions/workflows/release.yml)
[![Telegram Group](https://img.shields.io/badge/Telegram-Join%20Group-blue?logo=telegram)](https://t.me/gitstac)


[Download](https://github.com/divyalokk/Gitstack/releases/latest) · [Features](#features) · [Getting started](#getting-started) · [Building](#building-from-source) · [Releasing](#releasing) · [Telegram](https://t.me/gitstac)

</div>

---

## Join Our Telegram Community

[![Join Telegram](https://img.shields.io/badge/Join-Telegram-blue?style=for-the-badge&logo=telegram)](https://t.me/gitstac)
## Overview

Gitstack puts the everyday Git workflow on your phone. Clone a repository, browse and edit its files in a built-in code editor, review what changed, then commit and push to GitHub, with no computer needed. The interface is built entirely with Jetpack Compose and Material 3, and Git operations run on-device through [JGit](https://www.eclipse.org/jgit/).

## Features

**Repositories**
- Clone an existing repository from a URL, or create a new one on the device
- Manage several local repositories from a single home screen

**Files**
- Browse folders, create files and folders, rename and delete
- Search within the current folder
- Built-in image viewer

**Code editor**
- Syntax highlighting
- Auto-indent and bracket handling
- Suggestion bar for faster typing on a touch keyboard

**Live preview**
- Render HTML files in an in-app preview, with local CSS, scripts and images resolved from the repository

**Git**
- Working tree status showing added, modified, new, deleted and conflicting files
- Commit history
- Commit and push to GitHub in one step
- Pull, plus create and switch branches

**Settings and security**
- GitHub username and personal access token stored with `EncryptedSharedPreferences` (AES-256)
- Commit author name and email
- System, Light and Dark themes

##  Screenshot 

<div align="center">
  <img src="assets/1.jpg" width="25%">
  <img src="assets/2.jpg" width="25%"> <br>
  <img src="assets/3.jpg" width="25%">
  <img src="assets/4.jpg" width="25%">
</div>

</div>
## Getting started

### Install

1. Open the [latest release](https://github.com/divyalokk/Gitstack/releases/latest) on your Android device.
2. Download `Gitstack-<version>.apk`.
3. Open the file and allow installs from your browser or file manager if Android asks.

Requires **Android 8.0 (API 26)** or newer.

### Verify the download (optional)

Each release includes a `.sha256` file. On a computer:

```bash
sha256sum -c Gitstack-v1.0.0.apk.sha256
```

Releases are always signed with the same key, so a new version installs over the previous one and keeps your data.

### First run

1. Create a [personal access token](https://github.com/settings/tokens) on GitHub with permission to read and write the repositories you want to push to.
2. Open **Settings** in Gitstack and enter your GitHub username, the token, and the name and email to use on commits.
3. Tap **+**, choose **Clone repository**, and paste a repository URL.

## Building from source

Gitstack is developed in [CodeAssist](https://github.com/tyron12233/CodeAssist), an Android IDE, and the module is described by [`app/module.toml`](app/module.toml). Open the project there to build and run it on a device.

| | |
|---|---|
| Language | Kotlin, Jetpack Compose, Material 3 |
| Package | `com.divyalokk.gitstack` |
| Min / target / compile SDK | 26 / 36 / 36 |
| Java language level | 11 |

## Releasing

Releases are published automatically by the [`Release`](.github/workflows/release.yml) workflow, which builds, signs and verifies the APK and attaches it to a GitHub Release.

### One-time setup: signing key

Create a keystore if you do not have one:

```bash
keytool -genkeypair -v -keystore release-key.jks -alias gitstack \
  -keyalg RSA -keysize 2048 -validity 10000
```

Encode it and add four **repository secrets** under *Settings → Secrets and variables → Actions*:

| Secret | Value |
|---|---|
| `KEYSTORE_BASE64` | Output of `base64 -w 0 release-key.jks` |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Key alias (`gitstack` in the example above) |
| `KEY_PASSWORD` | Key password |

> Keep the keystore somewhere safe and backed up. If it is lost, existing users cannot update to new releases. `*.jks` and `*.keystore` are git-ignored, so the file is never committed.

### Publish a release

```bash
git tag v1.0.0
git push origin v1.0.0
```

Or run the workflow manually from the **Actions** tab and enter the tag.

Tags follow `vMAJOR.MINOR.PATCH`. A suffix such as `v1.1.0-beta.1` publishes a pre-release. The APK's `versionName` is the tag without the `v`, and its `versionCode` is `MAJOR × 10000 + MINOR × 100 + PATCH`, so `1.2.3` becomes `10203`.

The workflow generates its Gradle build from `app/module.toml` at run time, so no build files are added to the repository.

## Contributing

Issues and pull requests are welcome. For larger changes, please open an issue first to discuss what you would like to change.

## License

Released under the [MIT License](LICENSE). Copyright © 2026 Divyalok Kumar.
