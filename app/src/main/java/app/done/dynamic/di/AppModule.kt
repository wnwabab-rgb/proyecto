package app.done.dynamic.di

import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import app.done.dynamic.core.content.SearchReader
import app.done.dynamic.core.home.HomeFeedReader
import app.done.dynamic.core.live.GuideReader
import app.done.dynamic.core.live.LiveEpgReader
import app.done.dynamic.features.categorylock.CategoryLockViewModel
import app.done.dynamic.features.epg.EpgViewModel
import app.done.dynamic.features.home.HomeViewModel
import app.done.dynamic.features.live.LiveViewModel
import app.done.dynamic.features.more.MoreCountsViewModel
import app.done.dynamic.features.movies.MovieViewModel
import app.done.dynamic.features.profiles.ProfileGateSessionViewModel
import app.done.dynamic.features.profiles.ProfilesViewModel
import app.done.dynamic.features.search.SearchViewModel
import app.done.dynamic.features.series.SeriesViewModel
import app.done.dynamic.features.settings.LanguageSettingsViewModel
import app.done.dynamic.features.settings.SettingsViewModel
import app.done.dynamic.features.settings.lock.SettingsPinViewModel
import app.done.dynamic.features.shell.RailCountsViewModel
import app.done.dynamic.features.shell.ShellViewModel

val appModule = module {
    viewModelOf(::ShellViewModel)
    singleOf(::LiveEpgReader)
    singleOf(::GuideReader)
    singleOf(::SearchReader)
    singleOf(::HomeFeedReader)
    single<kotlinx.coroutines.CoroutineScope> {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)
    }
    viewModelOf(::HomeViewModel)
    viewModelOf(::LiveViewModel)
    viewModelOf(::MovieViewModel)
    viewModelOf(::SeriesViewModel)
    viewModelOf(::SearchViewModel)
    viewModelOf(::ProfilesViewModel)
    viewModelOf(::ProfileGateSessionViewModel)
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
            catalogSyncScheduler = get(),
            okHttpClient = get(),
            xtreamClient = get(),
            sourceTester = get(),
            vodEngineStore = get(),
            forceMpvStore = get(),
            playbackPrefs = get(),
            connectionLimits = get(),
            player = get(),
            livePreview = get(),
            sourceEditor = get(),
        )
    }
    viewModelOf(::LanguageSettingsViewModel)
    viewModelOf(::EpgViewModel)
    viewModelOf(::SettingsPinViewModel)
    viewModelOf(::MoreCountsViewModel)
    viewModelOf(::RailCountsViewModel)
    viewModelOf(::CategoryLockViewModel)
    single { app.done.dynamic.features.settings.lock.MenuChangeGate(get()) }
}
