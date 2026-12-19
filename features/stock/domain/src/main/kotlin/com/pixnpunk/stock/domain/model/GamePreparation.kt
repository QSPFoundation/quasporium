package com.pixnpunk.stock.domain.model

sealed interface GamePreparation {
    data object Queued : GamePreparation
    data class Scanning(val filesFound: Int) : GamePreparation
}
