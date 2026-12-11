# AGENTS.md — Quran Words (كلمات القرآن)

> **This file is the single binding reference for every Agent and contributor.** It describes the **ideal final application** under Clean Code / Clean Architecture standards. Any existing code that does not comply is considered **technical debt to be fixed** — do not document it as reality; correct it to what is described here. See `docs/REFACTOR_PLAN.md` for the remediation roadmap.
>
> **Base framework:** `AGENTS.base.md` (Android Project Engineering Guide) — discovery, decision discipline, and quality gates. When project-specific rules conflict with the base, follow: (1) explicit product requirement, (2) this file, (3) the base. Document any architectural deviation via Decision Log.

---

## 1) Product Overview

**Quran Words** — A comprehensive linguistic Quran dictionary, **100% offline** after the database is downloaded.

| Area | Details |
|---|---|
| **Content** | 114 surahs, 6236 ayat, 77,429 word occurrences, 21,295 unique words, 1,642 verified roots, 5,273 masadir, 16,245 derivatives |
| **Features** | Surah/Juz index, ayah viewer with per-word morphology, root dictionary with classical definitions (Lisan al-Arab / al-Sihah / Maqayis), masadir & derivatives with patterns, AI root meanings per root (hissi/tatawwur/furuq), comprehensive search (root/word/masdar/ayah) with Arabic normalization, bookmarks for surahs & ayat, last-read tracking, database management (download/import) |
| **Database** | Single file `quran_words.db` (~118 MB) — downloaded from GitHub Releases or imported from device storage. **No fake data.** If the database is not ready, only the download screen is shown |
| **Platform** | Android Min SDK 24, Target 36, Compose Material3, full Arabic RTL |
| **Repository** | `https://github.com/AhmedSaadi0/quran-words-android` — open data source `AhmedSaadi0/quran-words` |
| **Business model** | Offline reference utility, B2C free, no auth/billing/subscription, no ads — freemium is **not** applicable |
| **Distribution** | Google Play + GitHub Releases (APK) + direct DB download from `media.githubusercontent.com` / `github raw` |
| **Supported languages** | Arabic (primary, RTL required), English (surah names + transliteration secondary). No other locales at launch |

---

## 2) Business & Domain Rules

### 2.1 Users & Roles
- **Single role: anonymous offline user.** No registration, no login, no admin/moderator/tenancy. Base §4.3 *Anonymous user only* applies; multi-tenancy is **explicitly out of scope**.
- No permissions matrix — every installed app has full read access to the local corpus. Write is limited to local preferences (bookmarks, last-read, theme, font size) and DB file replacement.

### 2.2 Core Entities & Invariants
- `Surah(114)`, `Ayah(6236)`, `Word(21295 unique / 77429 positions)`, `Root(1642)`, `Masdar(5273)`, `Derivative(16245)`, `Morphology`, `Bookmark`, `LastRead`.
- `6236 ayat` and word positions are **immutable reference data** — never created/edited/deleted by the client except via atomic DB file replacement.
- Business invariants: ayah numbering per surah is canonical; `word_ayah.position` is contiguous `1..word_count`; root text is normalized Arabic without diacritics.

### 2.3 Critical User Journeys
1. **First launch → DB missing → Download/import DB (118MB) → Home**
2. **Browse surahs by Surah/Juz → Open SurahDetail (paged 20) → Scroll with pagination → Tap word → Morphology sheet → Navigate to RootDetail**
3. **Search (Arabic-normalized) → Tabs: Roots/Masadir/Derivatives/Ayat → Open result**
4. **RootDetail → Tabs: Meanings/Masadir/Derivatives/AyatOccurrences (paged 30) → Tap ayah → SurahDetail at exact ayah**
5. **Bookmark surah/ayah → View Bookmarks → Resume last-read**

Success: user finds any word’s root, its classical meanings, and every Quran occurrence with context. Failure cases: DB not ready, network fails during download, search with blank/normalized-empty query.

### 2.4 Functional Scope (what is / is not)
- Includes: browsing, paging, search/filter, bookmarks, preferences, DB download/import, Arabic normalization, deep linking to `SurahDetail(surahId, ayah)`.
- Excludes: auth, payments, realtime, push, WorkManager, file uploads, social, sync, multi-device.

### 2.5 Non-Functional Requirements
- Offline-first, text-only, large read-only dataset, accessibility for Arabic readers, startup <2s cold on mid-range device.

---

## 3) Architecture Decision

```
Architecture:           Clean 3-layer (Presentation/UI → Domain → Data) + Core
Why:                    Medium app — 77k word positions + 11 tables + search with Arabic
                        normalization + pagination + bookmarks justify testability and
                        boundary clarity. Simpler 2-layer (UI→Data) was considered and
                        rejected: it would leak Room/SQLite into Composables (seen in
                        MorphologyBottomSheet) and make business logic untestable.
                        Full multi-module was deferred (single :app with feature folders;
                        extract :core/:data only if team >3).
Main dependency dir:    Presentation knows Domain contracts; Domain is pure Kotlin with
                        no Android deps; Data implements Domain contracts. Core has no
                        dependency on Data/Domain/UI. (Base §2.4 / §5.1 medium app).
State management:       UDF + StateFlow UiState/Event/Effect per feature; ViewModel → UseCase → Repository.
Module strategy:        Single module :app; feature-first folders; shared components only when truly reusable.
Data strategy:          OFFLINE_FIRST, Room single source of truth (prepackaged file), no sync.
```

Document any future architectural deviation (e.g., adding multi-module, Ktor, WorkManager) via Decision Log §20.

---

## 4) Non-Negotiable Principles

1.  **Clean Architecture — Dependency Rule:** `domain` knows nothing about `data` or `ui`. `data` depends on `domain` via interfaces. `ui` depends only on `domain`.
2.  **SOLID:** Single Responsibility (SRP), Open/Closed (OCP), Dependency Inversion (DIP).
3.  **DRY / KISS / YAGNI:** No duplication, no premature complexity, no unrequested features. Do not introduce abstractions solely for theoretical purity (Base §2.2).
4.  **UDF (Unidirectional Data Flow):** `Event → ViewModel → UiState → Screen`. No DB/network logic inside a `@Composable`.
5.  **Fail Fast & Explicit:** No silent `catch` + `emit(emptyList())`. Every failure is mapped to `Result.Error`, surfaced to the user or logged via Crashlytics.
6.  **Testability First:** Any code that cannot be tested without the Android framework needs refactoring.

---

## 5) Package & Identity

```
Unified package (namespace + applicationId + every Kotlin package):
  com.quranwords

Source: short product identity (see Decision Log #24; replaced reverse-DNS io.github.ahmedsaadi0.quranwords on 2026-09-27)
```

- Every Kotlin file starts with `package com.quranwords.<layer>.<feature>`
- `com.example` must not exist anywhere.
- `AndroidManifest.xml` and `app/build.gradle.kts` have identical `namespace` and `applicationId`.

---

## 6) Tech Stack — Ideal

| Layer | Technology | Notes |
|---|---:|---|
| **Language** | Kotlin 2.2, Coroutines + Flow, Serialization | Gradle Kotlin DSL |
| **UI** | Compose BOM, Material3, Navigation Compose **Typed** (`@Serializable` routes), Paging3 | Material3 + Natural Tones tokens |
| **DI** | **Hilt** — `@HiltAndroidApp`, `@AndroidEntryPoint`, `@Module @InstallIn(SingletonComponent::class)` | Strong default for medium app (Base §6.2); simpler DI rejected due to 6+ ViewModels + testability |
| **Local data** | Room 2.7 (pre-packaged DB), DataStore Preferences | Room is single source of truth; DataStore for settings/bookmarks |
| **Remote data** | OkHttp (DB download/import) | Retrofit/Moshi only when a JSON API appears; not needed today |
| **Serialization** | Kotlinx Serialization / Moshi | As needed for API DTOs |
| **Background work** | Coroutines only (`viewModelScope`, `Dispatchers.IO` injected) | `WorkManager` not used — no durable deferrable work. **Documented exception (Decision #54):** the user-initiated 118 MB DB download runs in an app-scoped session + `dataSync` foreground service so it survives leaving the screen. |
| **Monitoring** | **Firebase Crashlytics only** + Analytics (no AI/AppCheck/Auth/Firestore) | No analytics without product requirement (Base §30) |
| **Quality** | ktlint (official), detekt, Android Lint, R8, Room schema export |  |
| **Testing** | JUnit, Turbine, Mockk, Robolectric, Compose Test Rule, Roborazzi screenshot |  |

> **Removals:** `firebase-ai`, `firebase-appcheck-*`, `accompanist-permissions`, `camera-*`, `coil`, `play-services-location` — remove from `libs.versions.toml` and `app/build.gradle.kts` unless a documented need appears (see §17 for the `coil` exception). Evaluate any new dependency against Base §24 (stdlib first, maintenance/security, version compat).

---

## 7) Ideal Folder Structure

```
app/src/main/java/com/quranwords/
├── App.kt                          # @HiltAndroidApp
├── MainActivity.kt                 # @AndroidEntryPoint — single RTL provider
│
├── core/
│   ├── di/                         # AppModule, DatabaseModule, NetworkModule, DispatcherModule
│   ├── navigation/                 # NavGraph, Typed Routes, BottomNavItems
│   ├── datastore/                  # PreferencesDataStore (no global Context.dataStore extension)
│   ├── theme/                      # Color.kt, Type.kt, Shapes.kt, Theme.kt, Motion.kt
│   └── util/                       # Result.kt, ArabicNormalizer.kt, Constants.kt, QuranMetaData.kt
│
├── data/
│   ├── local/
│   │   ├── db/                     # QuranDatabase (Room), Entities, Daos
│   │   └── datasource/             # SurahLocalDataSource, AyahLocalDataSource, RootLocalDataSource
│   ├── remote/
│   │   └── datasource/             # DatabaseDownloadDataSource (interface + OkHttp impl)
│   ├── preferences/
│   │   └── UserPreferencesDataSource
│   └── repository/                 # QuranRepositoryImpl, UserPreferencesRepositoryImpl
│
├── domain/
│   ├── model/                      # Surah, Ayah, WordToken, RootItem, RootDetail... (pure Kotlin)
│   ├── repository/                 # QuranRepository (interface), UserPreferencesRepository (interface)
│   └── usecase/                    # GetSurahsUseCase, GetAyatPagedUseCase, GetRootDetailUseCase, SearchUseCase...
│
└── ui/
    ├── home/                       # HomeContract (UiState/Event/Effect) + HomeViewModel + HomeScreen + components
    ├── surah/                      # SurahIndex + SurahDetail (separate folder per screen)
    ├── roots/                      # RootsList + RootDetail
    ├── search/                     # SearchScreen
    ├── bookmarks/                  # BookmarksScreen
    ├── setup/                      # DatabaseSetupScreen
    ├── guide/                      # MorphologyGuideScreen
    └── components/                 # AyahItemCard, RootItemCard, WordChip... (<150 lines per file)
```

**Rules:**
- Each feature has its own folder containing `Contract + ViewModel + Screen + Components`.
- Target file <300 lines, function <40 lines, screen <250 lines — split by **responsibility, not number alone** (Base §28: *Do not split into meaningless fragments*). God files >400 lines are a signal, not an absolute law.
- `core` does not depend on `data/domain/ui`. `domain` does not depend on `data/ui`.
- This structure matches Base §7 default for medium Compose apps; for a truly small app fewer layers would have been chosen — not this one.

---

## 8) Data Layer — Rules & Strategy

### 8.1 Golden Rule: Room Is the Only Source
```kotlin
// DatabaseModule — the only ideal way
@Module @InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides @Singleton
    fun provideDatabase(@ApplicationContext ctx: Context): QuranDatabase =
        Room.databaseBuilder(ctx, QuranDatabase::class.java, "quran_words.db")
            .createFromFile(ctx.getDatabasePath("quran_words.db")) // pre-packaged 118 MB
            .fallbackToDestructiveMigration(false)
            .build()
}
```
- Raw `SQLiteDatabase.openDatabase(..., OPEN_READONLY)` is **forbidden**. Every query goes through a `DAO` (Base §15).
  - **Current debt (Decision #55):** the read paths still use raw SQLite, but only through the single `QuranDbConnection` owner; Room is schema-only and never opened. A full Room cutover remains tracked debt.
- `QuranDatabase` owns all entities and exports its `schema` (`exportSchema = true`).

### 8.2 Source of Truth & Connectivity (Base §13-14)
- **Model:** `OFFLINE_FIRST`. Source of truth is local `Room` after DB install. No remote API as source of truth; network is used only to fetch the DB file.
- **What works offline:** everything — browsing, morphology, search, bookmarks, preferences. **What needs internet:** DB download/import only.
- **Sync:** none (read-only corpus). No conflict resolution, no retry queue, no bidirectional sync (Base §14 — *Do not implement sync complexity without requirements*). Future sync (e.g., user-contributed meanings) would require a new ADR.
- **Cache/stale policy:** N/A — file is immutable versioned asset.

### 8.3 Prepackaged Database Lifecycle (Base §15 — large prepackaged DB)
- **Install:** `createFromFile(getDatabasePath())`; file is `118_534_144L` expected, `>50_000_000L` ready-check in one DataSource only.
- **File replacement:** `QuranDbConnection.replaceFrom()` → close the live handle → delete `wal/shm` → `renameTo()` (or `copyTo` fallback) → bump generation. Only `data/local/QuranDbConnection.kt` opens or closes the raw DB; queries hold a shared lock for their whole duration, so replacement/deletion waits for in-flight cursors instead of closing under them. Readiness + generation are published as a `StateFlow`; construction performs no disk I/O (the first probe and temp cleanup run on `Dispatchers.IO`). Deleting removes the file, `-wal/-shm/-journal` and every `*.tmp`, clears the stored version and flips readiness.
- **Upgrades:** destructive recreation is acceptable (no user-generated DB content to migrate except prefs/bookmarks which are DataStore, not DB). Document in `DatabaseConstants`.
- **Backup:** `allowBackup=true` with `dataExtractionRules` that **never** back up `quran_words.db` (`§17 Security`).

### 8.4 DataSource
- `LocalDataSource` is a thin interface over DAOs — no mapping logic.
- `RemoteDataSource` is an interface for download/import — implemented as `OkHttpDownloadDataSource` injected with `OkHttpClient`.
- Mapping `Entity ↔ Domain` is explicit in `data/mapper` or repository; do not leak entities to UI (Base §13.2).

### 8.5 Repository
- `QuranRepositoryImpl` depends only on `DataSource` objects, not directly on `Context`.
- No seed data inside the repository. No `getSeedAyat()` / `getSeedRoots()`. When `!isDatabaseReady()` it returns `Result.Error(DbNotReady)` and the UI shows `DatabaseSetupScreen`.
- Every function returns `Result<T>` or `Flow<Result<T>>`, never a silent `emptyList()`. Repositories coordinate data access, not business rules (Base §13.3).

### 8.6 Toggles
- `isDatabaseReady()` checks `file.exists() && length > 50 MB` in exactly one DataSource — canonical constant in `DatabaseConstants`.

---

## 9) Domain Layer — Rules

```kotlin
// Good: has business value (Arabic normalization lives in UseCase, not repository)
class SearchUseCase @Inject constructor(
    private val repo: QuranRepository,
    private val normalizer: ArabicNormalizer
) {
    suspend operator fun invoke(query: String): Result<SearchResult> {
        val normalized = normalizer.normalize(query)
        if (normalized.isBlank()) return Result.Success(SearchResult())
        return repo.searchAll(normalized)
    }
}
```

- `domain/model` is pure Kotlin — no `@Entity` or `@ColumnInfo`, no Android deps (Base §8.2).
- `domain/repository` contains interfaces only.
- Create a UseCase only when it adds business value: validation, Arabic normalization, multi-repo orchestration, reusable behavior, or testable logic. **Avoid trivial `UseCase → repo.getX()`** with no value (Base §11). For this project: `SearchUseCase` and `GetRootDetailUseCase` are justified; plain `GetSurahById` without logic may delegate directly — document the exception.
- ViewModels only map `Result → UiState`.

---

## 10) UI Layer — Rules

### 10.1 Contract (Required for Every Screen with Meaningful State)
```kotlin
data class SurahDetailUiState(
    val isLoading: Boolean = true,
    val surah: Surah? = null,
    val ayat: List<Ayah> = emptyList(),
    val isLoadingMore: Boolean = false,
    val error: String? = null
)
sealed interface SurahDetailEvent { data class WordClicked(val word: WordToken): SurahDetailEvent }
sealed interface SurahDetailEffect { data class NavigateToRoot(val id: Int): SurahDetailEffect }
```
- For a trivial screen with one callback, a full Event hierarchy is not required (Base §10.2).
- Effects are one-time (navigation, snackbar) — do not store them as persistent state (Base §10.3).

### 10.2 ViewModel
```kotlin
@HiltViewModel
class SurahDetailViewModel @Inject constructor(
    private val getAyatPaged: GetAyatPagedUseCase,
    @IoDispatcher private val io: CoroutineDispatcher
) : ViewModel() {
    private val _uiState = MutableStateFlow(SurahDetailUiState())
    val uiState: StateFlow<SurahDetailUiState> = _uiState.asStateFlow()
    // never `new QuranRepositoryImpl()` — injection only
}
```
- No `AndroidViewModel` except when strictly necessary. Do not pass `Application` to a repository (Base §8.1).
- `Dispatchers` are injected via `DispatcherModule` to allow `TestDispatcher` (Base §22: injected dispatchers when testability benefits).

### 10.3 Composable
- A screen receives `uiState: UiState` + `onEvent: (Event) -> Unit` only. No `viewModel()` inside deeply nested components. Stateless + hoisted state (Base §17.1).
- **Forbidden:** `remember { QuranRepositoryImpl(context) }` inside `MorphologyBottomSheet` — data is passed down from the ViewModel.
- Decomposition: `HomeScreen` (<200 lines) composes `HomeHeader`, `DbBanner`, `QuickNavRow`, `StatsGrid`, `FeaturedRoots`.
- `Modifier.animateItem()` and `Crossfade` are unified via `AppMotion.DurationMedium = 250ms`.

### 10.4 Design System & Tokens (Base §17.2)
- Centralize colors, typography, shapes, dimensions, motion — do not hardcode arbitrary values per screen.
- Colors come from `Color.kt` only (Natural Tones). No hardcoded `Color(0xFF...)` inside screens.
- Shapes are unified: `ShapeSmall 12dp / ShapeMedium 16dp / ShapeLarge 20dp`.
- Icons are vector `Icons.Filled.*`, not emoji as a primary interactive element. Emoji is secondary decoration only.
- Typography comes from `Typography` only. Ayah font sizes flow via `fontSize: StateFlow<Float>` from `UserPreferences`.
- Provide `@Preview` for key components where useful.

### 10.5 Accessibility & Responsiveness (Base §18 / §17.4)
- Semantics: `contentDescription` for surah/ayah/bookmark actions; minimum 48dp touch targets; not color-only signals; contrast per Material3.
- Support font scaling (DataStore `fontSize`); test with large fonts and long translations.
- Responsive: phones primary; tablets via adaptive padding (`WindowInsets`, no fixed dp assumptions).

---

## 11) Navigation

```kotlin
@Serializable data object Home
@Serializable data object SurahIndex
@Serializable data class SurahDetail(val surahId: Int, val ayah: Int = 1)
@Serializable data class RootDetail(val rootId: Int)

NavHost(startDestination = Home) {
    composable<Home> { HomeScreen(...) }
    composable<SurahDetail> { backStackEntry.toRoute<SurahDetail>() }
}
```

- Centralized, type-safe routes (Base §16). No string routes like `route = "surah_detail/{surahId}?ayah={ayah}"`.
- Navigation decisions come from ViewModel effects / screen callbacks, not from reusable leaf components (Base §16).
- `BottomNavItem` holds `icon: ImageVector` + `labelRes: Int` + `route: Any`. Explicit arguments; document deep links when added.

---

## 12) State & Preferences

- `UserPreferencesRepository` is an interface with a single `DataStore` implementation in `core/datastore`. Prefer DataStore over SharedPreferences for new code (Base §6.4).
- Keys are centralized in a `PreferencesKeys` object. No global `Context.dataStore` extension in a repository file.
- `darkMode: 0=system/1=light/2=dark` and `dynamicColor: Boolean` are clearly separate — do not write two keys in the same `edit` block.

---

## 13) Error Handling

```kotlin
sealed interface Result<out T> {
    data class Success<T>(val data: T): Result<T>
    data class Error(val message: String, val cause: Throwable? = null): Result<Nothing>
}
```

- `Result` is `Success|Error`; `Loading` belongs in `UiState.isLoading`, not as a terminal Result (Base §12.2).
- Map low-level exceptions to domain errors (`DbNotReady`, `DownloadFailed`) where useful; do not expose raw exceptions (Base §12.3).
- Repository catches exceptions → `Result.Error` + `Log` + `Crashlytics.recordException`.
- ViewModel maps `Result` → `UiState(error=...)`. Screens handle `loading/success/empty/error` explicitly with retry where appropriate (Base §12.4) — no silent `emptyList`.

---

## 14) Utilities & Constants

- **`ArabicNormalizer`** in `core/util` — `stripDiacritics` + `normalizeAr` with mandatory unit tests — pure Kotlin, no Android deps.
- **`QuranMetaData`** — split `QuranMetaConstants` into `SurahMetadata` (114 surahs) + `MorphologyMaps` (POS/Forms) + `Stats`.
- No magic constants (`118_534_144L`, `50_000_000L`) scattered — define as `const val DB_EXPECTED_SIZE = 118_534_144L` in `DatabaseConstants`.

---

## 15) Testing

| Level | What | Tool |
|---|---:|---|
| **Unit** | `ArabicNormalizer`, UseCases (success/error/empty/boundary), mappers, ViewModel with Turbine | JUnit + Mockk + Turbine |
| **Local Data** | DAO + `LocalDataSource`, migrations | Robolectric + Room inMemory |
| **UI** | `AyahItemCard`, `RootItemCard`, `SearchScreen` journeys | Compose Test Rule + unified `testTag` |
| **Screenshot** | `HomeScreen`, `SurahDetailScreen` | Roborazzi |
| **Integration** | Download → Install → Browse flow | Instrumentation where critical (Base §25.4 — only critical journeys) |

- `testTag` format: `"<feature>_<element>_<id>"` (e.g. `surah_item_2`, `word_15`) per Base §25.3.
- Do not create expensive E2E for every minor component (Base §25.4).

---

## 16) Build & Quality

- `libs.versions.toml` is clean — no dead `// implementation(...)` comments; unused dependencies are removed (Base §24).
- `gradle.properties`: `org.gradle.caching=true`, `configuration-cache=true`, `nonTransitiveRClass=true`.
- CI pipeline (GitHub Actions — Base §27): `Build → ktlintCheck + detekt + lintDebug → testDebugUnitTest → assemble`. Do not claim a check passes without running it (Base §27).
- `Room` exports its schema to `app/schemas/`. Dependency checks via `detekt`/`lint` locally and in CI (Base §26).
- **Agent build policy — manual verification only:** Agents must **never** run `./gradlew`, `gradle`, `assembleDebug`, `ktlintCheck`, `detekt`, `lintDebug`, or `test*` commands automatically. Instead list the exact command(s) for the user to run and wait for their output. This avoids heavy local builds and respects the user's environment.

---

## 17) Performance & Security

### 17.1 Performance (Base §21)
- Ayat via `Paging3` (20/page) and ayat occurrences via 30/page — not manual `delay(300)`. Large lists use efficient lazy lists and paging (Base §21).
- Avoid main-thread DB; use `Dispatchers.IO` injected. No premature optimization without evidence.
- Images: **currently none** — the app is text-only. No image library is needed today, so `coil` stays removed per §6. If remote images are ever introduced, add `coil` then via ADR and use `rememberAsyncImagePainter` + `crossfade`.

### 17.2 Security & Privacy (Base §20)
- **Sensitive data:** none — Quran text is public; no PII, financial, health, location, or auth tokens. No secure storage needed beyond DataStore for prefs/bookmarks.
- **Hardcoding:** never hardcode secrets, credentials, or API keys; no secrets are committed.
- **Permissions:** `INTERNET` only for read paths; plus `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` and `POST_NOTIFICATIONS` for the user-initiated DB download (Decision #54). No location/camera/media/biometrics. Do not request unnecessary permissions (Base §20).
- **Logging:** never log passwords/tokens/PII/secrets; Crashlytics logs are scrubbed (Base §30).
- **Network:** HTTPS only for DB download via OkHttp; cert pinning not required for public GitHub assets — document if private source is added.
- **Backup:** `android:allowBackup="true"` with `dataExtractionRules` that **never** back up `quran_words.db` (large asset + reproducible).
- **Data collection:** no analytics without explicit product requirement (Base §30).

---

## 18) Coroutines, Dispatchers & Background Work

- Structured concurrency: `viewModelScope` / `lifecycleScope`; no `GlobalScope` for app work (Base §22).
- Injected dispatchers (`@IoDispatcher`, `@MainDispatcher`) via `DispatcherModule` — testable and avoids hardcoding (Base §22).
- No `WorkManager`/background workers for this project — durable deferrable work does not exist (Base §23). **Exception (Decision #54):** the user-initiated DB download runs in `DatabaseInstallSessionImpl` under `@ApplicationScope` (SupervisorJob + IO) and mirrors into `DatabaseDownloadService` (`dataSync` FGS + progress/result notifications). Work must never be collected in a screen's `viewModelScope`; `startForeground` is called immediately, `onTimeout` stops safely, and `ForegroundServiceStartNotAllowedException` falls back to in-process with an explicit UI note.

---

## 19) Agent Workflow

### 19.1 Seven-Phase Workflow (Base §33)
1. **Understand** — read `AGENTS.md`, `README.md`, `docs/REFACTOR_PLAN.md`, relevant feature code, `build.gradle.kts`.
2. **Discover** — identify business model, users, journeys, data strategy, offline model, security (already documented in §2-3; re-confirm if product changes).
3. **Decide** — document architecture/DI/state/navigation choices with reasons (Decision Log §20).
4. **Generate / Implement** — follow `Domain → Data → Presentation/VM → UI → Navigation → Tests` order (adjust when required).
5. **Verify** — **do not run builds yourself**; instead list the exact `ktlintCheck`/`detekt`/`lintDebug`/`assembleDebug`/`testDebugUnitTest` commands for the user to run, then wait for their output. Verify loading/error/empty handled, RTL/a11y respected, and never claim a check passes without user-provided output.
6. **Report** — list Implemented/Changed/Tests/Checks/Limitations/Debt; never claim untested checks.
7. **Iterate** — keep changes focused; avoid mixing unrelated features (Base §32).

### 19.2 Do / Don't (quick reference)

| Do ✅ | Don't ❌ |
|---|---|
| Read `AGENTS.md` before any change | Never create new code under `com.example` |
| Use Hilt to inject every dependency | Never `new QuranRepositoryImpl(context)` in a ViewModel/Composable |
| Add `UiState/Event/Effect` for every screen with meaningful state | Never put DB/network logic inside a `@Composable` |
| Add a test for every UseCase with business value | Never silently `catch(e: Exception){ /*fallback*/ }` |
| Use `Result<T>` for error handling; keep `Loading` in `UiState` | Never `emit(emptyList())` to hide failure |
| Split files by responsibility (target <300 lines) | Never ship a God screen >400 lines |
| Use the unified `testTag` convention | Never use emoji as a primary interactive icon |
| Run `ktlintCheck` before committing | Never leave dead commented code like `// implementation(...)` |
| Document architectural decisions | Never silently change architecture |

### 19.3 Change Discipline (Base §32)
- Search existing code before adding abstractions. Focused diffs only. Preserve unrelated behavior. Review diff, remove debug code and unused imports, verify formatting.

---

## 20) Decision Log

| # | Decision | Context | Options considered | Chosen | Reason | Trade-offs | Date |
|---|---|---|---|---|---|---|---|
| 1 | Package `io.github.ahmedsaadi0.quranwords` | Repo `AhmedSaadi0/quran-words-android`, need Play-safe unified namespace | `com.example` / `com.aistudio.quranwords.wkzq` / `io.github...` | `io.github.ahmedsaadi0.quranwords` | Reverse DNS of GitHub repo, globally unique, matches discovery product identity | Longer package, renames ~30 files | 2026-08-29 |
| 2 | Room as single source of truth + prepackaged `quran_words.db` | 77k positions, 11 tables, 118MB read-only corpus, offline-first | `SQLiteDatabase.openDatabase` raw / Room only / Room + raw fallback | Room `createFromFile` only | Type-safe DAOs, schema export, transactions; raw access was leaking into ViewModels | Must handle `wal/shm` on replace; destructive migration acceptable | 2026-08-29 |
| 3 | Paging3 for ayat (20/page) and ayat-occurrences (30/page) | 286 ayat/surah max, 854 occurrences/root max; loading all at once causes jank | Load all / manual `LIMIT/OFFSET` + `delay` / Paging3 | Paging3 + injected Dispatchers | Efficient lazy lists (Base §21), smooth pagination per §17 | Extra PagingSource boilerplate, but needed at scale | 2026-08-29 |
| 4 | Hilt DI | 6+ ViewModels, Room, OkHttp, DataStore | Manual construction / Koin / Hilt | Hilt | Constructor injection, centralized `SingletonComponent` modules, testable `TestDispatcher` | Gradle KSP overhead, but justified for medium app (Base §6.2) | 2026-08-29 |
| 5 | Crashlytics only (remove firebase-ai/appcheck/auth) | No auth/realtime feature today | Keep all Firebase / Minimal Crashlytics | Crashlytics + Analytics only | Least privilege, smaller APK, no unused deps (Base §24) | Re-add via ADR if server features appear | 2026-08-29 |
| 6 | Remove `coil`/camera/location/Permissions deps | Text-only app, no images/location | Keep commented deps / Remove | Remove | YAGNI, avoid accumulation (Base §24) | Re-add with ADR when image feature is justified | 2026-08-29 |
| 11 | Typed `@Serializable` navigation before feature migrations (UI_REFACTOR_PLAN Phase 2) | 11 `composable{}` blocks on string routes with silent `?: 1` fallbacks (`AppNavigation.kt`, `Screen.kt`) | typed nav first / after features | Typed nav first | Feature screens land on final nav structure; navigation touched once | Earlier nav churn before screens move | 2026-09-10 |
| 12 | Defer Paging3, keep manual `LIMIT/OFFSET` paging | §17.1 mandates Paging3 but it touches DAOs+repo, outside the screens/VMs refactor scope; manual paging works | Paging3 now / defer + clean delay-debounces inside feature phases | Defer (follow-up roadmap) | Keeps UI refactor focused; §17.1 non-compliance is temporary and logged | Manual paging + `delay` hacks remain until follow-up | 2026-09-10 |
| 13 | Remove all emojis (interactive + decorative) | §10.4 requires vector icons; bottom-nav/nav tabs/theme buttons use emoji | interactive only / all emojis out | All out (vectors + `contentDescription`) | Consistent with completed RootDetail cutover; no half-state | More icon work per screen | 2026-09-10 |
| 14 | Slim MainViewModel → AppStateViewModel | 10-concern holder injected into every screen; exposes `downloadManager` publicly | slim app-state / dissolve into per-concern VMs | Slim: single `AppPreferencesUiState` via one `combine`; theme/language → `ui/settings/` VM at Phase 9 | Screens stop collecting 10 granular flows; single app-prefs source | App-state object still shared across screens | 2026-09-10 |
| 15 | Atomic Feature Migration — no mechanical ViewModel-split phase | Splitting `ViewModels.kt` mechanically then refactoring each VM again = double churn | mechanical split first / atomic per-feature extraction | Atomic: each feature phase extracts its own VM + Contract + Route + Screen in one change | No file touched twice; `ViewModels.kt` shrinks monotonically until deleted (Phase 10) | `ViewModels.kt` persists mid-refactor | 2026-09-10 |
| 17 | Prefs → domain interface + full MainViewModel dissolution | Phase 11 closure: concrete `data/repository/UserPreferencesRepository` with global `Context.dataStore`; feature VMs already own their slices after Phases 3–9 | keep concrete class / interface + core/datastore impl | `domain/repository/UserPreferencesRepository` + `core/datastore/UserPreferencesDataStore` (`@Binds` in `core/di/PreferencesModule`); MainViewModel deleted — MainActivity uses `SettingsViewModel`, AppNavigation takes zero VMs | AGENTS §12 compliant; testable fakes in VM tests; dead prefs members removed | DataStore key migration none (same file); `colorMode` legacy key left unused in store | 2026-09-11 |

| 18 | Bookmarked ayat visible in reading view (visual only) | `bookmarkedAyat` collected in `SurahDetailViewModel` but never rendered; users could not tell bookmarked verses apart from selected ones in `MushafFlowBlock` | new bookmark token+icon per ayah / reuse `tertiary` amber wash + marker tint / blend alphas | Reuse `tertiaryContainer` (0.35) wash for bookmarked, `primaryContainer` (0.4) for selected; combined = selection wash + bookmark-tinted end-marker; TalkBack action gains `(محفوظة)`; parsing `"surah:ayah"`→`Set<Int>` in `SurahDetailScreen`, forwarded via `SurahAyatList`→`MushafFlowBlock` | No new theme token (tertiary already maps to QuranGold/Amber light+dark), no new gesture/toggle — `ToggleAyahBookmark` stays unwired; avoids muddy alpha blending, keeps selection dominant | Block-level `Text` cannot host per-ayah icons/tags; single-ayah toggle from reading view still missing (follow-up) | 2026-09-16 |

| 19 | Selection auto-clear + back dismisses selection first | After bookmark/copy/share the selection bar stayed; system back exited the surah mid-selection | keep selection / clear on each action; `BackHandler` vs header-back only | Optimistic `_selection.clear()` in `bookmarkSelection()` + `ClearSelection` after share/copy success in `Route`; `BackHandler(enabled=isSelectionMode && selectedWord==null)` → `ClearSelection` in `SurahDetailScreen` | Instant feedback, standard reader UX; back still exits when idle or sheet open | No per-action undo; `ShareSelection` clear fires after sheet launch, not on sheet result | 2026-09-16 |

| 20 | Subtle selection motion + bookmark snackbar (no SpanStyle animation) | Selection bar swap was abrupt; count changes snapped; bookmark gave no feedback | animate wash via `animateColorAsState` / snap wash + animate bar+count / full expressive motion | Snap wash (avoids per-frame HarfBuzz reshaping on low-end); `AnimatedContent` fade+8dp slide (200ms) for header↔bar, 150ms directional tick for count; `BookmarkSelection` intercepted in `Route` (count captured pre-clear) → `ShareHandler.showMessage` with new `bookmarked_ayat_count` plural (en+ar) | Zero text-relayout cost; only tiny nodes animate; snackbar reuses built-in motion | Wash transitions stay instant by design; no press-scale on action icons (ripple only) | 2026-09-16 |

| 21 | Range selection replaces select-all (anchor + union) | `SelectAllAyahs` only covered loaded pages; users needed whole-surah smart select without extra buttons | keep button + load full surah / remove button / anchor range on long-press | Removed `SelectAllAyahs` event+button from SurahDetail (kept `SelectionState.selectAll` for RootDetail); `anchorId` added to shared `SelectionState` (additive, no break); long-press in selection mode → `RangeSelect` (union `min..max`), normal tap stays toggle; VM pages-in far end behind via `ensureAyahLoaded`; TalkBack gains range action | No new buttons/gestures to learn; range ids apply instantly even unloaded; single-Text span limits unchanged | No replace-mode (union only); deselected-anchor memory may surprise until cleared | 2026-09-16 |

| 22 | Target-ayah pulse on deep scroll (stepped, 3 flashes) | Deep links (search/root/bookmark/juz/last-read) scrolled to the ayah but users couldn't spot it | smooth `animateColorAsState` wash / stepped on-off blink / static highlight | Stepped blink (450ms lit / 300ms unlit ×3, `primaryContainer` 0.55) in `SurahDetailScreen` (`entryDidScroll`+`pulseDone` saveable, `pulseAyah`/`pulseLit` → `SurahAyatList`→`MushafFlowBlock` top-priority span); fires only if entry scroll moved; skipped when animator scale is 0 (reduced motion) | ~6 spaced relayouts instead of ~200 per-frame HarfBuzz reshapings; no nav-param changes; rotation-safe | Wash still snaps (no smooth fade by design); rotation mid-pulse may replay once | 2026-09-16 |

| 23 | Overlay pulse replaces stepped span blink (2 soft fades, ~1s) | Stepped span blink felt heavy/slow (2.2s, full-ayah 0.55 wash flashing) | softer+faster stepped blink / smooth GPU overlay fade | Overlay wins: `pulseGeometry` line-bands from `TextLayoutResult` drawn behind text in `drawWithContent` (same centered-last-line clip/translate split); `Animatable` alpha 0→0.5→0.12 ×2 (200/100/180ms) self-driven in owning block, `onPulseDone` clears; span path + `pulseLit` + Screen delays removed; `AnnotatedString` static → zero relayout | Smooth + fast feel at GPU-rect cost only; ~1s total; reduced-motion/scroll gates kept | Opaque static wash (selected/bookmarked) covers overlay there — acceptable, already marked; mid-pulse font change may replay once | 2026-09-16 |

| 24 | Package shortened to `com.quranwords` | Owner request for short product identity; supersedes Decision #1 | keep `io.github...` / shorten to `com.quranwords` | `com.quranwords` for namespace + applicationId + all Kotlin packages | Requested brand identity; shorter manifest/data paths | Breaks Play update continuity (new app id, prefs/DB re-install); less globally unique than reverse-DNS | 2026-09-27 |

| 25 | Progress rings + Telegram-style adjacent-surah switch; surah bookmark action removed from surah screen | Top bar had a low-value surah-bookmark toggle (bookmarks already managed in Bookmarks/Index) and no position feedback; users wanted continuous reading across surahs | keep bookmark button / move switch to tab-bar / edge drag + vertical slide | (a) Bookmark button/icons/event/slice removed from SurahDetail (Bookmarks/SurahIndex/Home untouched); top bar gains two 36dp rings — mushaf page (page number + position within the surah) and juz (juz number + progress within the juz; both arcs fill up as the reader advances, revised same-day from ayah/remaining after feedback) (`ReadingProgress.kt` pure QuranIndex prefix-sum math + `ReadingProgressRings.kt`, read via `derivedStateOf` in rings' composition only). (b) `SurahSwitchGesture` second `NestedScrollConnection` (observational while scrolling — consumes only to unwind a live pull; edges via `canScrollForward/Backward`; overscroll disabled locally with `LocalOverscrollConfiguration provides null` because Android 12+ stretch otherwise eats edge deltas before parent connections see them; rubber-band visual pull = 0.4 × raw travel clamped ±60dp with the 110dp arming threshold measured on raw travel; fires on **release** in `onPreFling`, springs back otherwise; cancellation intercepted in `onPreScroll` taking only `min(|delta|,|accumulated|)` because the child list swallows reverse drags; instance keyed on `listState` only with gates/callback via `rememberUpdatedState`) navigates to neighbor `SurahDetail(enter = FromNext/FromPrev)` with `popUpTo<SurahDetail>{inclusive=true}`; "next" arms only when the repository reports `hasMore == false`; transitions live in `RouteTransitions.kt` (vertical iff both entries are SurahDetail and target `enter != Normal`, all 4 slots + NavHost popEnter fade), `Load(immediate=true)` skips warm-up delay, deep-link pulse suppressed on switch entries | Position feedback is glanceable; continuous reading without losing back-stack; zero new deps (verified Compose 1.7.2 nested-scroll APIs); screen stays ~400 lines via component extraction | Surah-level bookmarking no longer possible from reading view (by design); switch gated to fully-loaded surahs so no pagination races; `pullPx` not fed to a `MutableState` (draw-phase read) to avoid per-frame recomposition | 2026-10-14 |

| 26 | Unified Arabic ergonomic text scale (`ArabicTextScale`) replacing the dual absolute/multiplier font convention | One preference (`fontSize`) was applied as absolute sp in the mushaf but as a `fontSize/24f` multiplier over Material 3 Latin defaults in lexicon cards — so Arabic body copy sat at 14sp (microscopic with tashkeel) and barely grew while verses jumped past 32sp; unusable for elderly/low-vision readers | keep both conventions / scale the mushaf down to a theme-relative baseline / central Arabic scale anchored on the mushaf | `ArabicTextScale.calculate(userFontSize, quranFont.lineHeightMultiplier)` → `CardTextScale` (verse / wordTitle / explanation / metadata) with verse = mushaf 1:1, titles `20+0.85Δ` capped at 36sp, body `max(16, 17+0.75Δ)` (never Material's 14sp), labels `max(13, 14+0.5Δ)`, Arabic leading ×1.7 for tashkeel; pure (non-`@Composable`) so it is unit-testable; `FontSizePreference` in `core/util` is the single range (18–48) enforced by DataStore, both ViewModels and the slider, so mushaf and cards can never clamp differently; legacy `TextScale.kt` and dead `AyahItemCard` deleted | Same slider now means the same physical size everywhere; verses match the mushaf exactly; cards stay legible at every position; one testable token instead of per-card multipliers | Word headlines cap at 36sp (deliberate card-safety cap, not full 1:1); preference range floor rises 1→18, so legacy values below 18 clamp up on read | 2026-10-14 |

| 27 | Deep-link window fetched through the target + N+1 word loading batched into one query | Entering at `targetAyah > 1` rendered ayah 1 for a frame, then hunted for the target: `loadSurah` always queried `offset 0`, `ensureAyahLoaded` paged 20 at a time (6+ serial round-trips), and `animateScrollToItem` replayed the jump. Root cause of the jank was `getAyatBySurahPaged` calling `loadWordsForAyah` per row (21 queries per 20-ayah page, 151 for a 150-ayat window) | keep offset-0 paging / anchor the window / batch the morphology query | (a) `QuranRepositoryImpl`: one `IN (…)` query for the whole page's morphology grouped by `ayah_id` in Kotlin; the 21-column projection and its mapper are shared with the single-ayah loader so they cannot drift (21 queries → 2 per page). (b) `Load(surahId, targetAyah, immediate)` threads the target into the load: `initialAyatLimit` fetches through it in one query (+10 runway, clamped to the surah) and the 200ms warm-up applies only to ayah-1 entries. (c) Screen: initial placement always uses `scrollToItem` (animation reserved for in-session page chips) and the ayat list is not composed at all while `isInitialPositionSettled == false` for `targetAyah > 1`, so index 0 cannot reach the screen | Ayah 1 is structurally unreachable on a deep link; one round-trip instead of a page loop; ordinary paging is ~10× cheaper too | Scrolling up past ayah 1 of a window still stops at a wall (true backward paging remains a follow-up); deep links load up to ~150 rows up-front (now 2 queries) | 2026-10-15 |

| 28 | Full-surah loading replaces 20-ayah pagination + single merged scroll connection | 20-ayah paging over finite static data (max 286 ayat) spawned the whole pagination state machine (`_hasMore`, offsets, `ensure*` page loops, deadlocks, infinite spinners) for zero rendering benefit — `LazyColumn` already virtualizes. Separately, two nested-scroll connections shared the screen and the framework offers reverse drags to the header first (`NestedScrollNode.onPreScroll` is parent-before-self), so cancelling a switch pull expanded the header while the pull stayed frozen | keep paging + split connections / swap modifier order (relies on undocumented folding order) / full load + merged connection | (a) `QuranRepository.getAyatBySurahFull`: one ayat-text query + morphology in `chunked(100)` IN-queries (≤4 round-trips worst case); paged API deleted from interface, impl and test fake. (b) ViewModel keeps zero paging state: `NearingEnd`/`EnsureAyahLoaded`/`EnsurePageLoaded` events, `isLoadingMore`/`hasMoreAyat` state, all page loops and the `initialAyatLimit` window rule deleted; range selection is a pure state update. (c) `SurahReadingScrollConnection`: one connection with explicit `onPreScroll` phases (1. cancel live pull via consume-min, 2. quick-return header with unchanged physics, 3. remainder to list); edge observer and release-to-fire unchanged; `rememberNestedScrollCollapse` deleted. Placement, pulse, last-read and rings work unchanged — the target block always resolves first pass | No pagination state to deadlock; cancel always unwinds the pull before chrome moves; worst-case entry is a handful of bounded queries | Backward paging no longer exists because there is nothing left to page (whole surah in hand); `getAyatBySurah` Flow remains untouched (pre-existing dead API, out of scope) | 2026-10-15 |

| 29 | Play In-App Updates (flexible flow) with a UI-owned launch port | Users were not informed when Play Console published a release; non-blocking flexible banner chosen for a reference utility; review flags: no Activity context in Data/VM, no listener leaks, background-completed downloads must surface on resume, modern launcher API only | poll own GitHub manifest + link to Play / blocking immediate flow / Play In-App Updates API | Play In-App Updates flexible flow: pure-domain `AppUpdateResult`+`AppUpdateRepository`; `data/remote/PlayAppUpdateDataSource` implements the domain repository AND the UI-owned `AppUpdateFlowLauncher` port; the composition owns `rememberLauncherForActivityResult(StartIntentSenderForResult)` + `AppUpdateOptions`, the data layer only fetches fresh single-use `AppUpdateInfo` and starts Play's sheet THROUGH the launcher (no Activity/Context in Data/VM); cold `callbackFlow` unregisters the `InstallStateUpdatedListener` in `awaitClose`; collection runs under `repeatOnLifecycle(STARTED)` so every resume re-queries Play fresh and `InstallStatus.DOWNLOADED` after backgrounding becomes the restart prompt immediately; banner hosted once in `AppNavigation` (5 states incl. quiet download progress + transient failure) | No lifecycle leaks (one listener max at a time); fresh checks resume-safe; single artifact `app-update:2.1.0` (latest release); VM fully unit-testable behind a fake repository | Play-installed users only — GitHub APK sideloads report `UPDATE_UNAVAILABLE` by design (revisit own-manifest check if needed); Play propagation delays after publishing; DI binds a `ui/`-package contract implemented in `data/` (documented DIP inversion); `AppUpdateResult`/`DbUpdateState` coexist — the former is app version via Play, the latter is the DB file release | 2026-10-19 |

| 30 | Unified Search + Surah chrome ported from QuranLexicon patterns (not code) | Lexicon search beats Words on findability (reference jump, multi-word, EN words, surahs, recents, explorer); Words wins on linguistic depth (masadir/derivatives); Lexicon reader is 604-page pager + image frames vs Words vertical flow; WordInfra debt: StringSet unordered, string-concat SQL, no digits Eastern, full-scan explorer, God SearchScreen 419 lines | keep Words tab search / copy Lexicon / merge | Merge: keep vertical `MushafFlowBlock` (D1); flat Card banner, no Bitmaps (D2); Cards + Juz headers + QuickJump (D3); 5 scopes ALL/AYAHS/WORDS/SURAHS/LEXICON with masadir/derivatives as LEXICON sub-tabs (D4); EN search words-only, no ayat schema change (D5); Eastern+Western digits + Longest-Prefix parser (D6) | Findability without architecture regression: `VerseReferenceParser` pure-testable, `SearchUseCase` owns normalization, 200ms debounce + fan-out, exact-ref gold banner, ordered MRU via `stringPreferencesKey` (never StringSet, cap 10), `@RawQuery+SimpleSQLiteQuery` with `bindArgs` (never concat), Top-50 roots single ordered query cached (never full scan), SearchScreen decomposed to 7 files <250 lines | QuickJump page→surah needs new `getSurahForPage` query; word search returns minimal WordToken (no location joins) so word click records recent only; Room SearchDao coexists with raw SQLite path until full Room cutover (AGENTS §8.1 debt tracked) | 2026-11-09 |

| 31 | Index screen redesigned to the flat quran.com list (no card-in-card) | SurahIndexScreen read as a card inside a card: `JuzGroupCard` (bordered Card + tinted header) wrapped `SurahItemCard` (bordered Card) rows; top bar area used `background` over `containerColor = background` (surface vs background mismatch); rows carried filled-circle + outline medallions, revelation badge chips and a mixed name convention (AR name under `surah_title_template` even in EN) | restyle cards / adopt quran.com flat rows / keep and only re-color | Flat quran.com rows win: full-bleed `SurahRow`/`JuzRow` (octagram khatam `OctagramNumberBadge` medallion, localized primary name — nameAr in AR / nameEn in EN, meta line = other name • revelation • ayah plurals, ghost bookmark `IconButton`, inset hairline `HorizontalDivider`), `JuzHeaderRow` re-signature to `juzId: Int` (was unused) with derived `SurahMetadata.juzRange` (pure, from JUZ_LIST+SURAHS — juz 30 end = mushaf end, next-startAyah==1 → previous surah end) rendered via `juz_range_label`; Scaffold/topBar/TabRow unified on `surface`; `SurahItemCard` deleted from StatCard.kt (index was its only consumer) | Kills the card-in-card look with zero per-row elevation; `number_plain` (`%1$d`, translatable=false) gives ICU Eastern digits in AR; locale-picked primary name mirrors quran.com's AR/EN apps; tags preserved (`surah_item_N`, `juz_item_N`, `juz_header_N`, `bookmark_surah_N`) | Interleaved juz groups remain single lazy items (whole band+rows per item); no per-surah page numbers (quran.com shows "Page N") — domain Surah has no page data, not invented | 2026-11-12 |

| 32 | Every search result is clickable — words/masadir/derivatives open their root detail | Word results in ALL/WORDS scopes only recorded a recent on click (silent no-op); masdar/derivative cards under LEXICON had no `onClick` at all; user rule: nothing in search may be a dead click | open per-word `WordAyat` (impossible for rootless words — the route is hard-coupled to `rootId` via `getRootWords`) / open the owning root's `RootDetail` / keep as-is | Root detail wins: `wordsSearchQuery` gains a root probe (filtered inner subselect → `LEFT JOIN roots` via word_morphology→word_ayah, correlated on the probe only, executes just for the page's ≤limit rows) mapped into the existing `WordToken.rootId/rootText` (cols 5/6, isNull-guarded); `searchMasadirPaged`/`searchDerivativesPaged` add `root_id` (col 6) → `MasdarModel`/`DerivativeModel` gain a defaulted `rootId: Int? = null`; RootDetail loaders fill it; Masdar/Derivative cards became M3 `Card(onClick)`; `SearchScreen` owns a shared `onRootOpened: (Int?) -> Unit` (navigate, else `search_item_no_root` snackbar) and `onWordSelected` shared by ALL+WORDS (recent recorded first); WORDS pagination completed — `SearchTab.WORDS` added (it previously fell into the ROOTS catch-all in the scroll-end mapper, so more words never loaded) | Navigation without domain churn; every click lands somewhere explicit; the probe is deferred past WHERE so it costs ≤limit subqueries instead of one per words row (21,295) | Rootless items get an explanatory snackbar instead of navigation; the masdar/derivative jump lands on the root, not scrolled to the exact word; lexicon search queries still inline `%…%` (pre-existing debt, Decision #30) | 2026-11-12 |

| 33 | RootDetail: static header, everything inside the AI tab; sheet puts الأصل الحسي first (open) over the collapsed summary | The reveal-only-at-top collapsing toolbar pushed the full-height AI summary above the tabs — duplicating the AI tab's content and dragging along heavy scroll machinery (`CollapsingHeaderState`, nested pre/post scroll, direct `scrollable`, `onPostFling` fling continuation, selection freeze); user asked: no collapsing toolbar, everything inside الملخص الذكي, المعنى الجامع as a closed card first, الأصل الحسي open under it, the rest closed instead of open, and all scroll leftovers removed; the morphology sheet should swap the summary's place with الأصل الحسي | keep collapsing header / static header + move the summary into the AI tab as closed cards / move the summary into the Meanings tab | Static header + AI-tab cards win: `RootDetailHeader` reduced to top bar + tabs (`CollapsingHeader.kt` + `CollapsingHeaderState.kt` deleted, `nestedScroll` + SideEffect + fling provider removed from the screen); `AiSummaryTab` = المعنى الجامع (collapsed; CitedBodyText + meta line + copy/share inside) → hissi (the only default-open card) → tatawwur/furuq/shabaka/tashrih closed; `AiSectionCard` gained an optional `bodyContent` slot for the custom summary body; `MorphologyBottomSheet` order = الأصل الحسي (open by default) → الملخص الذكي (collapsed, force-opened while loading so the spinner is visible) → remaining sections closed; AI tab badge counts the meaning card; unused `show_less` string removed | No scroll-state machinery to maintain; summary lives in exactly one place per surface; content order matches the user's reading priority | The summary is no longer visible at a glance before opening the AI tab (one tap to reveal); `rememberSaveable` open/closed states reset per root as before | 2026-11-12 |

| 34 | AI cards: per-card copy + copy-all bar + model line on every card; titles renamed (الملخص الذكي / المعنى الأصلي) | After #33 the only copy affordance was the header-era "copy AI summary" whose payload contains ALL sections — as separate cards users expect card-level copy, an all-cards copy, and the model/date line (already on the meaning card) on every card; user also renamed the two lead cards (المعنى الجامع → الملخص الذكي, الأصل الحسي → المعنى الأصلي) | one combined copy reused for every card / per-card payload + explicit copy-all bar / copy icon in the card header row | Per-card payloads win: `QuranCopyFormatter.formatAiSection(title, section)` renders one card standalone (`[title]` + plain-rendered body + refs, same stripping/citation pipeline as the combined copy); new `CopyAiSection(tag)` / `CopyAllAiSections` events handled by the Route via ShareHandler; `CopyAiSummary` re-scoped to card 1 only; a "نسخ الكل" TextButton (`copy_all_ai_sections`) sits at the top of the AI tab; every section card ends with the model/date line + copy button (`copy_ai_section_<tag>`); strings renamed globally (`ai_section_summary`, `ai_section_hissi` value, `guide_refs_hissi_title`) — sheet titles and copy-payload titles follow automatically; generic `copied_text` toast for section copies | Clipboard content matches exactly what the expanded card shows; rename propagates to tab, sheet, guide and copy payloads from one string | Card 1's copy button no longer copies everything (that moved to نسخ الكل); sheet cards still have no per-card copy buttons (scope = AI tab — follow-up if wanted) | 2026-11-12 |

| 35 | Sheet section cards end with the model/date line (parity with the AI tab) | The #34 model/date line landed only on the AI-tab cards; the morphology sheet's five section cards (المعنى الأصلي + التطور/الفروق/الشبكة/التشريح) still ended bare while the sheet's summary card already carried its stacked model/date chips | leave the sheet bare / restyle the chips into the line / add the line to section cards only | Line added to the five section cards: sheet computes one `formatAiMetaLine(aiModel, aiGeneratedAt)` (existing pure helper from `AiMetaFormatter`, same source as the tab) once and passes it into a new `SheetSectionBody` (CitedBodyText + guard-guarded meta line) via the `AiSectionCard.bodyContent` slot; the summary card keeps its pre-existing stacked chips | One line of parity everywhere it was missing, zero new formatting logic (reuses `formatAiMetaLine`, null when both fields blank), no design churn on the summary card | The sheet's summary card still shows chips (two boxed rows) rather than the tab's single line — unify on request; per-card copy buttons remain tab-only (see #34 follow-up) | 2026-11-12 |

| 36 | The AI model (`root_ai_summary.model`) became a searchable/sortable dimension of the roots lexicon | The corpus was summarized by several models (`muse-spark-1.3`, `stealth/space-bunny-alpha`, `Muse Spark 1.3 / methodology 2.1`) and the model was invisible outside the root detail; the owner asked to search roots by model, sort by it, and see it on every root | search by root text only / map models to friendly names / expose the raw model as a first-class dimension | Raw `model` value exposed as-is: `RootItem.aiModel`, searchable in the lexicon search field (case-insensitive), filter chips per model, a sort order, and a badge on `RootItemCard`; `searchRootsPaged` also matches `ra.model` so the independent search screen behaves the same; the roots projection was unified (`data/local/db/RootProjection.kt` + one `readRootItem` mapper) so the extra column cannot drift | The model is provenance metadata that changes with every corpus release — a static mapping would rot; one projection + one mapper removes the duplication that caused the drift; in-memory filtering over ≤1642 roots needs no new query | Model names are Latin codenames (no friendly label by design); the chip row adds a second row under the search field; `searchRootsPaged` now uses `SearchQueryBuilder.rootsSearchQuery` (LIKE escaping) — the root-text terms are unchanged, only the model term was added | 2026-11-13 |

| 37 | Book-faithful shared mushaf pages + capped line-stretch filling | Pages mode split a surah-straddling mushaf page into two stretched partial "pages" (one per surah screen) and left dead space at top/bottom; Juz Amma pages can hold three surahs and a short surah (Al-Falaq) has firstPage==lastPage with neighbours on both sides | keep per-surah partial pages / merge into true mushaf pages / switch to a global 604-page reader | True pages: `getAyatByPageRangeFull(first,last)` fetches all ayat of the surah's whole mushaf page range before emit, page groups are split into ordered per-surah segments, each starting surah gets its own banner + Basmalah (Tawbah: banner no Basmalah; Fatiha: Basmalah is ayah 1), one shared fitted font size measured over N segments + N measured banners, capped 25% line-stretch (floored + verified) fills the slot; neighbour words stay tappable with their own Ayah/surah while selection/bookmarks/rings/deep-links stay active-surah-only; immersive chrome padding collapses discretely (no per-frame refit) | Page matches the printed Mushaf; no architecture change to surah-scoped navigation; zero new deps | One extra range query per surah load; unpaged legacy data keeps old behavior; short pages cap stretch and keep a small bottom remainder (book-like) | 2026-11-17 |

| 38 | Word gestures: single tap = chrome, long press = floating word action toolbar | Single-tap word opening was the only path to morphology and competed with Obsidian-style chrome toggling; range selection depended on long-press; TalkBack had no word action at all | keep word tap / move morphology to double-tap / long-press toolbar | Single tap toggles immersive chrome (active-selection mode keeps ayah toggle); long press on a WORD highlights it and opens a 3-icon `Popup` (root/morphology, select full ayah, copy word) anchored via `PopupPositionProvider` combining anchor bounds + word rect with above/below flip and RTL/LTR clamp; dismissal consumes the outside tap without toggling chrome; Back priority sheet → popup → selection; foreign words keep root + copy but no selection; TalkBack gets per-word morphology custom actions while ayah selection/range actions stay active-surah-only; `SelectionState` untouched — "Select Full Ayah" routes through the existing `onEnterSelection` callback (RangeSelect when already selecting) | No new deps, pure placement math unit-tested, one interaction seam shared by pages + scroll modes | Range selection now takes an extra tap in selection mode (long press → toolbar → Select Full Ayah); TalkBack exposes many per-word custom actions on long ayah blocks; popup state is not saved across rotation | 2026-11-17 |

| 39 | Pages chrome is a pure overlay; long-press on ﴿n﴾ selects the ayah | Backward page flips auto-showed the top bar (unwanted in a book); reserving chrome space in Pages mode shrank the fitted page; ayah-end markers were inert even though they are the natural "select this verse" target | keep flip-driven chrome / manual-only chrome / gesture-only chrome | Pages mode never changes immersion on navigation (tap-only toggle) and keeps a fixed full-bleed 8dp slot — chrome floats above with `statusBarsPadding` + a soft scrim; vertical mode keeps scroll-direction chrome and frozen padding; `MushafHit` now distinguishes `Word` from `AyahMarker` via a pure `resolveHitKind` (marker containment wins, true whitespace misses), marker long-press enters selection directly with haptic (foreign markers no-op), marker single tap follows the normal tap rules | Book-like reading with stable font size; no refit on chrome toggle; direct verse selection from the number marker | Pages chrome overlays the first line while visible; range selection in Pages mode is tap-only | 2026-11-17 |

| 40 | Ornamental `chapter_hdr.png` replaces the flat surah banner card | Owner asked for the QuranLexicon chapter-header artwork as the header of every surah; §6/§10.4 previously removed bitmaps in favour of a flat Material card | keep flat card / draw ornament as vector path / use supplied PNG as a tinted decorative frame | Copied `chapter_hdr.png` to `drawable-nodpi` and render it with `ColorFilter.tint(primary)` (theme-safe); crop to measured ink bounds so the frame aligns with the 16dp text margin, place the surah name only in the measured blank centre (x 760..2653 of 3420), and keep revelation/ayah count + basmalah + juz on separate lines below; both reading modes and boundary-page neighbour banners share `SurahCardBanner`, so all surahs pick it up | Explicit product requirement outranks the "no bitmaps" default; one shared component keeps both modes identical; measured crop/centre constants keep text off the ornaments at every width | Adds one 94KB asset; tint flattens the artwork's grey shading to a single brand colour | 2026-11-17 |

| 41 | Immersive state travels on the SurahDetail route | Adjacent-surah switches created a new screen/VM whose local `isImmersive` defaulted to false, so the top bar popped back up mid-reading | keep local screen state / read previous entry's state / route argument | `SurahDetail.initialImmersive` (default false) is copied into `SurahDetailViewModel` from `SavedStateHandle`; external entries keep the default (bar visible), internal switches pass the current `uiState.isImmersive` through the navigation callback; all chrome writes go through `SetImmersive`, and no load/init effect resets the flag | No global state or back-stack reads; external and internal entries differ only by one route arg | Route gains one boolean; tests must supply it explicitly when checking the immersive default | 2026-11-17 |

| 42 | Pages mode paginates real mushaf pages 1..N with pair-keyed reader state | A surah-scoped pager forced 3 swipes to leave shared Juz Amma page 604 and recreated the screen at each surah boundary; bare `Int` ayah keys collided across surahs on the same page; `initialImmersive` was fragile | navigate per surah / unified page pager / global reader screen | VM resolves the entry page from the target ayah, preloads `entry±2` before emitting ready, caches up to 18 pages in an access-ordered LRU, and prefetches `current±2` in the background; `SurahPagesPager` mounts only when ready with `rememberPagerState(initialPage = entry-1, pageCount = totalPages)`; active surah/title/progress/last-read derive from the settled page; `AyahRef` + `AyahSelectionState` key selection/bookmarks/pulse/copy; all surahs on a page are fully interactive; vertical mode stays surah-scoped, mode flips re-anchor via `SetEntryPage` or one internal navigation; `initialImmersive` and mutable `immersiveState` use separate SavedStateHandle keys | No screen recreation while paging; no collision on shared pages; no first-frame placeholder flash; rotation keeps user chrome choice | One extra full page window per mode switch; copy selection groups by surah; cache bounded at 18 pages | 2026-11-17 |

| 43 | Rectangle-aware font refinement after the height binary search | Height-only fitting sometimes left a short centred last-line stub in Pages mode; widening word gaps was forbidden and vertical full-bleed fill had to stay | post-fit glyph scale / letter spacing tweak / bounded uniform font-size refinement | After Phase 1, call the real `computeLastLineJustification` predicate on measurements made with the identical text/style/RTL constraints; if `maxFitSp` already justifies, return immediately; otherwise scan 0.25sp steps downward capped at `min(2.5sp, 12%)` (segments with ≥4 lines), requiring the candidate to still fit vertically and leave slack within Phase 2's total stretch capacity, else keep `maxFitSp`. Pure `refineFontSizeForRectangle` helper is unit-tested | Measure and render share one rule; zero glyph/letter-spacing distortion; no loss of top-to-bottom fill | Up to ~10 extra layout measurements per fitted page; genuinely short surahs keep the centred fallback | 2026-11-18 |

| 44 | Stabilize pager page events and add per-page retry | A `LaunchedEffect(pagerState, onPageChanged)` keyed on a fresh lambda restarted `snapshotFlow` on every VM update, re-emitting the same page, cancelling the prefetch job and leaving the spinner up forever after a long fling | keep keyed effect / guard only cached state / stable callback + guards + retry | `rememberUpdatedState(onPageChanged)` with `LaunchedEffect(pagerState)`; VM ignores duplicate `PageChanged` when the visible page is cached OR already the active prefetch target; prefetch publishes the visible page first, then ±1/±2; Main-confined LRU publishes `toMap()` snapshots; `Result.Error`/empty adds the page to `failedPages` and the pager shows a Retry button (`RetryPage`) | Flings resolve the visible spinner first; no fetch cancellation loop; failures are explicit and recoverable | Up to one extra duplicate event per page; retry strings added in en/ar | 2026-11-18 |

| 45 | Pager readiness must not depend on the entry page staying cached | After ~18 swipes the LRU evicted `entryPage`; the screen's `pagesReady` gate then unmounted `HorizontalPager` and showed a permanent spinner because no pager remained to emit `PageChanged` | gate on current page / pin whole cache / one-shot readiness | `pagesReady` now checks only VM `isPagesReady` + valid `totalPages`/`entryPage` (VM sets it once after preload); the entry page is pinned in the LRU so it never vanishes from snapshots; regression test swipes 20+ pages past the window | No dead unmount; stable pager identity across long reading sessions | Pinned entry consumes one of the 18 cache slots | 2026-11-18 |

| 46 | Cut Pages-mode swipe stutter: durable fit cache + deterministic banner height | Every newly composed page re-ran an expensive Arabic fit (binary search + rectangle refinement + token measures) on the main thread, twice because banner `onSizeChanged` retriggered it, and again on revisits because the fit was page-local | background prewarm / durable geometry-only fit cache + memoized measures + prefilter + precompose | Screen-level bounded `MushafFitCache` stores only `MushafPageFit` results keyed by content ids + slot px + font key + fontScale (no colours, no layouts); `measureCache` lives strictly inside one fit; exact pure prefilter skips token re-measures; banner height computed once with a fontScale-safe `TextMeasurer`; `beyondViewportPageCount = 1`; header PNG downscaled 3420×360 → 1368×144; narrower remember keys | No glyph distortion or behaviour change; fit survives page disposal; no second fit per page | Background prewarm rejected (TextMeasurer thread-safety); downscaled art is proportionally identical | 2026-11-18 |

| 47 | Shared mushaf pages keep every surah fully interactive; retire `isActiveSurah` | `MushafPageSegment.isActiveSurah` (Decision #37) was computed and tested but never consumed; `SurahPagesPager` passed `activeSurahId = null`, matching Decision #42's "all surahs on a page are fully interactive". Two decisions described one field differently | thread active id and gate gestures / delete unused field and keep #42 / leave contradiction | Delete the field, the parameter and its three tests; `splitPageIntoSegments(pageAyat)` now only segments by surah. Decision #37 is superseded for Pages mode by #42 | No behaviour change; one less misleading state flag; selection/bookmarks/last-read still derive from the settled page's active surah | The field can no longer be used later to restrict neighbours without a new ADR | 2026-11-18 |
| 48 | Keep the DB-missing preview; errors are explicit per screen | AGENTS §8.5 says only the download screen shows when the DB is absent, but the app offers a preview button and Home shows a banner with navigation (Phase 0/P1-5 audit) | gate all routes on readiness / keep preview and make failures explicit | Keep the preview. Reader shows `UiState.error` with Retry instead of a false "DB missing"; setup shows manifest errors with Retry; other screens already map repository failures to `Result.Error` | Users can still explore the shell before downloading; failures are no longer silently replaced with empty lists | The "only download screen" sentence in §8.5 is now a documented exception, not a live rule | 2026-11-18 |

| 49 | HomeScreen keeps callback-only navigation (documented §10.1 exception) | HomeScreen has state but no `HomeEvent`; it takes callbacks for navigation and two theme toggles already owned by dedicated Settings/DbUpdate VMs (P2-5 audit) | add pass-through HomeEvent / document exception | Document the exception: Home's callbacks are pure delegation to `SettingsViewModel.onEvent`, `DbUpdateViewModel` and the NavController. Adding a pass-through event layer would create trivial use cases forbidden by §9 | No extra indirection; AGENTS §10.1 deviation is explicit | If Home ever owns real business state (not just delegation), add a Contract Event in that change | 2026-11-18 |
| 50 | Retire Decision #34's separate copy-all AI-bar requirement | Phase 3 replaced the old combined "copy AI summary" action with per-card `CopyAiSection` payloads; `copy_all_ai_sections` was never present in the code, so adding a second bar now would duplicate the card-level copy model | implement the bar / retire the requirement in the Decision Log | Retire: the AI tab already offers one copy button per visible card, and `RootCopyFormatter.formatAiSection` keeps each payload identical to its card | No new event/string/bar; Decision Log now matches shipped UI | Users must copy cards individually (no one-tap all-sections clipboard payload) | 2026-11-21 |
| 51 | AI meta line appears once above the cards (not per card) | Model/date was repeated at the bottom of every AI card in RootDetail's AI tab and the morphology sheet (#34/#35), adding noise to every section | keep per-card meta / move it to the top of each surface / drop it entirely | One `labelSmall` meta line before the first AI card in `AiSummaryTab`, and inside the sheet's root card (the one with the open-root button), above the AI sections; per-card footers keep only the copy button; `hasAiMeta`/`formatAiMetaLine` inputs unchanged | Less repetition; provenance sits with the root identity in the sheet and stays visible before reading; copy payloads unchanged | Decisions #34/#35 are superseded for placement only (copy-all stays retired by #50) | 2026-11-22 |
| 52 | Reader word gestures: popup removed, direct root card, tap/long-press swap option | The 3-icon long-press toolbar (Decision #38) added a step before the root card; users asked for a preference to swap the tap (chrome) and long press (word action), a direct root card, and to keep ayah-number long-press selection always | keep toolbar / direct card + swap option / navigate straight to RootDetail | Toolbar, `WordActionTarget`, `CopyWord` and the focus wash deleted; `swapWordGestures` preference (DataStore `swap_word_gestures`, default false) surfaces in the reader settings sheet as two radio options with full explanations; `readerGestureAction` (pure, unit-tested) maps presses; marker long press always enters selection, swapped tap on the marker keeps chrome, selection mode ignores the swap; `WordInteractionCallbacks` is now `onOpenWord` + `onToggleChrome` | One interaction model shared by both reading modes; the sheet explains every option so the swap is self-documenting; no new dependency | Copy-word and the popup's "select full ayah" disappear (selection remains on marker long press; range select via word long press while selecting); swapped tap opens the sheet on finger-up | 2026-12-05 |
| 53 | DB v6 drops `summary_ar`, `tashrih`, `shabaka` (+ refs) from `root_ai_summary`; old-app DB downloads gated by `minAppVersionCode` | The corpus moved to three active AI sections (hissi/tatawwur/furuq); the three legacy columns and their refs are removed from the database, so the app must stop reading them and old app builds must not install a corpus they cannot read | keep the columns as a silent archive / remove reads only / remove entity columns + DB release + version gate | Entity and the root-detail query lose the six columns; `RootDetail.aiSummary` deleted; the report dialog now targets the first non-blank AI section (`firstVisibleTag`); the guide archive section/strings removed; `BuildInfo.appVersionCode` + `requiresNewerApp` block incompatible DB downloads in `checkForUpdate` and the setup screen (`APP_UPDATE_REQUIRED`); no Room migration added because the read-only corpus is opened by raw SQLite and the Room layer is never initialized (see Decision #52 scope) | One schema for app and corpus; installed devices keep the old file until the existing DB-update banner downloads v6, and no data is wiped (bookmarks/last-read live in DataStore) | Old app builds cannot download v6 (they keep v5); `minAppVersionCode` must be set in the DB manifest at release; Room's entity and the shipped DB are compile-time only, so any future Room cutover must re-align schema/version | 2026-12-05 |
| 54 | DB download moved to an app-scoped session + `dataSync` foreground service | The 118 MB download was collected in `DatabaseSetupViewModel.viewModelScope`, so leaving the screen cancelled it; users also had no result when backgrounded | keep ViewModel collection / app-scope session only / session + FGS | `DatabaseInstallSessionImpl` owns the job under `@ApplicationScope` (`SupervisorJob` + IO), resolves the manifest and the app-version gate, writes the installed version, and exposes one `StateFlow<DatabaseInstallState>`. `DatabaseDownloadService` (`@AndroidEntryPoint`, type `dataSync`) mirrors that state into an ongoing progress notification and a separate auto-cancel result notification on Completed/Error (Cancelled removes the progress one only), then `stopForeground`/`stopSelf`; `onTimeout` stops safely; FGS refusal falls back in-process. OkHttp gains `callTimeout`/`writeTimeout` and cancellation (`call.cancel()`), with `ensureActive()` in copy loops | One state source for Setup, Settings, Home and the notification; downloads survive screen exit/background/task removal while the process lives | No resume after process death/force-stop (WorkManager still out of scope); Play policy requires the download stay user-initiated; notification hidden if `POST_NOTIFICATIONS` is denied | 2026-12-07 |
| 55 | `QuranDbConnection` is the single owner of the raw DB handle | `QuranRepositoryImpl` closed its own handle under `synchronized` while other threads queried it, and install closed only the unused Room instance — replacement could throw "connection pool has been closed" | keep mtime/length reopen / serialize every query / shared-lock connection owner | A singleton with `ReentrantReadWriteLock`: queries run under the read lock for their whole duration, `replaceFrom`/delete take the write lock, close the handle, clean sidecars/temps and install; handles reopen lazily. `dbReadiness` (`isReady`, `initialized`, `generation`) is the only readiness source; `isDatabaseReady()` is suspend and IO-safe; construction does no disk I/O; delete clears stored versions. Reader clears caches on `isReady=false` and reloads on generation change | No close-under-query race; readers recover in the same session; deletion mid-read shows the explicit missing state; no main-thread file stats | All 27 query sites now hold the lock, so replacement waits for in-flight queries (short, but not free); Room remains schema-only debt | 2026-12-07 |
| 56 | Settings is a full screen; Setup stays as first-run and both share components | The settings dialog could not host DB control cleanly, and reading prefs lived only in the reader sheet | keep dialog / sub-screens / one scrolling screen with cards | `SettingsScreen` (LazyColumn of `SettingsSection` cards: appearance, reading, language, database) replaces the dialog; `DatabaseStatusSection` is shared with `DatabaseSetupScreen`, and reading controls (`PillTransparencyControl`, `ReadingModeControl`, `WordGestureControl`, `QuranFontPicker`) are shared with `FontSizeSheet`. Home keeps a single settings entry (quick theme toggles removed). Manual import sets version code 0 (unknown) and cancellation is explicit in the contract | No duplicated preference rows or DB cards; every control has one implementation; import no longer lies about a version | Reader sheet still owns reader-local preview; Settings adds one more host for `DatabaseSetupViewModel` (stateless, session-backed) | 2026-12-07 |
| 57 | System bar icons follow the app theme; locale change keeps navigation | `enableEdgeToEdge()`'s default auto style reads the system night mode, so a dark app on a light device kept dark icons; `key(settings.language)` rebuilt `AppNavigation` and threw the user back to Home | tint icons manually per screen / explicit `SystemBarStyle` / `isAppearanceLight*` from app theme | `applySystemBarAppearance(window, isDark)` (WindowInsetsControllerCompat) is the only writer of `isAppearanceLightStatusBars/NavigationBars`, applied via `SystemBarsAppearanceEffect` in `MainActivity`; reader hide/show never touches appearance. The `key(language)` wrapper is removed; AppCompat recreation restores the NavController back stack (Settings stays open) | Correct icons for app theme overrides; immersive mode keeps them; language changes no longer reset navigation | A missed recreation path (e.g. process death) still starts at Home by design; no automated nav-restore test (manual check) | 2026-12-07 |

| 58 | Play edge-to-edge warnings: keep `enableEdgeToEdge()`, expose it to the static scan, fix the real insets | Release 10 (0.8.2) flagged "Edge-to-edge may not display for all users" + "deprecated APIs" while the app has called `enableEdgeToEdge()` since the first commit; R8 inlined the call and erased its symbol, and AndroidX's own pre-35 compat code references deprecated window APIs | drop the helper and hand-roll edge-to-edge / keep helper + R8 keep rule / do nothing | Keep the helper; add `-keep class androidx.activity.EdgeToEdge`; remove the app's API<26 `navigationBarColor` write; consume `WindowInsets.navigationBars` on Bookmarks/Setup/RootDetail; treat the AndroidX-internal deprecated-API warning as a documented Play false positive | Runtime keeps the recommended behavior; the opt-in becomes visible to Play's static DEX scan; real bottom-inset gaps fixed without touching the immersive reader | The keep rule is an empirical lever on an undocumented scanner (revert if ineffective); the deprecated-API warning may persist from AndroidX; API 24–25 nav bar now uses the helper's dark scrim instead of opaque black | 2026-12-11 |
| 59 | Declare the `dataSync` FGS in Play Console instead of rewriting the download | Release 10 blocked by "You must let us know whether your app uses any Foreground Service permissions"; the 118 MB DB download runs in `DatabaseDownloadService` (`dataSync`) under Decision #54 | keep FGS + declare/video / migrate to `DownloadManager` / user-initiated data-transfer job (API 34+ with fallback) | Keep `dataSync`; complete App content → Foreground Service Permissions with use case "Network transfer: Upload or download" + a video showing the user-initiated download; `DownloadManager` migration deferred | Zero code change; `dataSync` is explicitly allowed for user-initiated downloads; the declaration is app-level (one-time) | Video/declaration review is manual; download still has no resume after process death (pre-existing) | 2026-12-11 |

Add future significant choices here in the same format (Decision/Context/Options/Chosen/Reason/Trade-offs/Date) and never change rules silently.

---

## 21) Definition of Done

A task is complete only when these checklists pass (Base §36):

**Code**
- [ ] Matches requirements and `AGENTS.md` architecture; no unnecessary abstractions; no unrelated files changed.

**Errors & State**
- [ ] Loading / Success / Empty / Error handled explicitly; retry where appropriate; no hidden `emptyList()` fallback.

**Security**
- [ ] No secrets committed; no sensitive data logged; permissions justified; auth/session (N/A) remains correct; `dataExtractionRules` excludes DB.

**UI**
- [ ] Arabic RTL verified; localization via resources (no hardcoded user strings); accessibility (semantics, 48dp targets, contrast); font scaling respected.

**Testing**
- [ ] Relevant tests added (success/error/empty + boundary) and actually run; important journeys covered.

**Quality**
- [ ] Build succeeds; `ktlintCheck`/`detekt`/`lintDebug` pass; no dead code or unused dependencies; diff reviewed; no secrets added; architecture boundaries intact.

---

## 22) Refactor Roadmap

The current codebase does not yet comply with several points above. **Do not treat the current code as the reference** — this document is the correct one.

Full phased tasks, affected files, and timeline are documented in:

**`docs/REFACTOR_PLAN.md`**

> Any Agent starting a task must open `REFACTOR_PLAN.md`, pick a Phase, and execute its tasks in order. Do not jump between Phases.
> Discovery Summary for the initial generation is archived at the end of `docs/REFACTOR_PLAN.md`.

---

## 23) Quick Commands

```bash
# Quality checks
./gradlew ktlintCheck detekt lintDebug

# Tests
./gradlew testDebugUnitTest
./gradlew connectedDebugAndroidTest

# Screenshots
./gradlew recordRoborazziDebug
./gradlew compareRoborazziDebug

# Build
./gradlew assembleDebug
```

---

<p align="center"><sub>Crafted with care for the Book of Allah — clean standard, clean code. Base: AGENTS.base.md</sub></p>
