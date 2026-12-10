# Changelog

<!--
How to use: before releasing, add a section "## <versionName>" at the TOP of this list,
with the same version as versionName in app/module.toml. The release workflow copies
that section into the GitHub release notes. If the section is missing, GitHub's
automatic notes (from commits and pull requests) are used instead.
-->

## 1.3.1

- Added Telegram Group 

## 1.3.0

- Settings > App update: check for updates, then download and install the new version inside the app
- Update download is verified with the release SHA-256 checksum before installing
- HTML preview: alert(), confirm() and prompt() now work
- HTML preview: new Console panel shows console.log, warn, error and JS errors
- Release APK is now built with the version from app/module.toml