package com.pixnpunk.quasporium.di

import com.pixnpunk.stock.domain.usecase.CancelInstallUseCase
import com.pixnpunk.stock.domain.usecase.DeleteLocalGameEntriesUseCase
import com.pixnpunk.stock.domain.usecase.DownloadGameArchUseCase
import com.pixnpunk.stock.domain.usecase.FillAndInsertEntryUseCase
import com.pixnpunk.stock.domain.usecase.GetAuthorSuggestionUseCase
import com.pixnpunk.stock.domain.usecase.GetLocalGameEntriesUseCase
import com.pixnpunk.stock.domain.usecase.GetRemoteGameEntriesExcludingLocalUseCase
import com.pixnpunk.stock.domain.usecase.GetTranslatorSuggestionUseCase
import com.pixnpunk.stock.domain.usecase.MigrateIfNeededUseCase
import com.pixnpunk.stock.domain.usecase.ObserveEntryByIdUseCase
import com.pixnpunk.stock.domain.usecase.ObserveInstallStateUseCase
import com.pixnpunk.stock.domain.usecase.ObservePreparingGamesUseCase
import com.pixnpunk.stock.domain.usecase.RemoveAbandonedInstallsUseCase
import com.pixnpunk.stock.domain.usecase.SyncDictionariesUseCase
import com.pixnpunk.stock.domain.usecase.UpsertEntryUseCase
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.module

val stockDomainModule = module {
    factoryOf(::FillAndInsertEntryUseCase)
    factoryOf(::DeleteLocalGameEntriesUseCase)
    factoryOf(::DownloadGameArchUseCase)
    factoryOf(::ObserveEntryByIdUseCase)
    factoryOf(::UpsertEntryUseCase)
    factoryOf(::SyncDictionariesUseCase)
    factoryOf(::RemoveAbandonedInstallsUseCase)
    factoryOf(::ObserveInstallStateUseCase)
    factoryOf(::ObservePreparingGamesUseCase)
    factoryOf(::CancelInstallUseCase)
    factoryOf(::GetLocalGameEntriesUseCase)
    factoryOf(::GetRemoteGameEntriesExcludingLocalUseCase)
    factoryOf(::GetAuthorSuggestionUseCase)
    factoryOf(::GetTranslatorSuggestionUseCase)
    factoryOf(::MigrateIfNeededUseCase)
}
