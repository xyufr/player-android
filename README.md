![Local Music screens: home, now playing and themes](doc/screenshots/gallery/dark.png)

# Local Music

English | [简体中文](README.zh-CN.md)

A native Android player for the music on your phone. No account, no cloud.

## Features

- Welcome screen with backup restore, home, recently played, library (songs, artists, albums, folders), favorites and playlist management.
- Search across songs, artists and albums, plus suggested searches, covering only the App Music folder. Search in the app and on the web page ignores case and French accents, and keeps a search history you can clear.
- Full-screen player with a live audio waveform (reads the current track once permission is granted, stays still while paused, and releases the analyzer when you leave the screen), progress bar, play queue, play in order / shuffle / repeat all / repeat one, and background and lock-screen controls.
- Equalizer with six presets and custom bands, sound enhancement, fade in/out, sleep timer and audio output selection.
- Embedded cover art, LRC/TXT lyrics import and display, and seven themes (including the Light theme).
- Phone library scan, multi-select import, drag-and-drop multi-file web upload, with per-file progress and error messages.
- Library → Folders: open any other folder and copy selected songs into App Music. Copies are de-duplicated by content, duplicates are skipped and the original files are kept. Playlists (including Favorites) only show and accept songs from the App Music folder.
- Only songs in App Music, opened from the library (including artist, album and folder details), can have their file deleted from the song menu. After you confirm, the song is also removed from playlists, favorites, history, covers and lyrics; files outside App Music are never touched. Inside a playlist you can only remove a song from that playlist, not delete its file.
- A dedicated `files/music/` folder holds everything you upload or import. It is deleted when the app is uninstalled, so first open **Settings → Upload & backup (Web)** and download a ZIP backup from your computer's browser.

Full feature checklist and device limits: [reference features](doc/reference-features.md) (in Chinese).

## Installing the APK on your phone

Local Music isn't distributed through an app store, so you install `Local-Music.apk` yourself. Download the latest `Local-Music.apk` from [Releases](https://github.com/xyufr/player-android/releases), or build it from source (see [Build and install](#build-and-install)).

1. Copy `Local-Music.apk` to your phone (USB cable, a messaging app, cloud storage and so on).
2. Open the APK from your phone's Files app.
3. The first time, Android says it can't install apps from this source for your security. Tap **Settings**, turn on **Allow from this source**, then go back and continue the installation.
4. When it's installed, you can turn that permission off again under **Settings → Apps → Special app access → Install unknown apps**.

Some phones (such as Xiaomi or Huawei) also run a security scan or ask you to sign in before installing; follow the prompts to continue.

## Adding music

There are three ways to add music to the App Music folder:

1. **Home → Recently added → Import button (⊕)**: tap the button next to "Recently added" and pick songs on your phone in the file picker. Multiple selection is supported.
2. **Web upload**: connect your phone and computer to the same Wi-Fi, turn on web upload in the app, open the address shown on the phone in your computer's browser, then drag in or choose music files. See [Web upload](#web-upload) below.
3. **Library → Folders → a folder → Copy to App Music**: open a folder that contains music, tap "Copy to App Music", tick the songs and confirm. Duplicates are skipped and the original files are kept.

Added songs appear under **Library → Songs** or **Library → Folders → App Music**. Search and playlists use the songs in the App Music folder.

## Build and install

JDK 17, Android SDK 36, Gradle 8.13, AGP 8.11.1. Minimum Android 8.0 (API 26), compile/target SDK 36 (Android 16), app version 0.1 (versionCode 39).

```sh
./gradlew assembleDebug lintDebug
adb install -r app/build/outputs/apk/debug/Local-Music.apk
```

The first build needs an internet connection to download dependencies. Point `JAVA_HOME` at JDK 17 and set your Android SDK path in `local.properties`; don't commit that file.

Installing a new APK signed with the same key over the old one keeps the music inside the app. Don't uninstall the old version first.

## Web upload

1. Connect your phone and computer to the same trusted Wi-Fi network (client isolation must be off).
2. Open the **Web upload** shortcut on the home screen or **Settings → Upload & backup (Web)**, and turn on web upload.
3. Open the full address in your computer's browser, for example `http://192.168.1.100:8080/5832`.
4. Drag in or choose music. Saved songs appear under **Library → Folders → App Music**.

Each time you turn it on, a random 1000–9999 connection code is generated with SecureRandom. Uploads use plain HTTP on port 8080 over your local network, and the app must stay in the foreground; leaving the app or stopping the receiver shuts the server down. Each song can be up to 300 MB. Supported extensions are MP3, FLAC, WAV, M4A, AAC, OGG and OPUS; what actually plays depends on the device's decoders.

Uploads are checked as valid audio before they're saved, with request size and concurrency limits, origin checks and temporary-file cleanup. The web page doesn't contact any outside service.

## Verification

See `doc/verification.md` (in Chinese). The HTTP smoke test is `scripts/smoke_upload.py`; the Android UI helper is `scripts/ui_smoke.py` (edit the ADB path and emulator serial before using it).

The music notification uses a static flame cover and has a **× Close** button that stops playback, releases the playback service and removes the notification. Inside the app, open the Now playing screen from the bottom navigation.

The default theme is **Teal gradient**; a theme you've already chosen is kept.

Audio waveform: on the Now playing screen tap **Enable audio waveform** and grant the record-audio permission Android requires. Only this app's playback is analyzed; the microphone isn't used, and no audio is saved or uploaded. Without permission, or on devices that don't support it, a static waveform is shown with a note.

Editing song info: in the library, tap ⋮ next to a song → **Song information** to change the title, artist and album, pick an image from the system file picker as the cover, or restore the original cover. Saving updates the library and player, and the title also updates in the notification. Custom covers are included in ZIP backups and restores. The audio file itself is never rewritten, and the notification keeps the flame cover.

Web upload uses the local address `http://localmusic.local:8080/<four-digit code>` by default. It appears once the name has been announced on the network; if another device on the network already uses that name, use the address the app shows. Your computer and phone must be on the same Wi-Fi. If your network or browser can't resolve `.local` names, use the backup IP address shown on the page. Stopping the receiver or sending the app to the background stops both the HTTP receiver and the name announcement.

Managing songs on the web: below the upload area, the page lists the songs in the App Music folder. You can search them, edit the title, artist and album, choose a JPG/PNG/WebP cover (up to 4 MB) or restore the original cover. Saving syncs to the phone; cancelling or a failed save never loses data that was already saved. Every endpoint uses the same four-digit token and same-origin checks, and edits never rewrite audio files.

The web page has two tabs: **Upload** (the default) and **Music on your phone**. Switching tabs doesn't cancel an upload in progress; the music tab keeps search, refresh and info/cover editing.

The App Music folder and the web music list are sorted A–Z by the displayed song title, ignoring case and accents. Songs are re-sorted after you rename them, and numeric file names from older versions don't affect the order.

The library's **Songs** tab only shows songs in the App Music folder, sorted by displayed title; the song count and the queue created when you tap a song use the same set. The **Folders** tab still lets you browse other folders on the phone and copy music.

The library's **Artists** and **Albums** tabs also group only the songs in the App Music folder, and their counts, details and "play all" use the same set.

On the home screen, the featured song carousel shows songs from App Music that have real cover art, fading to the next one every 4 seconds; tap to play that song. The carousel stops when you leave the home screen or the app goes to the background.

## Interface language

English by default. Choose English, Français or 简体中文 in **Settings → Language**. Your choice is saved automatically, and the upload web page follows the app's language (refresh the page to apply it). Song titles, lyrics, your own playlists and existing settings stay as they are.

UI translations live in `app/src/main/assets/translations.json`. After changing translations or the upload page, run `python3 scripts/build_translations.py` to generate the English and French web pages.

After you import time-stamped LRC lyrics, the player shows several lines, highlights the current line and keeps it centered as it scrolls; pausing and seeking stay in sync. TXT lyrics can be scrolled by hand.

The lyrics area has no border or background. The current line is shown at an actual 23sp and highlighted, centered and wrapped to the available width; other lines are dimmed at 17sp and return to that size when the line changes.

Containers across the interface (settings, grouped lists, the equalizer, upload and song editing) are flat solid surfaces with a hairline edge and small corners, with no gradient or shadow. Cover art, whether a real cover or the song's generated cut-paper picture, is mounted in a mat with a thin frame like a print on a gallery wall. Lyrics stay transparent and borderless.

On the Playlists screen, long-press an item and drag it up or down to reorder (Favorites included). The order is saved when you let go and survives restarts and renames; dragging to the edge of the list scrolls it automatically. You can also use **Move up** or **Move down** from the ⋮ menu next to an item.

Songs in a playlist and in Favorites can also be long-pressed and dragged to reorder, saved when you let go. The order is kept after reopening or restarting, and "play all" builds the queue in that order (in play-in-order mode). Adding songs keeps the existing order and appends new picks to the end.

While the Now playing screen is in the foreground, the screen stays on (also while paused). Leaving the screen or sending the app to the background restores the system's normal screen timeout. The screen also stays on while web upload is receiving.

The home screen's featured song hangs as a framed picture with a wall label beside it: title, artist, album, duration and **Play**. Five short dashes under the label mark the current piece in the accent color. Swipe left or right or tap a dash to switch; after a manual change the 4-second timer restarts. Real cover art is preferred, the song's generated picture is used when there's none, and if there are fewer than five candidate songs they repeat.

When you open the app again, Now playing shows the song you last chose and restores the queue. Playback doesn't start by itself; tapping play starts that song from the beginning.

## Web backup and restore

On your phone tap **Settings → Upload & backup (Web)** (or **Restore a backup** on first launch), keep the app in the foreground, open the address shown on a computer on the same Wi-Fi, and go to the **Backup and restore** tab.

- Download a backup ZIP: streams App Music, covers, lyrics, playlists, favorites and settings to your computer. The phone never builds the whole ZIP; check your browser's download list to confirm it finished.
- Restore from your computer: choose a Local Music backup ZIP and confirm; it's streamed up, unpacked and checked. The phone doesn't keep the uploaded ZIP and only stages new files plus the one existing file being checked; everything moves into place only after all checks pass. Existing files with the same name are kept, and settings and playlists from the backup replace the current ones.
- Restoring needs enough free space for the new music plus a single-file check buffer (with 10 MB extra reserved). Backups are no longer limited to 2 GB; the current safety limits are 1 TB / 100,000 entries, 300 MB per song, 4 MB per cover and 64 MB for settings.
- Keep the app in the foreground and on Wi-Fi throughout. While a backup or restore is running, other writes from the web page get a "busy" response. If the connection drops or a check fails, staged files are cleaned up and the original backup on your computer is untouched.

Light mode: choose **Light** in **Settings → Theme** for a light background with dark text; the song editor, bottom sheets and system bars switch too. Your theme choice is saved.
