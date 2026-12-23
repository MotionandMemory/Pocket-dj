# Outfit planner for Android: design

Status: approved in conversation on 2026-12-23. Items marked "builder's call"
were not discussed and can be changed.

## Intent
See a good outfit on the home screen each day, made only from clothes that are
clean. The assumed reason (not confirmed): less deciding in the morning, and no
planning around something that is in the wash.

## Goals
- Every item is a clean, product-style cutout, as if freshly pressed.
- Outfits come from typed moods or plans ("it's cold, I want to be comfy").
- Wear is counted; worn-out items become dirty and leave the available set.
- One Laundry day button resets it. Outfits can be favorited.
- Marking an item dirty offers a replacement that still works, or a new outfit.

## Non-goals
Accounts, sharing, shopping, an iPhone version, Play Store release.

## Anti-goals
- Suggesting something dirty.
- A picture that no longer looks like the real garment.

## Behavior
**Widget.** Today's outfit as cutouts, with Wear this, Another and a favorite
heart. Tapping an item opens it in the app. Widgets cannot type or take photos,
so those live in the app.

**Adding clothes.** Take or pick a photo; get a cutout, a pressed version and
suggested labels (type, color, warmth, dressiness), all editable. The user picks
the original cutout or the pressed picture.

**Asking.** Free text returns three outfits, each with a short reason. Local
weather is included automatically.

**Wear count.** Wear this adds one wear to each item. An item is dirty when its
wears reach its limit. Starting limits: shirts 1, sweaters 3, pants 5, most
accessories never. Editable per item.
- Builder's call: outerwear and shoes never; dresses 1.
- Builder's call: Wear this counts once per outfit per day and can be undone.

**Dirty pile.** Any item can be marked dirty by hand. If that breaks today's
look or a favorite, offer the closest clean replacement of the same type, or a
new outfit if none fits. A favorite keeps its original items; a swap is
temporary.

**Laundry day.** Resets all wears and dirty marks, with an undo. Items that were
not washed can be left out first.

**Privacy.** Data stays on the phone. Photos and requests leave only for the AI
steps; approximate location leaves only for the weather lookup.

## Approaches
1. **Native Android app with its own widget (chosen).** Real widget, camera and
   on-device background removal. Must be installed as an APK, outside the store.
2. **Web app.** Quickest to open, but cannot put a real widget on the home
   screen, which is the core of the request.
3. **Widget inside another app.** Less to build, but no camera or typing in it
   and little room for a wardrobe of pictures.

The native app was presented as "a small app behind the widget" and accepted
with the design; the comparison above was not shown in the conversation.

## Technical calls (all builder's calls)
- Kotlin, Jetpack Compose, Glance for the widget. Android 9 or newer.
- Everything is saved in one JSON file, replaced whole on each change. A wardrobe
  is small, so this is simpler than a database and can be tested without Android.
- ML Kit subject segmentation for the free on-device cutout (currently beta).
- Gemini API for pressed pictures, labels and outfit requests, using the user's
  own key, entered in the app and stored encrypted. Never in the repository.
  Google's example code names `gemini-nano-banana-3` (paid key required, can
  return a transparent background) and `gemini-helium`; both are settings.
  Third-party pages quote about $0.03 to $0.07 per picture; confirm on Google's
  pricing page before use.
- Only the cutout on white is uploaded, never the room behind it.
- Open-Meteo for weather, no key, with the location rounded to about 10 km.
- GitHub Actions builds the app. The test signing key is in the repository so
  that updates install over each other; it must not be used for a store release.
- Phone backup is off, so the wardrobe is lost if the app is deleted.
- The AI only proposes item IDs. App code checks that each is real, clean and
  makes a complete outfit. With no network or key, a local rule-based picker
  uses type, warmth, dressiness and color, so Another and swaps always work.

## First step and main risk
Test the pressed look on five of the user's real photos before relying on it. If
logos, patterns or colors change too much, the plain cutout becomes the default.
