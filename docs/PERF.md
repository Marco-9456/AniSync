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

`stableBenchmark` installs as `com.anisync.android.benchmark` beside the release and debug apps. It is the release build (R8, resource shrinking) signed with the debug key and marked profileable, so Macrobenchmark and Perfetto can attach without a debuggable runtime, which would distort every number. It also carries composition tracing, so Perfetto traces taken from it can name composables.

```bash
./gradlew :app:assembleStableBenchmark
adb install -r app/build/outputs/apk/stable/benchmark/AniSync-v<version>-arm64-v8a-benchmark.apk
```

Sign it in once on the device. Judge smoothness on a weak phone only from this build: a debug build there is slow for reasons the release build does not share.

### Macrobenchmarks

The `:macrobenchmark` module runs journeys against the benchmark build:

| Class | Journeys |
|---|---|
| `StartupBenchmark` | Cold and warm start to a drawn Library |
| `NavigationBenchmark` | First visit and revisit of every tab, Library card to title and back, title to one of its grids and back, the profile tabs |
| `ScrollBenchmark` | Flings through a long list on someone else's profile, and through Discover |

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
| `androidx.benchmark.fullTracing.enable` | `true` adds composable names to the traces |

Below API 34, Macrobenchmark resets compilation by reinstalling the app, which also signs it out, so the journeys leave compilation alone by default. Set the state from the shell before a run instead. To compile what the APK's profile names, as a phone does after its idle maintenance:

```bash
adb shell am broadcast -a androidx.profileinstaller.action.INSTALL_PROFILE \
  -n com.anisync.android.benchmark/androidx.profileinstaller.ProfileInstallReceiver
adb shell cmd package compile -f -m speed-profile com.anisync.android.benchmark
```

### Baseline Profile

`app/src/main/baselineProfiles/baseline-prof.txt` names the classes and methods that starting the app and the common journeys run, so Android compiles them ahead of time instead of interpreting them the first time they run after an install or an update. `startup-prof.txt` beside it names what a cold start loads, and `android.experimental.r8.dex-startup-optimization` in `gradle.properties` has R8 place those classes first in the primary dex.

On the Samsung Galaxy M31 the first recording took a cold start from 1128 to 1037 ms right after an update, from the startup layout alone, and from 818 to 677 ms once Android had compiled the profile.

Record them again after a large change to the screens:

1. `./gradlew :app:assembleStableProfiling :macrobenchmark:assembleStableProfiling`. The `profiling` build type is the benchmark build without R8, because a profile has to name classes as the source does, and the release build maps them through R8 itself.
2. On an emulator or device with API 34 or later, where clearing the app's profiles keeps it signed in, install the profiling APK for its ABI and the test APK, sign in, and set Open on to Library.
3. Run `adb shell am instrument -w -r -e class com.anisync.android.macrobenchmark.BaselineProfileGenerator com.anisync.android.macrobenchmark/androidx.test.runner.AndroidJUnitRunner` and leave the device alone until it finishes.
4. Pull `/sdcard/Android/media/com.anisync.android.macrobenchmark`, then `sort -u` every `*-baseline-prof.txt` into `baseline-prof.txt` and every `*-startup-prof.txt` into `startup-prof.txt`.

### Idle check

A screen at rest draws nothing. To check one:

```bash
adb shell dumpsys gfxinfo com.anisync.android.benchmark reset
# wait three seconds without touching the screen
adb shell dumpsys gfxinfo com.anisync.android.benchmark | grep "Total frames rendered"
```

Anything above 0 is either an animation the design asks for and that is on screen (the rainbow donator badge, an animated image in a bio) or something that never settles. On this phone's GPU any change repaints the whole window, so an animation nobody can see still costs a full frame each time. The profile used to redraw every frame because its collapsing header wrote its height from both the shared transitions' lookahead pass and the drawn pass, which measured a pixel apart and undid each other. A rainbow badge now pauses while it is off screen, and an animated bio image pauses while the header is docked (`LocalScrolledAway`), since there it still sits partly inside the window, behind the bar.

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
- `CoverMorph` grows a card into the page it opens and shrinks the page back into it. Titles grow out of their cards wherever they sit (the Library, Discover, search, the calendar, profile lists, favourites and notes, a title's related and recommended rows, person and studio pages), and characters, staff, studios, profiles, reviews, forum threads and feed activities out of their own cards and rows. Every card and page pair has its own track. The page is laid out once at full size and scaled, the card and page swap while both are near the card's size, and how far the morph has gone is read from the container's bounds on screen rather than from a clock. A page opened from a link, or from a card that has no morph where it sits, slides in.
- `Morphs` carries the morph from the tap to the route. A card offers its source as it is tapped, only when it registered a morph where it sits (`canMorphHere`), and the destination's route takes it within a second, so an offer no navigation took never makes a later open morph. A title's key names the screen its card sat on as well as the title, so two cards of one title on two screens never share one. Only the moving pair takes part in a move: `AppTransitions.flies` lets a page's header fly only while that page opens or closes, and a card only toward that header, so the cards of the page below that show the same title stay where they are. Each entry's key is read off its route once (`EntryMorphKeys`).
- `PushBack` turns a push around from where the page is when back lands while the push still moves. NavHost would play the push backwards on an ease and then snap, which holds the page still for a few frames and then jumps it away. Its handler is only in place while a push moves, so a back swipe started in that window keeps the page moving under the finger and turns it around on release instead of scrubbing it. The pages' own back buttons take the same route.
- `CoverViewports` clips a cover flying back to its card to the visible area of the page it lands on, so it never crosses that page's top bar or chips.
- The theme's springs have no pixel threshold, so a move on them runs on for a fraction of a pixel after it looks finished. `settlingAt` in `AppMotion` gives every navigation and cover spring one.
- On a tablet the rail is drawn over the pages (`RailInset`). A tab page keeps the width it has beside the rail and a pushed page keeps the full width, so a push or a pop clips the rail away over them instead of laying both pages out again on every frame. Only the rail making way for a search on the same tab moves the tab's edge with it.
- Menus are drawn in the app's own window by `MenuHost` instead of a popup window, which cost two window manager round trips and a first draw into a new surface before a menu could appear. On the Galaxy M31 the time from a tap to the menu's first frame went from about 150 ms to two frames once warm, and from about 300 ms to about 120 ms on the first open. A touch outside closes a menu without reaching the page, back and Escape close it, a keyboard moves into it and returns to its button, and the page under it is hidden from the screen reader. Menus in a dialog or a sheet live in another window and keep their popup.

Lists and images were checked against the Samsung traces and left as they are. Every list item in a Hameru list fling was composed ahead of the frame that showed it (166 of 166), and the lazy lists with an obvious id already pass it as their key, so a larger cache window has nothing to win. Coil decodes each cover at the size it is drawn, and its memory cache, 12.5% of the heap or 32 MB on a 256 MB class phone, held a five screen round trip through the Trending grid without reloading a cover. Covers that fade in again after a fast fling on the M31 are ones that never finished loading during it, which a bigger cache would not change.

Rules the moves keep: every move is a spring from the motion scheme, so the Motion setting and Remove animations apply everywhere. No page animates itself in, the navigation move is the only entrance. Chrome slides with its page without resizing what is under it. A move starts on a frame that is on screen: search restarts its spring once its first expanded frame is drawn, and a menu kept in a popup window, in a dialog or a sheet, starts its expand once that window has focus.
