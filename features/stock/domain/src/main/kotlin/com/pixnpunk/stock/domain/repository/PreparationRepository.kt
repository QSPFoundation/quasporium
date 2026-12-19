package com.pixnpunk.stock.domain.repository

import com.pixnpunk.stock.domain.model.GamePreparation
import kotlinx.coroutines.flow.Flow

interface PreparationRepository {
    fun observePreparingGames(): Flow<Map<String, GamePreparation>>
}
