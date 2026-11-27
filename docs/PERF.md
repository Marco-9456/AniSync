# Performance instrumentation

## Profile pull-to-refresh

`ProfileViewModel.refresh()` emits a single structured log line at the end of every refresh, tagged `AniSyncPerf`. It carries per-phase timings so a slow refresh can be attributed to a specific GraphQL query, the favourites pagination, or the active tab fetch — instead of one opaque total.

### Capture on a connected device

```bash
adb logcat -c
adb logcat -s AniSyncPerf
```

Trigger pull-to-refresh in the app. One line per refresh is printed, for example:

```
I AniSyncPerf: profile.refresh own=true tab=OVERVIEW total=2143ms refreshJob=1980ms profileQuery=412ms activities=380ms favoritesTotal=1180ms favoritesFirstPage=310ms favoritesRest=870ms favoritesPages=5 activeTab=120ms followState=skipped forceNetwork=true
```

Field reference:

| Field | Meaning |
|-------|---------|
| `own` | `true` if viewing own profile, `false` for another user |
| `tab` | Active `ProfileTab` at refresh start |
| `total` | Wall-clock from `isRefreshing=true` to `isRefreshing=false` |
| `refreshJob` | Time inside the profile refresh job (`profileQuery` + `activities` + `favoritesTotal` overlap-aware) |
| `profileQuery` | `GetUserProfileQuery` round-trip |
| `activities` | `GetUserActivitiesQuery` round-trip (runs parallel with favourites) |
| `favoritesTotal` | `favoritesFirstPage` + `favoritesRest` |
| `favoritesFirstPage` | Sequential page-1 fetch (used to learn `lastPage`) |
| `favoritesRest` | Pages 2..N (parallel, `Semaphore(4)`) |
| `favoritesPages` | Total page count fetched |
| `activeTab` | Tab-specific fetch job (`GetUserLibraryQuery`, stats, reviews, social) |
| `followState` | `getFollowState` round-trip; `skipped` on own profile |
| `forceNetwork` | `true` for pull-to-refresh, `false` for cold-open cache-first |

Other-user profile path runs the actual fetch in a separate flow (`targetRefreshSignal` → `profileState`), so `profileQuery`/`activities`/`favoritesTotal` will show `-1`. The `total` and `activeTab` fields are still meaningful there.

### Perfetto trace (deeper inspection)

Each phase is also wrapped in an `android.os.Trace` section. Slice names:

- `AniSync.Profile.Refresh.Total`
- `AniSync.Profile.Refresh.RefreshJob`
- `AniSync.Profile.Refresh.ActiveTabJob.<TabName>`
- `AniSync.Profile.Refresh.FollowStateJob`
- `AniSync.Profile.Query.UserProfile`
- `AniSync.Profile.Query.UserActivities`
- `AniSync.Profile.Query.Favorites.Page<N>`

Capture via `adb shell perfetto -o /data/misc/perfetto-traces/trace -t 15s sched,freq,gfx,view,wm,am,sm,res,binder_driver,hal,dalvik,camera,input` (or any standard Android system trace config that includes `sched`), pull the file, and open it at https://ui.perfetto.dev. Slices appear under the AniSync process tree.

### What to attach to an issue

Run `adb logcat -s AniSyncPerf`, reproduce the slow refresh 3–5 times, paste the resulting lines into the issue. Include device model, Android version, and network type (Wi-Fi / mobile).

## Benchmarks

### The benchmark build

`stableBenchmark` installs as `com.anisync.android.benchmark` beside the release and debug apps. It is the release build (R8, resource shrinking) signed with the debug key and marked profileable, so Macrobenchmark and Perfetto can attach without a debuggable runtime, which would distort every number.

Composable names in Perfetto traces need a build made with `-PcomposeTracing=true`. They cost time in every frame that composes, and the tracing library's receiver starts the app ahead of a Macrobenchmark cold start, which then measures a process that already runs. Timings come from a build without them.

```bash
./gradlew :app:assembleStableBenchmark
adb install -r app/build/outputs/apk/stable/benchmark/AniSync-v<version>-arm64-v8a-benchmark.apk
```

Sign it in once on the device. Judge smoothness on a weak phone only from this build: a debug build there is slow for reasons the release build does not share.

### Macrobenchmarks

The `:macrobenchmark` module runs journeys against the benchmark build:

| Class | Journeys |
|---|---|
| `StartupBenchmark` | Cold and warm start to a drawn Library, and to its covers being in (time to full display) |
| `NavigationBenchmark` | First visit and revisit of every tab, Library card to title and back, title to one of its grids and back, the profile tabs |
| `ScrollBenchmark` | Flings through all 1365 titles of a list on someone else's profile, and through Discover |

Run them with `am instrument` rather than a connected test task, which uninstalls the app and signs it out:

```bash
./gradlew :macrobenchmark:assembleStableBenchmark
adb install -r macrobenchmark/build/outputs/apk/stable/benchmark/macrobenchmark-stable-benchmark.apk
adb shell am instrument -w -r -e class com.anisync.android.macrobenchmark.NavigationBenchmark \
  com.anisync.android.macrobenchmark/androidx.test.runner.AndroidJUnitRunner
adb pull /sdcard/Android/media/com.anisync.android.macrobenchmark
```

Arguments, each passed as `-e <name> <value>`:

| Argument | Meaning |
|---|---|
| `iterations` | Overrides each journey's iteration count |
| `restSeconds` | Pause between iterations, 12 by default. Every journey fetches from AniList, and frames drawn over a rate-limit skeleton are not comparable with frames of real content |
| `compilation` | `ignore` (default), `none`, `partial`, `full` or `default` |
| `androidx.benchmark.fullTracing.enable` | `true` adds composable names to the traces of a build made with `-PcomposeTracing=true` |

Below API 34, Macrobenchmark resets compilation by reinstalling the app, which also signs it out, so the journeys leave compilation alone by default. Set the state from the shell before a run instead. To compile what the APK's profile names, as a phone does after its idle maintenance:

```bash
adb shell am broadcast -a androidx.profileinstaller.action.INSTALL_PROFILE \
  -n com.anisync.android.benchmark/androidx.profileinstaller.ProfileInstallReceiver
adb shell cmd package compile -f -m speed-profile com.anisync.android.benchmark
```

### Measuring on a weak phone

The Galaxy M31 numbers in this file follow these rules. Each one is here because breaking it moved results by more than the changes being measured.

- **USB, never wireless debugging.** Wi-Fi and adbd wake-ups land on the same cores as the app.
- **A cooled phone for every block.** Throttling shows as a lowered `scaling_max_freq` on the big cores (`/sys/devices/system/cpu/cpu4/cpufreq/`), and `dumpsys thermalservice` gives the SoC temperature, since the sysfs thermal zones are closed to the shell. Start each block at or below 37 °C with the big cores uncapped, and rest about 20 s between iterations.
- **Two builds are compared in alternating blocks** (A B, B A, A B), each installed over the signed-in app, compiled from its profile and launched once before its block, so a drift in the phone's state lands on both. A difference counts when it holds over resampled iterations. Resample whole iterations, never single frames, since the frames of one iteration share its state.
- **Mind AniList's rate limit.** It drops to 30 requests a minute when AniList runs degraded, and other apps on the same connection spend it too. An iteration drawn under the "Too many requests" toast or with a held request is not comparable, so leave it out. `RateLimitGate` logs every 429 and held request to logcat.
- **A journey stays inside its list.** A fling past the end draws overscroll instead of scrolling, and one back at the top pulls the page to refresh. That is why the profile journey switches Hameru's list from Watching to All. The pull's haptic (`VibratorManagerService` in logcat) shows a refresh that a filter on requests misses.
- **Start from the Library.** The app opens on the tab last visited, so a phone used between runs can start every journey somewhere else. Open the app on the Library, on Watching, before a run.
- **Read the slowest frames from the trace.** FrameTimingMetric keeps a frame only when SurfaceFlinger's frame timeline recorded it, and the first frame of a push often has none, so its P99 can skip the slowest frames of a run. Count every frame between `Choreographer#doFrame` and the RenderThread's `DrawFrames` of the same vsync inside the measure block instead.
- **Check TTID against the system's own launch.** StartupTimingMetric ends the time to initial display at the first frame the process's RenderThread draws, so anything drawn offscreen before the window ends it early. The `launching:` slice that system_server records, which logcat prints as Displayed, is when the screen showed.

### Baseline Profile

`app/src/main/baselineProfiles/baseline-prof.txt` names the classes and methods that starting the app and the common journeys run, so Android compiles them ahead of time instead of interpreting them the first time they run after an install or an update. `startup-prof.txt` beside it names what a cold start loads, and `android.experimental.r8.dex-startup-optimization` in `gradle.properties` has R8 place those classes first in the primary dex.

The cold start figures this section gave before (1128 and 1037 ms right after an update, 818 and 677 ms once compiled) were measured on builds with composition tracing, whose receiver starts the process ahead of the launch. The [Galaxy M31 table](#galaxy-m31-numbers-2026-11-25) is measured without it.

Record them again after a large change to the screens:

1. `./gradlew :app:assembleStableProfiling :macrobenchmark:assembleStableProfiling`. The `profiling` build type is the benchmark build without R8, because a profile has to name classes as the source does, and the release build maps them through R8 itself.
2. On an emulator or device with API 34 or later, where clearing the app's profiles keeps it signed in, install the profiling APK for its ABI and the test APK, sign in, and set Open on to Library.
3. Run `adb shell am instrument -w -r -e class com.anisync.android.macrobenchmark.BaselineProfileGenerator com.anisync.android.macrobenchmark/androidx.test.runner.AndroidJUnitRunner` and leave the device alone until it finishes.
4. Pull `/sdcard/Android/media/com.anisync.android.macrobenchmark`. Add every rule of the new `*-baseline-prof.txt` and `*-startup-prof.txt` to `baseline-prof.txt` and keep the rules already there, since a rule that names nothing is dropped when the profile is compiled. Replace `startup-prof.txt` with the new `*-startup-prof.txt` alone, since it decides which classes R8 puts first. Write both sorted, so a recording diffs cleanly.

### Idle check

A screen at rest draws nothing. To check one:

```bash
adb shell dumpsys gfxinfo com.anisync.android.benchmark reset
# wait three seconds without touching the screen
adb shell dumpsys gfxinfo com.anisync.android.benchmark | grep "Total frames rendered"
```

Anything above 0 is either an animation the design asks for and that is on screen (the rainbow donator badge, an animated image in a bio) or something that never settles. On this phone's GPU any change repaints the whole window, so an animation nobody can see still costs a full frame each time. The profile used to redraw every frame because its collapsing header wrote its height from both the shared transitions' lookahead pass and the drawn pass, which measured a pixel apart and undid each other. A rainbow badge now pauses while it is off screen, and an animated bio image pauses while the header is docked (`LocalScrolledAway`), since there it still sits partly inside the window, behind the bar.

## Startup

A cold start on the Galaxy M31 with nothing cached in memory took about a second on `60357c3e`, from the launcher tap to the first frame (954 ms in one traced start): the process fork (about 95 ms), `bindApplication` (314: opening the dex, oat and app image 132, most of it waiting on disk, startup initializers 9, `Application.onCreate` about 140), activity start and resume (100), then the first frame (409, of which the RenderThread spends about 200 compiling GPU programs when the shader cache is empty, as after every update).

- **One notification channel is looked up at start, not seventeen.** Each lookup is a binder call. The channels were always created together, so the first one tells whether the regrouping of channels from before the groups existed has to run.
- **The launcher icon is looked up on first use.** Asking the package manager is a binder call, and only Settings and the move to the background read the icon.
- **The WebView provider starts after the first screen is complete.** Starting it holds the main thread for about half a second on the M31. Posted from `Application.onCreate`, it ran right after the first frame and held back the covers and the second frame. It now waits for the fully drawn report and an idle main thread, and the Library's covers reach the screen about 490 ms sooner.
- **The account graph stays on the main thread.** `UserOptionsSyncManager` reaches `AccountStore`, whose encrypted tokens cost 27 Keystore round trips, 50 to 100 ms on the M31, and Apollo and Room behind it. Built from a background coroutine, it took 110 ms out of `bindApplication`, but the activity needs it for the first frame, the coroutine only started 60 ms before that, and `activityStart` waited 99 ms for it. Only an earlier start would win anything here.

The channel and icon changes take the main thread's binder calls before the first frame on the M31 from 124 to 105.

A GPU program warmup was tried and dropped. One small frame drawn offscreen before the window compiled ten programs, and the window used two of them: its draws sit inside rounded clips and layers, which give their programs other keys, and those keys change with each Android version's Skia.

### Time to full display

The Library reports itself fully drawn (`ReportDrawnWhen`) once its rows are loaded and every cover it composed has loaded or failed. Any other first tab reports on its first frame. `StartupBenchmark` waits for the covers, so `StartupTimingMetric` gives `timeToFullDisplayMs` beside `timeToInitialDisplayMs`.

### Galaxy M31 numbers, 2026-11-25

`60357c3e` against this pass's build, in alternating blocks on the M31 over USB: 3 rounds, 4 iterations of every journey in each, rate-limited and interrupted iterations left out. A difference counts only when its 95% interval over resampled iterations leaves out zero.

| Measure | `60357c3e` | This pass | Change, 95% interval |
|---|---|---|---|
| Time to first display, profile compiled (system launch slice, median) | 1027 ms | 995 ms | -32 ms [-183, +141], noise |
| Covers on screen, profile compiled (first frame after the fourth cover decode, median) | 1866 ms | 1374 ms | -492 ms [-1050, -292] |
| Time to first display, nothing compiled, as right after an update | 1319 ms | 1268 ms | -51 ms [-146, +25], noise |
| Covers on screen, nothing compiled | 2821 ms | 2164 ms | -657 ms [-842, -491] |
| Time to full display (Macrobenchmark, median) | not reported | 1483 ms compiled, 2267 ms not | new |
| Library card to title and back, frame CPU P50 / P90 / P99 | 26.6 / 40.1 / 91.1 ms | 17.6 / 32.5 / 119.1 ms | P50 -9.0 [-11.5, -2.5], P90 -7.6 [-10.5, -4.5], P99 noise |
| Library card to title and back, overrun P50 / P90 / P99 | 21.0 / 40.9 / 112.6 ms | 7.7 / 23.1 / 135.1 ms | P50 -13.3 [-15.3, -4.1], P90 -17.9 [-25.0, -11.3], P99 noise |
| Library card to title and back, frames over 16.7 ms (every frame in the traces) | 72.3% | 55.9% | -16.4 points [-27.1, -6.5] |
| Profile tabs, frame CPU P50 / P90 / P99 | 15.2 / 31.2 / 87.0 ms | 15.8 / 29.1 / 98.0 ms | noise |
| Profile tabs, overrun P50 / P90 / P99 | 6.1 / 23.1 / 109.0 ms | 6.1 / 23.0 / 110.3 ms | noise |
| Tabs on first visit, frame CPU P50 / P90 / P99 | 14.9 / 32.5 / 100.8 ms | 14.4 / 31.9 / 106.1 ms | noise |
| Tabs on first visit, overrun P50 / P90 / P99 | 4.4 / 32.2 / 140.6 ms | 4.0 / 31.6 / 147.3 ms | noise |
| Tabs on second visit, frame CPU P50 / P90 / P99 | 14.5 / 32.9 / 135.3 ms | 14.6 / 37.1 / 150.3 ms | noise |
| Tabs on second visit, overrun P50 / P90 / P99 | 3.1 / 30.9 / 158.3 ms | 3.9 / 40.2 / 167.5 ms | noise |
| Title to a grid and back, frame CPU P50 / P90 / P99 | 16.1 / 32.7 / 147.6 ms | 18.8 / 32.5 / 143.8 ms | noise |
| Title to a grid and back, overrun P50 / P90 / P99 | 9.4 / 29.7 / 142.8 ms | 10.8 / 25.9 / 147.9 ms | noise |
| All 1365 titles of Hameru's list, frame CPU P50 / P90 / P99 | 13.7 / 21.9 / 36.0 ms | 13.4 / 21.5 / 35.2 ms | noise |
| All 1365 titles of Hameru's list, overrun P50 / P90 / P99 | 7.9 / 11.9 / 28.2 ms | 7.8 / 11.6 / 27.1 ms | noise |
| Texture uploads per Library card to title and back | 231 to 252, 108 to 129 ms | 65 to 70, 55 to 64 ms | cover masks 72 to 79 down to 2, glyph strips about half |

Counting every frame in the traces, the Library morph's P99 is 8 ms slower (112.4 to 120.6 ms, [+2.6, +17.2]): the first frame of the open and of the close now also allocates the two layers. The frame CPU rows are Macrobenchmark's `frameDurationCpuMs` and `frameOverrunMs`. The compiled cold start and the frame journeys ran on a build that still built the account graph in the background, which the startup section explains and which was reverted after this run. Nothing else differs from the build measured uncompiled.

## Loading

A page opens on what the screen before it already knew and fills in the rest where it stands. No page swaps a skeleton for its content.

- **One tree.** The title page draws loading, partial and complete states through the same `DetailsPageContent`. `DetailsUiState.Partial` carries what is known and `KnownParts` says which parts of it are real: the header (titles, cover, format, score, airing), the banner (which sets the header's height) and the viewer's entry (which sets the tracker's). Everything else waits in its own slot, sized like the section it stands for and keyed like it, so the section fills in place and nothing above it moves. A link with nothing known draws a placeholder header the same way.
- **Hand-off.** A media card offers its entry with `offerAsHandoff` as it is tapped, and the title page takes it by id (`MediaHandoffs`). The shared cards (`MediaPosterCard`, `PosterCard`, the Discover rails, spotlight and airing timeline, the calendar's cards, the result rows and posters) do this themselves, and the Library, the profile's lists and overview, and a title's related and recommended rows do it at their taps. Character, staff and studio pages hand over their title rows the same way. Activity covers, notifications, reviews, the notes journal and AniList link cards in rich text offer only a name and cover (`offerTitleHandoff`, `KnownParts.facts = false`), and the header holds its other lines. A forum thread card hands its thread to the thread page (`ThreadHandoffs`), which draws the real header while the body loads, and a review card and a feed activity do the same for their pages (`ReviewHandoffs`, `ActivityHandoffs`). Cast, staff and voice actor rows hand a character or staff page its names and picture (`PersonHandoffs`), and links to a profile hand it the avatar they drew (`ProfileHandoffs`). Routes stay ids. Every store (`HandoffStore`) hands an offer over once and only within five seconds, and all of them are emptied when the account changes, since a Library card's offer carries the viewer's own entry.
- **Header fields.** Card queries spread `MediaHeaderFields` (cover colour, banner, trailer, season, duration, start date, next airing) so the hand-off holds the whole header. The library stores them in `library_entries` since v31, and related and recommended titles carry them as `CardHeader` in the `media_details` row. On a 1637-entry list they cost no server time and about a fifth more on the wire.
- **Palettes ahead of the tap.** A card on screen for 150 ms builds its title's artwork scheme on a single background lane (`PrepareArtworkPalette`), so the page's first frame finds it cached. AniList link cards in rich text do the same, and their previews carry the banner, so a title opened from one holds its final header height. A title page whose scheme is not ready yet draws its first frames in the app palette and switches when it is built, instead of building it in the tap's frame.
- **Memory.** `RecentPages` keeps the last title, character, staff, studio and profile pages as they were drawn, per account, so a revisit is complete on its first frame. The page still asks for fresh data and keeps what it shows meanwhile.

Room and Apollo answer from a background thread, so anything that has to be on the first frame comes from the hand-off or the memory, never from a query started when the page opens.

## Motion

Navigation moves live in `presentation/navigation/`:

- `AppTransitions` is the one push and pop pair every destination uses, built from `MaterialTheme.motionScheme`: a push slides the new page in from the trailing edge on slow spatial while the page below drifts a quarter width back under a light scrim (`DepthScrim`), and a pop is its exact reverse. Tab switches slide a fifth of a width in tab order with a fast fade. Predictive back scrubs the same pop from the edge the swipe started at.
- `CoverMorph` grows a card into the page it opens and shrinks the page back into it. Titles grow out of their cards wherever they sit (the Library, Discover, search, the calendar, profile lists, favourites and notes, a title's related and recommended rows, person and studio pages), and characters, staff, studios, profiles, reviews, forum threads and feed activities out of their own cards and rows. Every card and page pair has its own track. The page is laid out once at full size and scaled, the card and page swap while both are near the card's size, and how far the morph has gone is read from the container's bounds on screen rather than from a clock. While it moves, the page is drawn into a layer (`CompositingStrategy.Offscreen`), and so is the page under it, so the GPU scales a drawing instead of drawing both pages again on every frame. What changes on every frame stays outside those layers: the scrim is drawn over the page under the morph, since inside its layer the scrim's fade would change the whole layer each frame. A page opened from a link, or from a card that has no morph where it sits, slides in.
- `Morphs` carries the morph from the tap to the route. A card offers its source as it is tapped, only when it registered a morph where it sits (`canMorphHere`), and the destination's route takes it within a second, so an offer no navigation took never makes a later open morph. A title's key names the screen its card sat on as well as the title, so two cards of one title on two screens never share one. Only the moving pair takes part in a move: `AppTransitions.flies` lets a page's header fly only while that page opens or closes, and a card only toward that header, so the cards of the page below that show the same title stay where they are. Each entry's key is read off its route once (`EntryMorphKeys`).
- `PushBack` turns a push around from where the page is when back lands while the push still moves. NavHost would play the push backwards on an ease and then snap, which holds the page still for a few frames and then jumps it away. Its handler is only in place while a push moves, so a back swipe started in that window keeps the page moving under the finger and turns it around on release instead of scrubbing it. The pages' own back buttons take the same route.
- `CoverViewports` clips a cover flying back to its card to the visible area of the page it lands on, so it never crosses that page's top bar or chips. The cut is a rounded rectangle whenever it clears the corners' curves, which the GPU clips as it is. The general path an intersection makes goes through a mask the CPU draws and uploads, a new one on every frame of the flight.
- The theme's springs have no pixel threshold, so a move on them runs on for a fraction of a pixel after it looks finished. `settlingAt` in `AppMotion` gives every navigation and cover spring one.
- On a tablet the rail is drawn over the pages (`RailInset`). A tab page keeps the width it has beside the rail and a pushed page keeps the full width, so a push or a pop clips the rail away over them instead of laying both pages out again on every frame. Only the rail making way for a search on the same tab moves the tab's edge with it.
- Menus are drawn in the app's own window by `MenuHost` instead of a popup window, which cost two window manager round trips and a first draw into a new surface before a menu could appear. On the Galaxy M31 the time from a tap to the menu's first frame went from about 150 ms to two frames once warm, and from about 300 ms to about 120 ms on the first open. A touch outside closes a menu without reaching the page, back and Escape close it, a keyboard moves into it and returns to its button, and the page under it is hidden from the screen reader. Menus in a dialog or a sheet live in another window and keep their popup.

Lists and images were checked against the Samsung traces and left as they are. Every list item in a Hameru list fling was composed ahead of the frame that showed it (166 of 166), and the lazy lists with an obvious id already pass it as their key, so a larger cache window has nothing to win. Coil decodes each cover at the size it is drawn, and its memory cache, 12.5% of the heap or 32 MB on a 256 MB class phone, held a five screen round trip through the Trending grid without reloading a cover. Covers that fade in again after a fast fling on the M31 are ones that never finished loading during it, which a bigger cache would not change. Covers are decoded as RGB_565 software bitmaps (`ImageLoaderModule`), so each one is uploaded to the GPU the first time it is drawn. Hardware bitmaps would skip the upload, once the share cards and anything else that reads a cover's pixels ask for software ones.

Rules the moves keep: every move is a spring from the motion scheme, so the Motion setting and Remove animations apply everywhere. No page animates itself in, the navigation move is the only entrance. Chrome slides with its page without resizing what is under it. A move starts on a frame that is on screen: search restarts its spring once its first expanded frame is drawn, and a menu kept in a popup window, in a dialog or a sheet, starts its expand once that window has focus.
