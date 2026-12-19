package com.pixnpunk.stock.domain.usecase

import com.pixnpunk.stock.domain.repository.PreparationRepository

class ObservePreparingGamesUseCase(
    private val repository: PreparationRepository
) {
    fun execute() = repository.observePreparingGames()
}
