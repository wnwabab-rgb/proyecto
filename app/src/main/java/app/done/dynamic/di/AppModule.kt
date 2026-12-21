package app.done.dynamic.di

import app.done.dynamic.features.pip.PictureInPicture
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import app.done.dynamic.features.more.MoreCountsViewModel
import app.done.dynamic.features.shell.RailCountsViewModel
import org.koin.dsl.module
import app.done.dynamic.features.categorylock.CategoryLockViewModel
import app.done.dynamic.features.customize.CustomizeItemsViewModel
import app.done.dynamic.features.customize.CustomizeViewModel
import app.done.dynamic.features.settings.lock.SettingsPinViewModel
import app.done.dynamic.features.epg.EpgViewModel
import app.done.dynamic.core.content.SearchReader
import app.done.dynamic.core.home.HomeFeedReader
import app.done.dynamic.core.live.GuideReader
import app.done.dynamic.core.live.LiveEpgReader
import app.done.dynamic.features.home.HomeViewModel
import app.done.dynamic.features.live.LiveViewModel
import app.done.dynamic.features.movies.MovieViewModel
import app.done.dynamic.features.profiles.ProfileGateSessionViewModel
import app.done.dynamic.features.profiles.ProfilesViewModel
import app.done.dynamic.features.search.SearchViewModel
import app.done.dynamic.features.series.SeriesViewModel
import app.done.dynamic.features.settings.LocalAutoSyncViewModel
import app.done.dynamic.features.settings.LocalSyncViewModel
import app.done.dynamic.features.settings.BackupViewModel
import app.done.dynamic.features.settings.ChannelNameCleanupViewModel
import app.done.dynamic.features.settings.DeleteSubtitlesViewModel
import app.done.dynamic.features.settings.EpgSourcesViewModel
import app.done.dynamic.features.settings.HomeSettingsViewModel
import app.done.dynamic.features.settings.LanguageSettingsViewModel
import app.done.dynamic.features.settings.OpenSubtitlesViewModel
import app.done.dynamic.features.settings.PlayerButtonsSettingsViewModel
import app.done.dynamic.features.settings.SettingsViewModel
import app.done.dynamic.features.setup.DisplaySizeViewModel
import app.done.dynamic.features.setup.SetupViewModel
import app.done.dynamic.features.shell.ShellViewModel
import app.done.dynamic.features.subtitles.FolderSubtitleViewModel
import app.done.dynamic.features.subtitles.SubtitleSearchViewModel

/**
 * Root Koin module. Each feature will contribute its own bindings as the app grows;
 * for now this wires settings persistence and the shell view model.
 *
 * ViewModels are bound with `viewModelOf(::X)` constructor references, never positional `get()`
 * lists: with 15-23 parameters, a positional list only has to *count* right, so inserting or
 * reordering two same-typed parameters would silently swap two dependencies at runtime with no
 * compile error and no Koin error. A constructor reference binds by the declared constructor, so
 * reordering is safe and a missing binding fails immediately, naming the type.
 */
val appModule = module {
    viewModelOf(::ShellViewModel)
    // Home's rails are core's, shared with the phone app; the view model only decorates them.
    // LiveEpgReader is registered because GuideReader now needs one: a guide row whose stored data
    // has run out falls back to the provider's short-EPG, which is this reader's to fetch. One
    // instance, so the grid, the Live rows and the preview pane share its cache instead of each
    // asking the provider the same question.
    singleOf(::LiveEpgReader)
    singleOf(::GuideReader)
    singleOf(::SearchReader)
    singleOf(::HomeFeedReader)
    // Sports Hub: which match the playing channel came from. Lazy; nothing runs until it is asked.
    // Picture-in-picture when leaving the app: one instance shared by the activity and the shell.
    singleOf(::PictureInPicture)
    // Process-long scope for work that must outlive the screen that started it (a first-run restore).
    single<kotlinx.coroutines.CoroutineScope> {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)
    }
    viewModelOf(::HomeViewModel)
    viewModelOf(::SetupViewModel)
    viewModelOf(::DisplaySizeViewModel)
    // Takes a Context first; Koin resolves it from androidContext().
    //
    // Spelled out rather than `viewModelOf(::LiveViewModel)`: that reflective helper is generated for
    // up to 22 constructor parameters and this class now has 25. The failure is a "none of the
    // following candidates is applicable" at the call above, which says nothing about arity — hence
    // this note. Every argument is resolved by type, so the order here does not matter.
    viewModel {
        LiveViewModel(
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
        )
    }
    viewModelOf(::MovieViewModel)
    viewModelOf(::PlayerButtonsSettingsViewModel)
    // 23 constructor parameters — one past the highest arity Koin's `*Of` DSL generates; named
    // arguments for the same reason as the binding below.
    viewModel {
        SeriesViewModel(
            seriesDao = get(), catalogPriority = get(), categoryDao = get(), favoriteDao = get(),
            historyDao = get(), userDataWriter = get(), progressDao = get(), profileDao = get(),
            sourceDao = get(), seriesRepository = get(), settings = get(), customize = get(),
            player = get(), downloadManager = get(), launcherIntegrationRepository = get(),
            contentOrderDao = get(), customCategoryDao = get(), seriesSortOrderDao = get(),
            metadata = get(), externalPlayerLauncher = get(), streamUrlResolver = get(),
            subtitleController = get(), skip = get(),
        )
    }
    viewModelOf(::SearchViewModel)
    viewModelOf(::ProfilesViewModel)
    // Activity-scoped session state for the profile gate (configuration-only retention, no saved
    // state — see ProfileGateSessionViewModel).
    viewModelOf(::ProfileGateSessionViewModel)
    // 24 constructor parameters — past the highest arity Koin's `*Of` DSL generates, so this one
    // binding stays explicit. Named arguments give it the same guarantee viewModelOf gives the rest:
    // reordering the constructor is safe, and adding a parameter is a compile error here, not a
    // silently mis-wired dependency at runtime.
    viewModel {
        SettingsViewModel(
            profileDao = get(),
            sourceDao = get(),
            sourceRepository = get(),
            settings = get(),
            importFinalizer = get(),
            channelDao = get(),
            categoryDao = get(),
            customizationStore = get(),
            navVisibility = get(),
            userDataWriter = get(),
            epgRepository = get(),
            epgSourceStore = get(),
            launcherIntegrationRepository = get(),
            catalogSyncScheduler = get(),
            okHttpClient = get(),
            metadataProvider = get(),
            metadataRepository = get(),
            metadataBudget = get(),
            stalkerAuth = get(),
            stalkerClient = get(),
            xtreamClient = get(),
            sourceTester = get(),
            companion = get(),
            vodEngineStore = get(),
            forceMpvStore = get(),
            playbackPrefs = get(),
            connectionLimits = get(),
            player = get(),
            livePreview = get(),
            enginePool = get(),
            importer = get(),
            sourceEditor = get(),
            theIntroDb = get(),
        )
    }
    viewModelOf(::LocalSyncViewModel)
    viewModelOf(::LocalAutoSyncViewModel)
    viewModelOf(::HomeSettingsViewModel)
    viewModelOf(::LanguageSettingsViewModel)
    viewModelOf(::OpenSubtitlesViewModel)
    viewModelOf(::DeleteSubtitlesViewModel)
    viewModelOf(::SubtitleSearchViewModel)
    viewModelOf(::FolderSubtitleViewModel)
    // 22 constructor parameters — spelled out like LiveViewModel, at the edge of what viewModelOf generates.
    viewModel {
        EpgViewModel(
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
        )
    }
    viewModelOf(::CustomizeViewModel)
    viewModelOf(::SettingsPinViewModel)
    viewModelOf(::CustomizeItemsViewModel)
    viewModelOf(::BackupViewModel)
    viewModelOf(::EpgSourcesViewModel)
    viewModelOf(::ChannelNameCleanupViewModel)
    // The counts the More rows and the Favourites / History tabs carry.
    viewModelOf(::MoreCountsViewModel)
    // The counts beside the sections in the open Stage rail.
    viewModelOf(::RailCountsViewModel)
    viewModelOf(::CategoryLockViewModel)
    single { app.done.dynamic.features.settings.lock.MenuChangeGate(get()) }
}
