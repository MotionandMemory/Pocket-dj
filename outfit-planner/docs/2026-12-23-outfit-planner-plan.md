# Outfit Planner Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An Android app and home-screen widget that suggests outfits from the user's own clean clothes.

**Architecture:** `:core` is plain Kotlin holding every wardrobe rule, with no Android code, so it is fully unit tested. `:app` holds storage, camera, AI, weather, screens and widget. App and widget both go through `WardrobeRepository`.

**Tech Stack:** Kotlin, Compose, Glance 1.2.0, Room, ML Kit subject segmentation 16.0.0-beta1, Gemini API, Open-Meteo, JUnit, Robolectric.

**Spec:** `outfit-planner/docs/2026-12-23-outfit-planner-design.md`

## Global Constraints
- All files live under `outfit-planner/`; Pocket DJ files are not touched.
- Package `com.outfitplanner`; minSdk 26.
- Wear limits: TOP 1, SWEATER 3, BOTTOM 5, DRESS 1, OUTERWEAR/SHOES/ACCESSORY never (`null`).
- Never suggest a dirty item. AI output is only item IDs, checked by `:core`.
- API key is entered in the app, stored encrypted, never logged or committed.
- Everything except pressed pictures, auto labels and free-text asking works offline.

## Review Focus
1. Double-tapping Wear this: counts once (Task 1).
2. AI returns unknown, dirty or duplicate IDs: outfit dropped, local picker fills in (Task 3).
3. No clean bottoms left: clear "nothing clean" result, no crash (Task 2).
4. Item deleted while in a favorite: favorite shown as incomplete, with a replacement offered (Task 2).
5. Large camera photo: scaled to 1600 px longest side before processing; widget images to 300 px (Tasks 5, 7).

## Task 1: Wear, dirty and laundry rules
**Files:** Create `settings.gradle.kts`, `core/build.gradle.kts`, `core/src/main/kotlin/com/outfitplanner/core/{Model,Laundry}.kt`; Test `core/src/test/kotlin/com/outfitplanner/core/LaundryTest.kt`

**Produces:**
```kotlin
enum class Category(val defaultLimit: Int?) { TOP, SWEATER, BOTTOM, DRESS, OUTERWEAR, SHOES, ACCESSORY }
data class Item(val id: String, val name: String, val category: Category, val colors: List<String>,
  val warmth: Int /*1..5*/, val dressiness: Int /*1..5*/, val wearLimit: Int?, val wears: Int = 0, val markedDirty: Boolean = false)
val Item.isDirty: Boolean
data class Outfit(val itemIds: List<String>, val reason: String = "")
data class WearLog(val epochDay: Long, val itemIds: Set<String>)
data class Wardrobe(val items: List<Item>, val log: List<WearLog> = emptyList())
fun Wardrobe.wear(outfit: Outfit, epochDay: Long): Wardrobe
fun Wardrobe.markDirty(id: String): Wardrobe
fun Wardrobe.laundryDay(except: Set<String> = emptySet()): Wardrobe
```
Undo restores the previous `Wardrobe`, kept by the caller.

- [x] Write failing tests: `shirtDirtyAfterOneWear`, `pantsDirtyOnFifthWear`, `accessoryNeverDirtyFromWear`, `sameOutfitSameDayCountsOnce`, `sameOutfitNextDayCountsAgain`, `markedDirtyIsDirtyAtZeroWears`, `laundryResetsWearsAndMarks`, `laundryLeavesExceptedItemsUnchanged`
- [x] Run `gradle :core:test`; expect compile failure
- [x] Implement; run again; expect PASS; commit

## Task 2: Outfit picker and swaps
**Files:** Create `core/.../Picker.kt`; Test `core/.../PickerTest.kt`

**Produces:**
```kotlin
data class Wish(val warmth: Int, val dressiness: Int)
fun isComplete(items: List<Item>): Boolean  // DRESS, or TOP/SWEATER + BOTTOM
fun score(items: List<Item>, wish: Wish): Double
fun Wardrobe.suggest(wish: Wish, count: Int = 3, avoid: Set<Set<String>> = emptySet()): List<Outfit>
sealed interface Swap { data class Replace(val outfit: Outfit, val newId: String): Swap
  data class NewOutfit(val outfit: Outfit): Swap; data object NothingClean: Swap }
fun Wardrobe.swap(outfit: Outfit, missingId: String, missingCategory: Category, wish: Wish): Swap
```
Score: closeness to warmth and dressiness, plus color harmony (neutrals match all; at most two non-neutral colors). Shoes added when a clean pair exists; outerwear when `wish.warmth >= 4`. `swap` replaces every unavailable item, not only `missingId`.

- [x] Write failing tests: `neverSuggestsDirty`, `noCleanBottomsAndNoDressGivesEmpty`, `dressNeedsNoBottom`, `coldWishAddsOuterwear`, `avoidGivesDifferentOutfit`, `swapKeepsOtherItemsAndCategory`, `swapPicksClosestWarmthAndDressiness`, `swapFallsBackToNewOutfit`, `swapReportsNothingClean`, `swapWorksWhenItemWasDeleted`
- [x] Run, implement, run to PASS, commit

## Task 3: AI answer checking and wish reading
**Files:** Create `core/.../Asking.kt`; Test `core/.../AskingTest.kt`

**Produces:**
```kotlin
fun outfitPrompt(request: String, clean: List<Item>, tempC: Double?): String
fun Wardrobe.acceptOutfits(json: String, wish: Wish): List<Outfit>  // always tops up from suggest()
fun localWish(request: String, tempC: Double?): Wish
```
Expected JSON: `{"outfits":[{"itemIds":["..."],"reason":"..."}]}`.

- [x] Write failing tests: `promptListsOnlyCleanItems`, `unknownIdDropped`, `dirtyIdDropped`, `duplicateOutfitDropped`, `brokenJsonFallsBackToPicker`, `coldAndComfyIsWarmAndCasual` (warmth >= 4, dressiness <= 2)
- [x] Run, implement, run to PASS, commit

## Task 4: Android app and storage
**Files:** Create `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/.../data/{Db,WardrobeRepository,KeyStore}.kt`; Test `app/src/test/.../WardrobeRepositoryTest.kt`

**Produces:** `WardrobeRepository` with `wardrobe: Flow<Wardrobe>`, `today: Flow<Outfit?>`, `favorites: Flow<List<Outfit>>`, and suspend `addItem`, `updateItem`, `deleteItem`, `wearToday`, `another`, `toggleFavorite`, `markDirty`, `laundryDay(except)`, `undo`. Each change is one Room transaction, then a widget refresh.

- [ ] Write failing Robolectric tests: `wearSurvivesReopen`, `undoRestoresAfterLaundry`, `favoriteKeepsOriginalItemsAfterSwap`
- [ ] Run `gradle :app:testDebugUnitTest`, implement, run to PASS, commit

## Task 5: Photos
**Files:** Create `app/.../photo/{ImageScaler,Cutout,GeminiClient,WeatherClient}.kt`; Test `app/src/test/.../ClientsTest.kt` with recorded replies

**Produces:** `ImageScaler.fit(bitmap, maxSide)`, `Cutout.cut(bitmap): Bitmap`, `GeminiClient.press(bitmap): Bitmap`, `.label(bitmap): Item`, `.outfits(prompt): String`, `WeatherClient.tempC(lat, lon): Double?`. Pressed picture is requested on plain white, then cut out on the phone. The press prompt forbids changing color, pattern, logo, buttons or shape.

- [ ] Write failing tests: `largePhotoScaledTo1600`, `badKeyGivesReadableError`, `noNetworkKeepsPlainCutout`, `weatherFailureGivesNull`
- [ ] Run, implement, run to PASS, commit

## Task 6: Screens
**Files:** Create `app/.../ui/{MainActivity,TodayScreen,ClosetScreen,AddItemScreen,DirtyScreen,FavoritesScreen,SettingsScreen}.kt`; Test `app/src/test/.../ScreensTest.kt`

- Today: outfit, text box, three answers with reasons, Wear this, Another, heart, tap an item to swap or mark dirty.
- Closet: grid by category, clean/dirty shown, item editor with wear limit.
- Add: camera or gallery, original beside pressed, choose one, edit labels.
- Dirty: pile, add to pile, Laundry day with "didn't wash" ticks, Undo.
- [ ] Write failing Compose tests: `laundryDayEmptiesPile`, `dirtyItemOffersSwap`, `emptyClosetInvitesFirstPhoto`
- [ ] Run, implement, run to PASS, commit

## Task 7: Widget
**Files:** Create `app/.../widget/{OutfitWidget,WidgetActions}.kt`; Test `app/src/test/.../WidgetTest.kt`

Cutouts at 300 px, Wear this, Another, heart; an item opens in the app; empty and nothing-clean states; a new outfit each morning.
- [ ] Write failing tests: `showsTodaysItems`, `wearButtonCallsRepositoryOnce`, `nothingCleanShowsLaundryPrompt`
- [ ] Run, implement, run to PASS, commit

## Task 8: Installable build and real-photo test
- [ ] Run `gradle test :app:assembleDebug`; expect PASS and an APK
- [ ] User installs it, adds a key, tries five real photos and the widget. No emulator is available in the build container, so camera, ML Kit and the live widget are only proven here.
- [ ] If pressed pictures change logos, patterns or colors, make the plain cutout the default
