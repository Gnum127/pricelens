package com.pricelens.domain.parser

import com.pricelens.domain.model.ParsedPriceTag
import com.pricelens.domain.model.UnitPrice
import com.pricelens.domain.model.WeightUnit
import java.math.BigDecimal

class PriceTagParser {
    fun parse(rawText: String): ParsedPriceTag? {
        val normalized = normalize(rawText) ?: return null

        val explicitMatch = explicitUnitPriceRegex.find(normalized)
        val explicitUnitPrice = explicitMatch?.let { match ->
            val value = match.groupValues[2].toBigDecimalOrNull() ?: return null
            if (value <= BigDecimal.ZERO) return null
            value
        }
        val explicitUnit = explicitMatch?.let { match ->
            when (match.groupValues[1].lowercase()) {
                "кг", "kg" -> UnitPrice.Unit.KILOGRAM
                else -> UnitPrice.Unit.LITER
            }
        }

        // Вторая цена ценника помечена «по карте» до или после числа. Её нельзя смешивать
        // с обычной ценой и с ценой за единицу («цена за 1 кг»).
        val cardMatch = cardPriceAfterRegex.find(normalized)
            ?: cardPriceBeforeRegex.find(normalized)
        val priceByCard = cardMatch?.groups["value"]?.value
            ?.toBigDecimalOrNull()
            ?.takeIf { it > BigDecimal.ZERO }

        val searchable = maskUnitPricePhrases(
            normalized,
            listOfNotNull(explicitMatch?.range, cardMatch?.range),
        )
        val amountInfo = when (val scan = scanAmount(searchable)) {
            AmountScan.Missing -> {
                val price = explicitUnitPrice ?: return null
                return ParsedPriceTag(
                    name = explicitMatch?.let {
                        extractName(rawText.substring(0, it.range.first), rawText.substring(it.range.first))
                    },
                    explicitUnitPrice = price,
                    explicitUnitPriceUnit = explicitUnit ?: return null,
                    priceByCard = priceByCard,
                    sourceText = rawText,
                )
            }
            // «0-240 г» — не отсутствие веса: нельзя подменять его принудительным 1 кг из цены за кг.
            AmountScan.Invalid -> return null
            is AmountScan.Found -> scan.info
        }

        val price = findPrice(searchable.removeRange(amountInfo.range)) ?: return null
        if (price <= BigDecimal.ZERO) return null

        val name = extractName(
            rawText.substring(0, amountInfo.range.first),
            rawText.substring(amountInfo.range.first),
        ) ?: explicitMatch?.let {
            extractName(rawText.substring(0, it.range.first), rawText.substring(it.range.first))
        }

        return ParsedPriceTag(
            name = name,
            packageAmount = amountInfo.amount,
            packageAmountLabel = amountInfo.label,
            packageUnit = amountInfo.unit,
            price = price,
            priceByCard = priceByCard,
            explicitUnitPrice = explicitUnitPrice,
            explicitUnitPriceUnit = explicitUnit,
            sourceText = rawText,
        )
    }

    /**
     * Возвращает всё, что удалось прочитать, даже если цены за единицу не получилось посчитать.
     * Порядок полей в приоритете этапа 15: цена → вес/объём → название; последнее может быть
     * «кракозябрами» — его всё равно показывают в диалоге вместе с сырым текстом.
     */
    fun parsePartial(rawText: String): ParsedPriceTag? {
        val normalized = normalize(rawText) ?: return null

        val explicitMatch = explicitUnitPriceRegex.find(normalized)
        val explicitUnitPrice = explicitMatch?.let { match ->
            match.groupValues[2].toBigDecimalOrNull()?.takeIf { it > BigDecimal.ZERO }
        }
        val explicitUnit = explicitMatch?.let { match ->
            when (match.groupValues[1].lowercase()) {
                "кг", "kg" -> UnitPrice.Unit.KILOGRAM
                else -> UnitPrice.Unit.LITER
            }
        }
        val cardMatch = cardPriceAfterRegex.find(normalized)
            ?: cardPriceBeforeRegex.find(normalized)
        val priceByCard = cardMatch?.groups["value"]?.value
            ?.toBigDecimalOrNull()
            ?.takeIf { it > BigDecimal.ZERO }

        val searchable = maskUnitPricePhrases(
            normalized,
            listOfNotNull(explicitMatch?.range, cardMatch?.range),
        )
        val amountInfo = (scanAmount(searchable) as? AmountScan.Found)?.info
        val priceText = amountInfo?.let { searchable.removeRange(it.range) } ?: searchable
        // Голое число может быть кодом/датой даже при найденном весе: без валюты цену не берём.
        val price = findPrice(priceText, requireCurrency = true)
            ?.takeIf { it > BigDecimal.ZERO }

        // Когда цены/веса нет, весь текст — это имя (пусть даже «кракозябры»). Префикс до
        // первого числа в таком случае пуст и имя теряется.
        val nameStart = amountInfo?.range?.first
            ?: explicitMatch?.range?.first
            ?: cardMatch?.range?.first
            ?: normalized.length
        val name = extractName(
            normalized.substring(0, nameStart),
            normalized.substring(nameStart),
        )

        val partial = ParsedPriceTag(
            name = name,
            packageAmount = amountInfo?.amount,
            packageAmountLabel = amountInfo?.label,
            packageUnit = amountInfo?.unit,
            price = price,
            priceByCard = priceByCard,
            explicitUnitPrice = explicitUnitPrice,
            explicitUnitPriceUnit = explicitUnit,
            sourceText = rawText,
        )
        return partial.takeIf { it.hasRecognizedData() }
    }

    private fun normalize(rawText: String): String? = rawText
        .takeIf { it.isNotBlank() }
        ?.replace('\u00A0', ' ')
        ?.replace(',', '.')
        ?.replace('–', '-')
        ?.replace('—', '-')
        ?.takeIf { it.isNotBlank() }

    private fun ParsedPriceTag.hasRecognizedData(): Boolean =
        name != null || packageAmount != null || price != null ||
            priceByCard != null || explicitUnitPrice != null

    private data class AmountInfo(
        val amount: BigDecimal,
        val unit: WeightUnit,
        val label: String?,
        val range: IntRange,
    )

    /** «Нет веса» и «вес найден, но нулевой» — разные случаи: второй не должен давать Success. */
    private sealed interface AmountScan {
        data object Missing : AmountScan
        data object Invalid : AmountScan
        data class Found(val info: AmountInfo) : AmountScan
    }

    private fun scanAmount(searchable: String): AmountScan {
        val rangeMatch = rangeAmountRegex.find(searchable)
        val amountMatch = if (rangeMatch != null) null else amountRegex.find(searchable)
        if (rangeMatch != null) {
            val from = rangeMatch.groupValues[1].toBigDecimalOrNull() ?: return AmountScan.Invalid
            val to = rangeMatch.groupValues[2].toBigDecimalOrNull() ?: return AmountScan.Invalid
            if (from <= BigDecimal.ZERO || to <= BigDecimal.ZERO) return AmountScan.Invalid
            val baseAmount = convertAmount(to, rangeMatch.groupValues[3]) ?: return AmountScan.Invalid
            val unit = unitFor(rangeMatch.groupValues[3]) ?: return AmountScan.Invalid
            val label = "${displayNumber(from)}-${displayNumber(to)} " +
                canonicalUnit(rangeMatch.groupValues[3].lowercase())
            return AmountScan.Found(AmountInfo(baseAmount, unit, label, rangeMatch.range))
        }
        if (amountMatch == null) return AmountScan.Missing
        val amount = amountMatch.groupValues[1].toBigDecimalOrNull() ?: return AmountScan.Invalid
        if (amount <= BigDecimal.ZERO) return AmountScan.Invalid
        val baseAmount = convertAmount(amount, amountMatch.groupValues[2]) ?: return AmountScan.Invalid
        val unit = unitFor(amountMatch.groupValues[2]) ?: return AmountScan.Invalid
        return AmountScan.Found(AmountInfo(baseAmount, unit, null, amountMatch.range))
    }

    private fun convertAmount(amount: BigDecimal, unit: String): BigDecimal? = when (unit.lowercase()) {
        "кг", "kg", "л", "l" -> amount.multiply(THOUSAND)
        "г", "g", "r", "мл", "ml" -> amount
        else -> null
    }

    private fun unitFor(unit: String): WeightUnit? = when (unit.lowercase()) {
        "кг", "kg", "г", "g", "r" -> WeightUnit.GRAM
        "мл", "ml", "л", "l" -> WeightUnit.MILLILITER
        else -> null
    }

    private fun canonicalUnit(unit: String): String = when (unit) {
        "kg" -> "кг"
        "g", "r" -> "г"
        "ml" -> "мл"
        "l" -> "л"
        else -> unit
    }

    private fun displayNumber(value: BigDecimal): String =
        value.stripTrailingZeros().toPlainString().replace('.', ',')

    private fun maskUnitPricePhrases(text: String, maskedRanges: Collection<IntRange>): String {
        val chars = text.toCharArray()
        val ranges = buildList<IntRange> {
            addAll(maskedRanges)
            explicitPhraseRegex.findAll(text).forEach { add(it.range) }
        }
        ranges.forEach { range ->
            for (index in range) {
                chars[index] = ' '
            }
        }
        return String(chars)
    }

    private fun findPrice(text: String, requireCurrency: Boolean = false): BigDecimal? {
        priceWithCurrencyRegex.find(text)?.groupValues?.get(1)?.toBigDecimalOrNull()
            ?.let { return it }
        if (requireCurrency) return null

        val withoutNoise = text
            .replace(percentRegex, " ")
            .replace(dateRegex, " ")
            .replace(longDigitRegex, " ")

        return priceLikeNumberRegex.findAll(withoutNoise)
            .mapNotNull { it.value.toBigDecimalOrNull() }
            .lastOrNull()
    }

    private fun extractName(prefix: String, suffix: String = ""): String? {
        // Процент жирности — часть названия («рассыпчатый 9%»), а не цена или вес.
        val percentages = linkedMapOf<String, String>()
        var prepared = prefix
        val namePercentages = percentRegex.findAll(prefix).toList().filterNot { match ->
            // «Творог 5% 350 г» — жирность перед весом: старое поведение удаляет её из имени.
            // «рассыпчатый 9% без…» — часть названия: сохраняем.
            val tail = (prefix.substring(match.range.last + 1) + suffix).trimStart()
            listOf(amountRegex, rangeAmountRegex).any { it.find(tail)?.range?.first == 0 }
        }
        namePercentages.asReversed().forEachIndexed { index, match ->
            // В плейсхолдере не должно быть цифр: следующий этап очистки их удалит.
            val placeholder = "\u0002${('a'.code + index).toChar()}\u0002"
            percentages[placeholder] = match.value
            prepared = prepared.replaceRange(match.range.first, match.range.last + 1, placeholder)
        }
        val cleaned = prepared
            .replace(percentRegex, " ")
            .replace(dateRegex, " ")
            .replace(longDigitRegex, " ")
            .replace(explicitPhraseRegex, " ")
            .replace(cardLabelPhraseRegex, " ")
            .replace(priceWithCurrencyRegex, " ")
            .replace(numberRegex, " ")
            .let { text ->
                percentages.entries.fold(text) { acc, (placeholder, value) ->
                    acc.replace(placeholder, value)
                }
            }

        return cleaned
            .lines()
            .map { it.trim().trim(' ', ',', '.', ';', ':', '-') }
            .filter { it.isNotBlank() && it.lowercase() !in noiseWords && !rubleUnitRegex.containsMatchIn(it) }
            .joinToString(" ")
            .takeIf { it.isNotBlank() }
    }

    private companion object {
        val THOUSAND = BigDecimal("1000")
        val numberRegex = Regex("""\d+(?:\.\d+)?""")
        val priceLikeNumberRegex = Regex("""(?<!\d)\d+(?:\.\d{1,2})?(?!\d)""")
        val dateRegex = Regex("""\b\d{1,2}\.\d{1,2}\.\d{2,4}\b""")
        val longDigitRegex = Regex("""\b\d{6,}\b""")
        val explicitPhraseRegex = Regex("""(?iu)цена[ \t]+за[ \t]+1[ \t]*(кг|kg|л|l)""")
        val amountRegex = Regex("""(?iu)(\d+(?:\.\d+)?)[ \t]*(кг|kg|г|g|r|мл|ml|л|l)(?!\p{L})""")
        val rangeAmountRegex = Regex(
            """(?iu)(\d+(?:\.\d+)?)\s*[-–—]\s*(\d+(?:\.\d+)?)\s*(кг|kg|г|g|r|мл|ml|л|l)(?!\p{L})""",
        )
        val explicitUnitPriceRegex = Regex(
            """(?iu)цена[ \t]+за[ \t]+1[ \t]*(кг|kg|л|l)[ \t]*:[ \t]*(\d+(?:\.\d{1,2})?)[ \t]*(?:₽|руб\.?|р\.?|rub\.?|r\.?)(?!\p{L})""",
        )
        val priceWithCurrencyRegex = Regex(
            """(?iu)(\d+(?:\.\d+)?)[ \t]*(₽|руб\.?|р\.?|rub\.?|r\.?)(?!\p{L})""",
        )
        val cardPriceAfterRegex = Regex(
            """(?iu)(?<value>\d+(?:\.\d+)?)[ \t]*(?:₽|руб\.?|р\.?|rub\.?|r\.?)[ \t]*(?:цена[ \t]+)?по[ \t]+карте""",
        )
        val cardPriceBeforeRegex = Regex(
            """(?iu)(?:цена[ \t]+)?по[ \t]+карте[^0-9\n]{0,40}(?<value>\d+(?:\.\d+)?)[ \t]*(?:₽|руб\.?|р\.?|rub\.?|r\.?)""",
        )
        val cardLabelPhraseRegex = Regex("""(?iu)(?:цена[ \t]+)?по[ \t]+карте""")
        val percentRegex = Regex("""\d+(?:\.\d+)?\s*%""")
        val rubleUnitRegex = Regex(
            """(?iu)(?<![\p{L}\d])(?:руб|py6|шт|wt|ut)(?![\p{L}\d])(?:\s*[./]\s*\S+)?""",
        )
        val noiseWords = setOf(
            "объём", "объем", "вес", "цена", "за", "акция", "скидка",
            "штрихкод", "штрих", "код", "товар", "продукт",
            "кг", "kg", "мл", "ml", "руб", "rub", "py6", "шт", "wt", "ut",
            "volume", "weight", "price", "action",
        )
    }
}
