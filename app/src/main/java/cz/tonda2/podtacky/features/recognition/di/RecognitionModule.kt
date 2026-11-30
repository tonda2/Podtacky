package cz.tonda2.podtacky.features.recognition.di

import cz.tonda2.podtacky.features.recognition.data.BenchmarkDataset
import cz.tonda2.podtacky.features.recognition.data.BenchmarkRunner
import cz.tonda2.podtacky.features.recognition.data.FeatureDatabase
import cz.tonda2.podtacky.features.recognition.data.FeatureExtractor
import cz.tonda2.podtacky.features.recognition.data.FeatureIndexer
import cz.tonda2.podtacky.features.recognition.data.PhotoSearchEngine
import cz.tonda2.podtacky.features.recognition.data.SearchSettings
import cz.tonda2.podtacky.features.recognition.presentation.benchmark.BenchmarkViewModel
import cz.tonda2.podtacky.features.recognition.presentation.debug.FeatureDebugViewModel
import cz.tonda2.podtacky.features.recognition.presentation.search.PhotoSearchViewModel
import cz.tonda2.podtacky.features.recognition.presentation.settings.SearchSettingsViewModel
import cz.tonda2.podtacky.features.recognition.presentation.stats.FeatureStatsViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.viewmodel.dsl.viewModelOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

val recognitionModule = module {
    single { FeatureDatabase.newInstance(androidContext()) }
    single { get<FeatureDatabase>().featureDao() }
    singleOf(::FeatureExtractor)
    singleOf(::FeatureIndexer)
    singleOf(::PhotoSearchEngine)
    singleOf(::BenchmarkDataset)
    singleOf(::BenchmarkRunner)
    singleOf(::SearchSettings)

    viewModelOf(::FeatureDebugViewModel)
    viewModelOf(::FeatureStatsViewModel)
    viewModelOf(::PhotoSearchViewModel)
    viewModelOf(::BenchmarkViewModel)
    viewModelOf(::SearchSettingsViewModel)
}
