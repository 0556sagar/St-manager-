# Sagar File Manager
Kotlin, plain Android Views (no AndroidX), package com.sagar.filemanager, minSdk 26, targetSdk 34, AGP 8.7.2, Gradle 8.9, JDK 17.

## Already done
Two panels, root / non-root, file operations, multi-select, search, sort, bookmarks, recycle bin, chmod, hash,
ZIP, text editor with find/replace, hex viewer/patch, ELF info, JADX decompile and resource view, APK info/install/backup.

## Build first
Run `gradle assembleDebug` and fix every error before adding anything. The full Gradle build has never been run.

## To do, one phase at a time (build and commit after each feature)
Phase 2: edit inside ZIP without full extraction; RAR, 7z, TAR; password archives; hex search; image, audio and video viewer;
HTML/Markdown preview; syntax highlighting; history; change file owner (root).
Phase 3: Smali view and editor; ARSC editor; binary XML editor; rebuild, zipalign and sign APK (apksig); DEX merge and repair;
clone own APK; compare ARSC/DEX/XML; translation mode.
Phase 4: terminal; FTP/HTTP server (off by default, password required, local network only); run scripts; themes and languages.

## Do not add
Signature verification removal or any other way to defeat another app's protection or licensing.

## Rules
Never overwrite a user's file without a backup or a confirmation. Say which features were not tested on a device.
