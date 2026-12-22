package com.pricelens.domain.model

sealed interface OcrResult {
    data class Success(
        val parsed: ParsedPriceTag,
        val unitPrice: UnitPrice,
    ) : OcrResult

    /**
     * Распознаны не все поля, но есть что показать пользователю: цена, вес или название.
     * Сырой текст сохраняется отдельно, чтобы диалог никогда не выглядел пустым.
     */
    data class Partial(
        val parsed: ParsedPriceTag,
        val rawText: String,
    ) : OcrResult

    data object EmptyText : OcrResult

    data class Unparseable(val rawText: String) : OcrResult

    data object CameraError : OcrResult

    data object OcrEngineError : OcrResult

    data object PermissionDenied : OcrResult
}
