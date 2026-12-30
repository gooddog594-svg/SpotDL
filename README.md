# MediaLink 1.1.0

A separate, native Android app for authorized direct-media transfers and Spotify link sharing. No Python, Selenium, scraping, streaming-service authentication, DRM bypass or dependency on Ytdown.

## How to use
- Install the provided debug-signed APK on Android 10 or later. It contains no native libraries, so the same APK supports ARM64 phones, including Pixel 8a.
- In Spotify, use Share → MediaLink. The app stores the normalized link locally and can open the official Spotify app (or browser). Paste Spotify links into either input: the download input automatically moves a single Spotify link to the Spotify panel. Public titles are requested using Spotify’s oEmbed API; if unavailable, the link still opens. It does not download Spotify streams or search elsewhere for matching songs.
- To download files you own or have permission to download, supply direct HTTPS audio/video URLs from the authorized source, choose a filename, and confirm permission. The server must return a supported audio/video content type.
- A single URL is used as-is. For variants, enter one line per URL using a comparable numeric quality and a space (e.g. bitrate in kb/s for audio, or vertical pixels for video). Example placeholder format: `320 https://example.org/my-audio.mp3`. 0 means pick the highest supplied quality. If a requested quality is absent or a source fails, the highest remaining source is tried. MediaLink does not discover variants, inspect platform catalogs, or transcode.
- Set the download limit in KiB/s (0 unlimited). The limiter regulates bytes written over time; network buffering may still burst.
- Files go into shared Music or Movies using Android MediaStore. Ongoing transfers have a foreground notification. If notification permission is declined, transfer controls remain in the app. Cancel stops after the current network read (read timeout 10 seconds); incomplete files are deleted. On process termination the next launch shows an interrupted status; retry cleans journaled pending files and restarts from the beginning. No byte-level resume.
- Android may stop a foreground service under OS limits, or during force-stop. If a process ends between creating a MediaStore row and journaling it, the OS's pending-item expiration protects against indefinite visibility. The app checks that a journaled row is still pending before deleting it.

## Build
Install JDK 17+, Android SDK platform 35 and build-tools 35.0.0, plus zip. Set ANDROID_HOME, then run `./build.sh`. An ECJ_JAR environment variable is supported for the JRE-only local build used for this delivery. Output: `build/MediaLink-1.1.0.apk`. The GitHub Actions workflow builds and uploads an APK artifact when placed in its own repository. This repository is separate from Ytdown.

The generated debug signing key is not included in the source archive. A rebuild with a new key will require uninstalling the earlier version or building with the same signing key; uninstalling removes app preferences but not published shared media.

## Verification for v1.0.0 baseline
- 22 JVM assertions passed on the baseline; v1.1.0 adds 10 link-routing and normalization checks: source ordering, preferred quality, fallback order, URL validation, Spotify link parsing, MIME allowlist and safe filenames.
- Native Java compiled using ECJ 3.38.0; compiler reported only five Android system-bar deprecation warnings.
- Android SDK 35 / build-tools 35.0.0 aapt2 resource link, D8 conversion, zipalign, and APK signing succeeded.
- APK signature verification succeeded (v3), manifest reports min SDK 29 and target SDK 35.
- APK ZIP integrity and DEX presence validated; no native architecture-specific libraries.
- The execution environment has no connected Android device/emulator; on-device install, Spotify share sheet, network transfer, cancellation and MediaStore behavior have not been tested end to end.
- This is a development/debug-signed build, not a Play Store release.
