# Capsula — letters to your future self

Capsula is a time-capsule app. You write a letter to the person you will be, choose when it may be
opened, and seal it. Until that moment the letter can't be read or edited: the app only shows a live
countdown and the "seal" (the shape of your words, hidden behind shimmering glyphs). When the time
comes, you break a wax seal by pressing and holding it, the letter decodes itself on screen, and you
reply to your past self. Over time the app shows how your feelings changed between writing and reading.

**Why it is useful:** writing to your future self is a known reflection technique. It helps set
intentions ("did you start running?"), makes progress visible ("I was anxious, now I'm fine"), and
turns ordinary days into small events to look forward to.

Built with **Kotlin, Jetpack Compose, Material 3, Navigation Compose, MVVM (ViewModel + StateFlow),
Room, Retrofit, Firebase Authentication, Cloud Firestore and WorkManager**.

**Version history:** v1 — UI and navigation; v2 — Room, drafts, lifecycle, history, trash;
v3 — REST API with Retrofit (Inspire tab); **v4 (End-term)** — accounts, user profile, cloud sync,
offline cache, background work and notifications.

## Guest vs signed-in user

| | Guest (no account) | Signed-in user |
|---|---|---|
| Write, seal, open, reply, trash | ✅ stored only on this phone | ✅ stored on the phone **and** in the cloud |
| Insights, Inspire quotes | ✅ | ✅ |
| "Capsule is ready" notifications | ✅ | ✅ |
| Cloud backup of capsules, restore on a new phone | — | ✅ |
| Automatic background sync | — | ✅ |
| Profile (name, email, member since, backup status) | sign-up / sign-in screen | ✅ loaded from Firestore |

The app is fully usable without an account, so the guest role is real, not a locked screen. The cloud
features are protected twice: in the app (`SyncRepository` and the profile do nothing without a signed-in
user, the Sync worker is only scheduled for signed-in users) and on the server (Firestore rules in
[`firestore.rules`](firestore.rules): a user can read and write only `users/{their uid}`).

* **Sign up**: name, email, password, repeat password. **Sign in**: email, password. Input is validated
  before any request (`AuthValidator`): empty fields, email format, password at least 6 characters,
  passwords match, name length. Errors are shown under each field.
* **Auth errors** from Firebase are turned into clear messages: wrong email or password, account already
  exists, weak password, too many attempts, no internet.
* **Session.** Firebase keeps the session on the device, so after restarting the app the user is still
  signed in (`AuthDataSource.currentUser` is a `StateFlow` updated by an `AuthStateListener`).
* **Sign in from guest mode.** Capsules written as a guest are uploaded to the new account.
* **Log out** asks for confirmation (and warns if some changes are not uploaded yet), stops the background
  sync, removes the account's capsules from the phone and returns to guest mode. Signing in again restores them.

## Offline mode, network and synchronization

**Room is the single source of truth.** Every screen reads Room through `Flow`, so the app works the same
with and without internet. The network only updates Room.

* **Quotes (Retrofit).** `OfflineFirstQuoteRepository` saves every page in the `quotes` table. When the
  Inspire screen is opened, the cache is refreshed if it is older than 30 minutes; the refresh button
  always loads a new page. Network errors are retried 3 times (1 s, then 2 s pause). Without internet
  the screen keeps showing the saved quotes with a banner "No internet connection… Showing quotes saved on …"
  and a **Retry** button. With an empty cache it shows a full-screen loading, error (with Retry) or empty state.
* **Capsules (Firestore).** Every change marks the capsule as not synced (`is_synced = 0`) and asks
  WorkManager to sync. `SyncRepository.sync()`:
  1. capsules deleted forever on the phone are deleted in the cloud (their ids are kept in `deleted_capsules`);
  2. capsules from the cloud are compared with local ones by `remote_id` (a UUID): new ones are added
     (with a "Restored from cloud backup" history event), newer versions replace older ones
     (conflicts: **the last change wins**, by `updated_at`), and capsules deleted on another phone are removed;
  3. local changes are uploaded and marked as synced;
  4. the time of the sync and the number of capsules are saved in the user's profile.
* The profile shows how many changes are **waiting to upload**, the last sync time and the sync status
  (waiting for internet / syncing / failed / everything backed up), with a **Sync now** button.
* Firestore calls have a 15 s timeout and errors are mapped to clear messages (`CloudException`).

## Background work and notifications

| Work (WorkManager) | When | Constraints | On failure |
|---|---|---|---|
| `CapsuleSyncWorker` (one-time, unique `capsule-sync`, `REPLACE`) | after every change, after sign-in, **Sync now** | network connected | retry with exponential backoff (30 s, 60 s…), up to 3 attempts, then `failure` |
| `CapsuleSyncWorker` (periodic, `capsule-sync-periodic`, `KEEP`) | every 6 hours while signed in | network connected, battery not low | same |
| `UnlockReminderWorker` (one-time, unique `unlock-{id}`, `REPLACE`) | delayed until the capsule's opening time; replaced when it is postponed | — | retry, then `failure` |

The reminder worker reads the capsule from Room again before notifying, so a capsule that was opened,
postponed, trashed or deleted in the meantime does not produce a notification.

**Notifications** (`CapsulaNotifications`) come only from real events:
* "A capsule is ready to open" — channel **Capsule reminders** (high importance). Tapping it opens that capsule.
* "N capsules were restored from your account" — channel **Cloud backup** (low importance), after a sync
  downloads capsules (for example, signing in on a new phone).

On Android 13+ the app needs `POST_NOTIFICATIONS`. The Vault shows a card explaining why; **Allow** opens
the system dialog. If the user refused, the card offers **Open settings** instead (the system dialog
won't appear again). The permission is checked again every time the user returns to the app, and every
notification is skipped safely if it is not granted.

## Additional feature: the capsule lifecycle with history

Every capsule moves through a multi-step workflow. Each step has its own rules, and every transition
is written to a separate Room table, so each capsule keeps a full, persistent history.

```
 DRAFT ──seal──▶ SEALED ──time passes──▶ READY ──break the seal──▶ OPENED ──reply──▶ (replied)
   ▲  │           │   ▲                    │
   └──┘ edit      │   └──── postpone ──────┘   (max 3 times, only later, never earlier)
                  └── rename (the letter stays sealed)

 Any stage ──move to trash──▶ TRASH ──restore──▶ back, with its history
                                 └──delete forever──▶ capsule and history erased
```

| Step | What the user does | Rule enforced |
|---|---|---|
| Draft | Writes, saves, comes back, edits | Only a title is required; drafts can be edited any number of times |
| Seal | Chooses an opening time and seals | Full validation: title, letter of at least 10 characters, mood, a future date. After sealing the letter can't be edited |
| Postpone | "Not ready to read it?" pushes the opening by a day, a week or a month | Only sealed or ready (not yet opened) capsules; at most 3 times; the new time is always later. A ready capsule that is postponed becomes sealed again |
| Rename | Changes the title of a sealed capsule | The letter itself stays sealed |
| Open | Holds the wax seal | Only when the countdown has ended |
| Reply | Picks today's mood and answers past self; can edit the reply later | Only after opening; a mood is required |
| Trash | Deletes with confirmation; **Undo** in the snackbar or **Restore** in the Trash screen | Soft delete: the capsule and its history stay in the database until "Delete forever" (also confirmed) |

The history is shown as a timeline on each capsule's screen, and the **Recent activity** feed on the
Insights screen joins events from all capsules. Insights also counts drafts in progress and how many
times capsules were postponed.

## Screenshots

### End-term: accounts, profile, offline, notifications

| Profile (guest) | Sign up with validation | Profile (signed in) |
|---|---|---|
| ![Guest](screenshots/11_profile_guest.png) | ![Sign up](screenshots/12_sign_up.png) | ![Profile](screenshots/13_profile.png) |

| Inspire offline (cached quotes) | Notification permission card | "Capsule is ready" notification |
|---|---|---|
| ![Offline](screenshots/14_inspire_offline.png) | ![Permission](screenshots/15_notification_card.png) | ![Notification](screenshots/16_notification.png) |

### Lifecycle

| Draft, edited and sealed later | Postponing the opening | History timeline | Trash with restore |
|---|---|---|---|
| ![Draft](screenshots/07_draft.png) | ![Postpone](screenshots/08_postpone.png) | ![History](screenshots/09_history.png) | ![Trash](screenshots/10_trash.png) |

### Core screens

| Vault | New capsule | Sealed capsule |
|---|---|---|
| ![Vault](screenshots/01_vault.png) | ![New capsule](screenshots/02_create.png) | ![Sealed](screenshots/03_sealed.png) |

| Wax seal | Opened letter | Insights |
|---|---|---|
| ![Wax seal](screenshots/04_wax_seal.png) | ![Opened](screenshots/05_opened.png) | ![Insights](screenshots/06_insights.png) |

## Features

1. **Write, save as a draft, seal.** Title, letter, an optional question for future you, your current
   mood, and the opening time: a preset (1 minute to 1 year) or any future date from the Material 3
   date picker. The same form is used to continue a draft. The form validates input, warns before
   discarding changes, and keeps what you typed even if Android kills the app in the background.
2. **Vault with live countdowns.** A `LazyColumn` with stable keys (the capsule id). Every capsule shows
   a ticking countdown and a progress bar. Filters (All / Drafts / Sealed / Ready / Opened) show counts.
   Capsules that are ready to open pulse gently and are listed first. A sealed capsule turns into a
   ready one at the exact second its countdown ends. The trash icon shows how many capsules are in the trash.
3. **The seal.** A sealed capsule's screen shows a countdown ring and the letter as glyphs that change
   every second: you see that your words are there, but not what they say.
4. **Opening ritual.** Press and hold the wax seal for 1.6 s (with haptic feedback; lifting the finger
   early rolls the ring back). The letter then decodes from glyphs into text, left to right.
   TalkBack users can open it with a regular accessibility action.
5. **Then and now.** After reading, you pick how you feel now and write a reply to your past self.
   The app compares the two moods ("You feel better than when you wrote this"). The reply can be edited.
6. **Lifecycle, history and trash** (see above).
7. **Insights.** Counts of drafts / sealed / ready / opened capsules and postponements, the next capsule
   to open with its countdown, a chart of moods at sealing time, how often you felt better, the same or
   worse when opening, the average and longest wait, and recent activity across all capsules.
8. **Inspire (REST API + offline cache).** A tab with quotes loaded from the internet and saved in Room.
   They are still shown without internet; refresh loads another page, **Write a letter** opens the form.
9. **Accounts and cloud backup.** Sign up, sign in and log out (Firebase Authentication). Signed-in users
   get a cloud copy of every capsule (Cloud Firestore) and a profile screen.
10. **Notifications.** "A capsule is ready to open" at the exact moment the countdown ends, even if the
   app is closed (WorkManager). Tapping the notification opens that capsule.
11. **Feedback and empty states.** Every action confirms itself with a snackbar ("Reply saved",
   "Now opens on …", "… moved to trash · Undo"); every list has an empty state that says what to do next.

The app starts empty: there is no demo data. To try the full flow quickly, seal a capsule with the
**1 minute** preset and wait for the notification.

## Architecture (MVVM + Repository)

```
UI (Compose)          ViewModel (StateFlow)       Repository                     Local (Room)             Remote
-------------         ---------------------       ----------------------         --------------------     ---------------------------
Vault, Create,   ---> Vault/Create/Detail/   ---> CapsuleRepository         ---> CapsuleDao               
Detail, Trash,        Trash/InsightsViewModel      └ OfflineCapsuleRepository     capsules
Insights                                                                          capsule_events
                                                  SyncRepository ------------->   deleted_capsules   <--> CloudDataSource
                                                   (called by CapsuleSyncWorker)                            └ FirestoreDataSource
Inspire          ---> InspireViewModel       ---> QuoteRepository           ---> QuoteDao (quotes)   <--  QuotesApiService (Retrofit)
                                                   └ OfflineFirstQuoteRepository
Profile, Auth    ---> ProfileViewModel,      ---> AccountRepository         ------------------------->   AuthDataSource
                      AuthViewModel                                                                        └ FirebaseAuthDataSource
                                                  WorkScheduler (interface) ---> WorkManager: CapsuleSyncWorker, UnlockReminderWorker
```

* **Three kinds of models.** DTOs for the network (`QuoteDto`, `CapsuleDto`, `UserDto`), Room entities
  (`CapsuleEntity`, `CapsuleEventEntity`, `QuoteEntity`, `DeletedCapsuleEntity`) and domain models for the
  UI (`Capsule`, `CapsuleEvent`, `Quote`, `UserProfile`, `AuthUser`), with mapper functions between them.
* **Interfaces for data sources** (`AuthDataSource`, `CloudDataSource`, `WorkScheduler`, `QuoteRepository`):
  repositories don't depend on Firebase or WorkManager directly, and unit tests use fakes.
* **Room.** Version 2 of the database. `capsules` 1 — N `capsule_events` (foreign key, `ON DELETE CASCADE`,
  `JOIN` for the activity feed). Full CRUD with `Flow` for reading and `suspend` for writing; `@Transaction`
  methods change a capsule and add a history event atomically.
* **Migration 1 → 2** (`Migrations.kt`, no destructive fallback): adds `remote_id` (a random id is
  generated for every existing capsule) and `is_synced` to `capsules`, a unique index on `remote_id`,
  and the new tables `deleted_capsules` and `quotes`. Capsules from version 1 keep working and are
  uploaded on the first sign-in.
* **UI state.** `StateFlow` + `collectAsStateWithLifecycle()`. Sealed states where only one state is
  possible (`ProfileUiState = Loading | Guest | SignedIn`, `ProfileLoad = Loading | Success | Error`,
  capsule detail states), a data class where data and an error can be shown together (`InspireUiState`:
  cached quotes **and** "no internet"). One-time events (snackbars, closing the sign-in screen) go through a `Channel`.
* **Manual DI.** `AppContainer` (created in `CapsulaApplication`) owns the database, data sources,
  repositories and `WorkScheduler`. `AppViewModelProvider.Factory` builds every ViewModel.

### Navigation

`NavHost` with nine destinations: `vault`, `insights`, `inspire`, `profile` (bottom navigation, tab state
saved and restored), `auth?signUp={signUp}` (one screen for sign in and sign up), `trash`, `create`,
`edit/{capsuleId}` and `capsule/{capsuleId}`. Route arguments are read by ViewModels from `SavedStateHandle`.

### Project structure

```
app/src/main/java/com/capsula/app/
├── CapsulaApplication.kt, MainActivity.kt
├── di/AppContainer.kt
├── data/model/            Capsule, CapsuleEvent, Mood, Quote, User (domain models)
├── data/local/            CapsulaDatabase, entities, CapsuleDao, QuoteDao, Migrations, Converters, Mappers
├── data/remote/           Retrofit (QuotesApiService, QuoteDto), Firebase (FirebaseAuthDataSource, FirestoreDataSource), CapsuleDto
├── data/repository/       CapsuleRepository, QuoteRepository, AccountRepository, SyncRepository
├── domain/                CapsuleRules, CapsuleValidator, AuthValidator, InsightsCalculator, TimeFormatter…
├── work/                  WorkScheduler, WorkManagerScheduler, CapsuleSyncWorker, UnlockReminderWorker
├── notifications/         CapsulaNotifications (channels, permission check, notifications)
└── ui/                    vault/ create/ detail/ insights/ trash/ inspire/ profile/ auth/ components/ navigation/ theme/
app/src/test/              unit tests: rules, validation, statistics, repositories with fake DAO, sync, quote cache, ViewModel
firestore.rules            Firestore security rules
```

## Installation and configuration

Requirements: **Android Studio Ladybug (2024.2.1) or newer**, JDK 17 or 21 (bundled with Android Studio),
Android SDK 35. Minimum supported Android version: 8.0 (API 26).

1. Clone the repository and open it in Android Studio (**File → Open**).
2. **Firebase** (needed only for accounts and cloud backup; without it the app runs in guest mode):
   1. In the [Firebase console](https://console.firebase.google.com/) create a project and add an Android
      app with the package name `com.capsula.app`.
   2. Download `google-services.json` and put it into the `app/` folder.
      The file is in `.gitignore` and is **not** committed; the Google services Gradle plugin is applied
      only when the file exists.
   3. **Authentication → Sign-in method:** enable **Email/Password**.
   4. **Firestore Database:** create a database, then open **Rules**, paste the contents of
      [`firestore.rules`](firestore.rules) and press **Publish**.
3. Sync Gradle, choose an emulator or a device and press **Run ▶**.

From the command line: `./gradlew installDebug` or `./gradlew assembleDebug`. Unit tests: `./gradlew test`.

There are no API keys or test accounts in the repository: create your own account in the app.

**How to check the features:**
* Offline: open Inspire once, turn on airplane mode, open it again — the saved quotes and the offline banner are shown.
* Sync: sign up, create a capsule offline — the profile shows "Waiting to upload: 1"; turn the internet
  back on and the counter goes to 0 (the capsule appears in Firestore under `users/{uid}/capsules`).
* Restore: log out and sign in again — the capsules come back with a "Restored from cloud backup" notification.
* Notifications: seal a capsule with the **1 minute** preset and close the app.
* Session: sign in, swipe the app away from recents and launch it again — you are still signed in.

## Tech stack

Kotlin 2.0 · Jetpack Compose (BOM 2024.12) · Material 3 · Navigation Compose 2.8 ·
Lifecycle ViewModel / runtime-compose 2.8 · Room 2.6 (KSP) · Retrofit 2.11 + Gson ·
Firebase Authentication + Cloud Firestore (BoM 33.7) · WorkManager 2.10 · Kotlin coroutines and Flow · JUnit 4.
