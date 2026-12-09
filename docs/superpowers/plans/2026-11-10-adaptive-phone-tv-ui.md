# Adaptive Phone & TV UI Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Transform YouTube TV Lite into an adaptive dual-platform application that automatically delivers an optimized mobile UI (portrait 16:9 docked player, top/bottom navigation, single-column video feed) on smartphones, while preserving 100% of the remote D-pad, sidebar, and 16:9 fullscreen experience on Android TV.

**Architecture:** A lightweight device-sensing utility (`DeviceUtils`) detects TV vs. Phone and portrait vs. landscape. `MainActivity` and `PlayerActivity` adapt their layouts responsively via View visibility, dynamic grid spans (`GridLayoutManager`), and orientation change listeners without adding heavy external dependencies or increasing memory footprint on Android 4.4 KitKat.

**Tech Stack:** Android SDK (API 19 - KitKat), AndroidX AppCompat / RecyclerView / ConstraintLayout, ExoPlayer 2.17.1 (DashMediaSource & OkHttpMediaDataSource), Java 8.

**Spec:** [`docs/superpowers/specs/2026-11-10-adaptive-phone-tv-ui-design.md`](file:///f:/LAP%20TRINH%20APP/Youtube%204.4/docs/superpowers/specs/2026-11-10-adaptive-phone-tv-ui-design.md)

## Global Constraints

- Android `minSdkVersion` must remain strictly `19` (Android 4.4.2 KitKat).
- App must remain compatible with low-memory 512MB RAM TV Boxes (heap usage < 35MB).
- D-pad remote focus, glow animations, and navigation order on TV must NOT be broken or altered.
- Video playback pipeline (DASH On-Demand + OkHttpMediaDataSource) established in v1.8.3 must remain 100% untouched.

## Review Focus

- Phone portrait mode: Top Bar and Bottom Bar must be visible; Left sidebar must be GONE.
- Phone landscape & TV mode: Left sidebar must be visible and functional; Bottom Bar must be GONE.
- Player orientation switch: Rotating phone from portrait to landscape must expand player to 100% fullscreen without reloading or restarting playback.
- Player portrait view: Below the docked video player, video title, channel, like button, quality selector, and related videos must be scrollable and interactive.
- Touch target sizes: All interactive buttons must have a minimum touch target of 44dp x 44dp for smartphone fingers.

---

### Task 1: Device & Orientation Detection Utility (`DeviceUtils`)

**Files:**
- Create: `app/src/main/java/com/youtubetv/lite44/util/DeviceUtils.java`

**Interfaces:**
- Produces:
  - `DeviceUtils.isTv(Context context) -> boolean`
  - `DeviceUtils.isPortrait(Context context) -> boolean`
  - `DeviceUtils.isPhonePortrait(Context context) -> boolean`
  - `DeviceUtils.getOptimalGridSpanCount(Context context) -> int`

- [ ] **Step 1: Create `DeviceUtils.java`**
  Implement device detection using `UiModeManager.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION`, `PackageManager.FEATURE_LEANBACK`, and touchscreen checks. Implement orientation detection and optimal span count (1 for phone portrait, 2 for phone landscape/tablet, 3 for TV).

- [ ] **Step 2: Verify `DeviceUtils.java` compiles**
  Run: `cmd /c "set JAVA_HOME=C:\Users\LINHDAN-HOANGOANH\Viettel\Input Invoice\java&& set PATH=C:\Users\LINHDAN-HOANGOANH\Viettel\Input Invoice\java\bin;%PATH%&& gradlew.bat compileDebugJavaWithJavac"`
  Expected: BUILD SUCCESSFUL

---

### Task 2: Main Screen Adaptive Layout & Navigation (`MainActivity`)

**Files:**
- Modify: `app/src/main/res/layout/activity_main.xml`
- Modify: `app/src/main/java/com/youtubetv/lite44/ui/MainActivity.java`

**Interfaces:**
- Consumes: `DeviceUtils.isPhonePortrait(Context)`, `DeviceUtils.getOptimalGridSpanCount(Context)`
- Produces: Responsive UI in `MainActivity` supporting both TV sidebar and Phone Top/Bottom bars.

- [ ] **Step 1: Update `activity_main.xml`**
  - Add Phone Portrait **Top Header Bar** (`layoutPhoneTopBar`): YouTube Lite logo, search button (`btnPhoneSearch`), settings button (`btnPhoneSettings`).
  - Add Phone Portrait **Bottom Navigation Bar** (`layoutPhoneBottomNav`): Home, Trending, Favorites, History tabs with 52dp height and touch selectors.
  - Wrap content area so `layoutSidebar` and `layoutPhoneBottomNav` / `layoutPhoneTopBar` toggle cleanly based on mode.

- [ ] **Step 2: Update `MainActivity.java` to handle adaptive UI**
  - In `initViews()`: Bind Phone Top Bar and Bottom Navigation views.
  - In `setupRecyclerViews()`: Set `GridLayoutManager` span count dynamically via `DeviceUtils.getOptimalGridSpanCount(this)`.
  - In `selectSection(int sectionId)`: Synchronize selection between Sidebar items and Phone Bottom Nav items.
  - In `onConfigurationChanged(Configuration newConfig)`: Re-evaluate `applyAdaptiveLayout()` (toggle sidebar vs top/bottom bar, adjust grid span count to 1 or 3 without reloading data).

- [ ] **Step 3: Verify `MainActivity` compiles**
  Run: `cmd /c "set JAVA_HOME=C:\Users\LINHDAN-HOANGOANH\Viettel\Input Invoice\java&& set PATH=C:\Users\LINHDAN-HOANGOANH\Viettel\Input Invoice\java\bin;%PATH%&& gradlew.bat compileDebugJavaWithJavac"`
  Expected: BUILD SUCCESSFUL

---

### Task 3: Video Player Screen Adaptive Layout (`PlayerActivity` & `AndroidManifest.xml`)

**Files:**
- Modify: `app/src/main/AndroidManifest.xml`
- Modify: `app/src/main/res/layout/activity_player.xml`
- Modify: `app/src/main/java/com/youtubetv/lite44/ui/PlayerActivity.java`

**Interfaces:**
- Consumes: `DeviceUtils.isPhonePortrait(Context)`, `DeviceUtils.isTv(Context)`
- Produces: Dual-mode player supporting both docked portrait playback with details/related list and fullscreen landscape TV playback.

- [ ] **Step 1: Update `AndroidManifest.xml` for `PlayerActivity`**
  Change `android:screenOrientation="sensorLandscape"` to `android:screenOrientation="sensor"` and ensure `configChanges` includes `orientation|screenSize|smallestScreenSize|screenLayout`.

- [ ] **Step 2: Update `activity_player.xml`**
  - Support portrait docked player layout:
    - `playerView` container configured for 16:9 aspect ratio in portrait (~220dp height).
    - `layoutPortraitDetails` (scrollable container): Contains video title, channel name, action row (Like, Quality, Speed, Subtitles, Timer), and vertical `rvRelatedVideosPortrait`.
    - Fullscreen toggle button (`btnFullscreenToggle`) added to player control bar.
  - In landscape: `playerView` expands to match_parent (fullscreen 100%), and `layoutPortraitDetails` is hidden.

- [ ] **Step 3: Update `PlayerActivity.java`**
  - Add orientation tracking and `applyOrientationLayout(boolean isPortrait)`.
  - On TV: Lock orientation to landscape (`setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)`).
  - On Phone: Handle portrait vs landscape layout adjustments in `onConfigurationChanged`.
  - Connect `btnFullscreenToggle` to toggle between landscape and portrait.
  - Ensure `rvRelatedVideos` adapter works for both horizontal (landscape) and vertical (portrait) layouts.

- [ ] **Step 4: Verify `PlayerActivity` compiles**
  Run: `cmd /c "set JAVA_HOME=C:\Users\LINHDAN-HOANGOANH\Viettel\Input Invoice\java&& set PATH=C:\Users\LINHDAN-HOANGOANH\Viettel\Input Invoice\java\bin;%PATH%&& gradlew.bat compileDebugJavaWithJavac"`
  Expected: BUILD SUCCESSFUL

---

### Task 4: Search Screen Responsive Grid (`SearchActivity`)

**Files:**
- Modify: `app/src/main/java/com/youtubetv/lite44/ui/SearchActivity.java`

**Interfaces:**
- Consumes: `DeviceUtils.getOptimalGridSpanCount(Context)`

- [ ] **Step 1: Update `SearchActivity.java`**
  Set `GridLayoutManager` span count dynamically (1 on Phone portrait, 2 on Phone landscape, 3 on TV). Add `onConfigurationChanged` to update span count on rotation.

- [ ] **Step 2: Verify `SearchActivity` compiles**
  Run: `cmd /c "set JAVA_HOME=C:\Users\LINHDAN-HOANGOANH\Viettel\Input Invoice\java&& set PATH=C:\Users\LINHDAN-HOANGOANH\Viettel\Input Invoice\java\bin;%PATH%&& gradlew.bat compileDebugJavaWithJavac"`
  Expected: BUILD SUCCESSFUL

---

### Task 5: Version Bump, APK Assembly & Verification

**Files:**
- Modify: `app/build.gradle`

- [ ] **Step 1: Bump version in `app/build.gradle`**
  Set `versionCode 31` and `versionName "1.9.0"`.

- [ ] **Step 2: Build final APK**
  Run: `cmd /c "set JAVA_HOME=C:\Users\LINHDAN-HOANGOANH\Viettel\Input Invoice\java&& set PATH=C:\Users\LINHDAN-HOANGOANH\Viettel\Input Invoice\java\bin;%PATH%&& gradlew.bat assembleDebug"`
  Expected: BUILD SUCCESSFUL, generating `YouTube_TV_Lite_v1.9.0.apk`.

- [ ] **Step 3: Verify APK generated and clean workspace**
  Verify `YouTube_TV_Lite_v1.9.0.apk` exists in the workspace root.

