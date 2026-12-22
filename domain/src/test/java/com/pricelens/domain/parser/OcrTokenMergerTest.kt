package com.pricelens.domain.parser

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pricelens.domain.model.OcrBox
import com.pricelens.domain.model.OcrFrame
import com.pricelens.domain.model.OcrSource
import com.pricelens.domain.model.OcrToken
import com.pricelens.domain.model.UnitPrice
import com.pricelens.domain.model.WeightUnit
import com.pricelens.domain.pricing.UnitPriceCalculator
import com.pricelens.testing.RealPriceTagCases
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import java.math.BigDecimal

/**
 * Сырые токены сняты с реальных кадров 1.jpg–7.jpg, 14.jpg, 15.jpg, 17.jpg, 18.jpg: координаты RapidOCR
 * взяты из его boxPoint, слова и копейки — из word-level вывода Tesseract rus. Фикстуры
 * 8.jpg–13.jpg фиксируют подтверждённые пользователем эталоны (две цены и шум соседнего
 * ценника). 16.jpg в базу не входит: ценник обрезан. Сами JPEG лежат
 * в `androidTest/assets/price-tags/` и прогоняются сквозным тестом
 * `PriceTagRecognitionAndroidTest`; в этом юнит-тесте используется только сырой текст.
 */
class OcrTokenMergerTest {
    private val merger = OcrTokenMerger()
    private val parser = PriceTagParser()
    private val calculator = UnitPriceCalculator()

    @TestFactory
    fun realPriceTags(): List<DynamicTest> = listOf(
        case1(),
        case2(),
        case3(),
        case4(),
        case5(),
        case6(),
        case7(),
        case8(),
        case9(),
        case10(),
        case11(),
        case12(),
        case13(),
        case14(),
        case15(),
        case17(),
        case18(),
    ).map { case -> DynamicTest.dynamicTest(case.id) { assertRealTag(case) } }

    private fun assertRealTag(case: Case) {
        val text = merger.merge(case.frame)
        assertWithMessage("${case.id}: сводка пустая").that(text.isBlank()).isFalse()
        if (case.id == "11.jpg") {
            assertWithMessage("${case.id}: цена соседнего ценника не должна попасть в сводку: $text")
                .that(text).doesNotContain("262")
        }

        val parsed = parser.parse(text)
        assertWithMessage("${case.id}: парсер не разобрал «$text»").that(parsed).isNotNull()
        parsed!!.let {
            assertWithMessage("${case.id}: название").that(it.name).isEqualTo(case.name)
            assertDecimal("${case.id}: вес", it.packageAmount, case.amount)
            assertWithMessage("${case.id}: подпись веса").that(it.packageAmountLabel).isEqualTo(case.label)
            assertWithMessage("${case.id}: единица").that(it.packageUnit).isEqualTo(case.unit)
            assertDecimal("${case.id}: цена", it.price, case.price)
            if (case.priceByCard == null) {
                assertWithMessage("${case.id}: второй цены быть не должно")
                    .that(it.priceByCard).isNull()
            } else {
                assertDecimal("${case.id}: цена по карте", it.priceByCard, case.priceByCard)
            }
        }

        val unitPrice = calculator.calculate(parsed)
        assertWithMessage("${case.id}: цена за единицу").that(unitPrice).isNotNull()
        assertWithMessage("${case.id}: цена за единицу ${unitPrice!!.value} для «$text»")
            .that(unitPrice!!.value.compareTo(BigDecimal(case.unitPrice)))
            .isEqualTo(0)
        assertWithMessage("${case.id}: единица цены").that(unitPrice.displayUnit).isEqualTo(case.unitPriceUnit)
    }

    private fun assertDecimal(message: String, actual: BigDecimal?, expected: String) {
        assertWithMessage(message).that(actual).isNotNull()
        assertWithMessage(message).that(actual!!.compareTo(BigDecimal(expected))).isEqualTo(0)
    }

    private data class Case(
        val id: String,
        val frame: OcrFrame,
        val name: String,
        val amount: String,
        val price: String,
        val priceByCard: String? = null,
        val unitPrice: String,
        val label: String? = null,
        val unit: WeightUnit = WeightUnit.GRAM,
        val unitPriceUnit: UnitPrice.Unit = UnitPrice.Unit.KILOGRAM,
    )

    // 1.jpg — «Лапша «Биг Ланч»…», 65 г, 49,99 ₽/шт. Рядом другой ценник с «90».
    private fun case1() = Case(
        id = "1.jpg",
        frame = OcrFrame(
            width = 1080,
            height = 720,
            tokens = listOf(
                tess("Лапша", 460, 275, 540, 300),
                tess("\"Биг Ланч\"", 545, 275, 720, 300),
                tess("бургиньон с говядиной", 480, 299, 700, 330),
                tess("и лесными грибами", 700, 299, 788, 330),
                tess("стакан 65г", 575, 323, 674, 347, 0.92f),
                tess("99", 731, 349, 791, 398),
                tess("руб/шт", 725, 393, 794, 422),
                tess("86665", 728, 421, 778, 441),
                tess("21.09.26", 459, 446, 524, 467),
                rapid("\"Биг Ланч\"", 480, 279, 771, 305, 0.71f),
                rapid("49", 593, 340, 719, 441),
                rapid("99", 731, 349, 791, 398),
                rapid("py6/ut", 725, 393, 794, 422, 0.76f),
                rapid("86665", 728, 421, 778, 441),
                rapid("21.09.26", 459, 446, 524, 467),
                rapid("90", 440, 656, 478, 683),
            ),
        ),
        name = "Лапша «Биг Ланч» бургиньон с говядиной и лесными грибами",
        amount = "65",
        price = "49.99",
        unitPrice = "769.08",
    )

    // 2.jpg — «Ананас», 1 кг, 199,99 ₽/кг; рубли читает только RapidOCR.
    private fun case2() = Case(
        id = "2.jpg",
        frame = OcrFrame(
            width = 1080,
            height = 800,
            tokens = listOf(
                tess("Ананас 1кг", 264, 581, 475, 655),
                tess("99", 493, 658, 560, 719),
                tess("руб./кг", 518, 635, 564, 662),
                tess("38329", 375, 528, 418, 554),
                tess("13.11.26", 471, 511, 525, 538),
                rapid("Ананас 1kr", 264, 581, 475, 655, 0.85f),
                rapid("py6./kr", 518, 635, 564, 662, 0.82f),
                rapid("99", 493, 658, 560, 719),
                rapid("199", 326, 665, 497, 790),
            ),
        ),
        name = "Ананас",
        amount = "1000",
        price = "199.99",
        unitPrice = "199.99",
    )

    // 3.jpg — центр кадра: 139,99; боковые ценники с 99 игнорируются; вес — диапазон.
    private fun case3() = Case(
        id = "3.jpg",
        frame = OcrFrame(
            width = 1080,
            height = 720,
            tokens = listOf(
                tess("Консервы рыбные шпроты в", 494, 216, 875, 255),
                tess("масле 230-240г", 562, 247, 805, 276, 0.94f),
                // Единственные копейки Tesseract относятся к центральному ценнику.
                tess("99", 731, 349, 791, 398),
                tess("руб/шт", 811, 367, 891, 394),
                tess("54407", 79, 395, 137, 418),
                tess("10.10.26", 463, 410, 546, 436),
                rapid("139", 576, 297, 795, 413),
                rapid("99", 63, 309, 143, 370),
                rapid("99", 819, 311, 897, 370),
                rapid("py6/ut", 725, 393, 794, 422, 0.79f),
                rapid("py6/uT", 811, 367, 891, 394, 0.79f),
                rapid("54407", 79, 395, 137, 418),
                rapid("4600335001176", 681, 429, 873, 455),
            ),
        ),
        name = "Консервы рыбные шпроты в масле",
        amount = "240",
        label = "230-240 г",
        price = "139.99",
        unitPrice = "583.29",
    )

    // 4.jpg — данные только с ценника-наклейки; текст на банке выше не должен попасть в название.
    private fun case4() = Case(
        id = "4.jpg",
        frame = OcrFrame(
            width = 1280,
            height = 720,
            tokens = listOf(
                tess("БАЛТИЙСКАЯ (ШПРОТ) НЕРАЗДЕЛАННАЯ", 909, 0, 1238, 89, 0.82f),
                tess("СРОК ГОДНОСТИ 24 МЕСЯЦА", 487, 80, 758, 142, 0.74f),
                tess("Консервы рыбные тунец", 283, 207, 710, 260),
                tess("\"За Родину\" с киноа и травами, ж/б", 277, 236, 722, 291),
                tess("160г", 476, 279, 539, 303),
                tess("99", 663, 302, 752, 369),
                tess("руб/шт", 660, 361, 748, 396),
                tess("88646", 662, 393, 727, 417),
                tess("14.09.26", 282, 437, 373, 466),
                rapid("119", 416, 292, 643, 434, 0.96f),
                rapid("99", 663, 302, 752, 369),
                rapid("py6/wt", 660, 361, 748, 396, 0.77f),
                rapid("160r", 476, 279, 539, 303),
                rapid("88646", 662, 393, 727, 417),
                rapid("4605463008004", 528, 431, 738, 467),
            ),
        ),
        name = "Консервы рыбные тунец «За Родину» с киноа и травами, ж/б",
        amount = "160",
        price = "119.99",
        unitPrice = "749.94",
    )

    // 5.jpg — RapidOCR даёт копейки 66, верные 99 читает Tesseract; окончание не исправляем.
    private fun case5() = Case(
        id = "5.jpg",
        frame = OcrFrame(
            width = 1080,
            height = 630,
            tokens = listOf(
                tess("Паштет", 339, 106, 450, 145, 0.95f),
                tess("\"В Три Приёма\" со вкусом", 455, 106, 860, 150),
                tess("копчёная индейка 70г", 436, 148, 769, 187),
                tess("99", 767, 233, 860, 304),
                tess("руб/шт", 757, 307, 852, 337),
                tess("89080", 755, 339, 825, 366),
                tess("23.11.26", 345, 352, 443, 384),
                rapid("24", 550, 208, 742, 366),
                rapid("66", 767, 233, 860, 304),
                rapid("py6/wt", 757, 307, 852, 337, 0.75f),
                rapid("89080", 755, 339, 825, 366),
                rapid("4610154920152", 605, 382, 831, 415),
            ),
        ),
        name = "Паштет «В Три Приёма» со вкусом копчёная индейка",
        amount = "70",
        price = "24.99",
        unitPrice = "357.00",
    )

    // 6.jpg — тот же бренд, цена 24,99; копейки 66 из RapidOCR игнорируются.
    private fun case6() = Case(
        id = "6.jpg",
        frame = OcrFrame(
            width = 1080,
            height = 640,
            tokens = listOf(
                tess("Паштет \"В Три Приёма\" со вкусом", 171, 252, 894, 316),
                tess("бекона 70г", 427, 306, 654, 351),
                tess("99", 763, 411, 883, 500),
                tess("руб/шт", 751, 500, 871, 539),
                tess("89079", 748, 543, 836, 574),
                rapid("24", 468, 382, 725, 576),
                rapid("66", 763, 411, 883, 500),
                rapid("py6/wt", 751, 500, 871, 539, 0.73f),
                rapid("89079", 748, 543, 836, 574),
            ),
        ),
        name = "Паштет «В Три Приёма» со вкусом бекона",
        amount = "70",
        price = "24.99",
        unitPrice = "357.00",
    )

    // 7.jpg — «Хангров», 90 г, 49,99 ₽/шт.
    private fun case7() = Case(
        id = "7.jpg",
        frame = OcrFrame(
            width = 1080,
            height = 560,
            tokens = listOf(
                tess("Паштет \"Хангров\" нежный из", 427, 226, 897, 278),
                tess("индюшачьего мяса 90г", 487, 262, 846, 312),
                tess("99", 830, 330, 927, 407),
                tess("руб/шт", 821, 396, 918, 440),
                tess("59659", 822, 433, 890, 464),
                rapid("49", 607, 321, 817, 482),
                rapid("99", 830, 330, 927, 407),
                rapid("py6/wt", 821, 396, 918, 440, 0.77f),
                rapid("59659", 822, 433, 890, 464),
            ),
        ),
        name = "Паштет «Хангров» нежный из индюшачьего мяса",
        amount = "90",
        price = "49.99",
        unitPrice = "555.44",
    )

    // 8.jpg — затяжное печенье «Имбирное», 190 г, 144 ₽.
    private fun case8() = Case(
        id = "8.jpg",
        frame = OcrFrame(
            width = 1080,
            height = 720,
            tokens = listOf(
                tess("ПЕЧЕНЬЕ ЗАТЯЖНОЕ", 300, 250, 780, 290),
                tess("\"ИМБИРНОЕ\"", 430, 288, 650, 325),
                tess("190 г", 500, 325, 620, 352),
                rapid("144", 470, 360, 700, 490),
            ),
        ),
        name = "ПЕЧЕНЬЕ ЗАТЯЖНОЕ «ИМБИРНОЕ»",
        amount = "190",
        price = "144",
        unitPrice = "757.89",
    )

    // 9.jpg — «Суперзлак», 230 г, 126 ₽.
    private fun case9() = Case(
        id = "9.jpg",
        frame = OcrFrame(
            width = 1080,
            height = 720,
            tokens = listOf(
                tess("ПЕЧЕНЬЕ ОВСЯНОЕ", 300, 250, 780, 290),
                tess("\"СУПЕРЗЛАК\"", 420, 288, 660, 325),
                tess("230 г", 500, 325, 620, 352),
                rapid("126", 470, 360, 700, 490),
            ),
        ),
        name = "ПЕЧЕНЬЕ ОВСЯНОЕ «СУПЕРЗЛАК»",
        amount = "230",
        price = "126",
        unitPrice = "547.83",
    )

    // 10.jpg — кавычки и регистр внутри названия сохраняются как на ценнике.
    private fun case10() = Case(
        id = "10.jpg",
        frame = OcrFrame(
            width = 1080,
            height = 720,
            tokens = listOf(
                tess("ПЕЧЕНЬЕ \"ОВСЯНОЕ С клюквой,", 250, 240, 800, 285),
                tess("БРУСНИКОЙ И СЕМЕНАМИ ТЫКВЫ\"", 250, 282, 830, 325),
                tess("200 г", 500, 325, 620, 352),
                rapid("262", 470, 360, 700, 490),
            ),
        ),
        name = "ПЕЧЕНЬЕ «ОВСЯНОЕ С клюквой, БРУСНИКОЙ И СЕМЕНАМИ ТЫКВЫ»",
        amount = "200",
        price = "262",
        unitPrice = "1310.00",
    )

    // 11.jpg — цена 262 ₽ слева относится к соседнему ценнику, второй ценой не становится.
    private fun case11() = Case(
        id = "11.jpg",
        frame = OcrFrame(
            width = 1080,
            height = 720,
            tokens = listOf(
                tess("ЗЕФИР ВАНИЛЬНЫЙ", 300, 250, 780, 300),
                tess("80 г", 500, 325, 620, 352),
                rapid("64", 500, 360, 680, 490),
                rapid("262", 40, 360, 220, 490),
            ),
        ),
        name = "ЗЕФИР ВАНИЛЬНЫЙ",
        amount = "80",
        price = "64",
        unitPrice = "800.00",
    )

    // 12.jpg — сливовый зефир, 150 г, 155 ₽.
    private fun case12() = Case(
        id = "12.jpg",
        frame = OcrFrame(
            width = 1080,
            height = 720,
            tokens = listOf(
                tess("ЗЕФИР СЛИВОВЫЙ", 350, 250, 730, 295),
                tess("150 г", 500, 325, 620, 352),
                rapid("155", 470, 360, 700, 490),
            ),
        ),
        name = "ЗЕФИР СЛИВОВЫЙ",
        amount = "150",
        price = "155",
        unitPrice = "1033.33",
    )

    // 13.jpg — две цены одного ценника: 270 ₽ и 243 ₽ по карте; сравнение идёт от 243 ₽.
    private fun case13() = Case(
        id = "13.jpg",
        frame = OcrFrame(
            width = 1080,
            height = 720,
            tokens = listOf(
                tess("ПЕЧЕНЬЕ ОВСЯНОЕ С ЧЕРНОСЛИВОМ", 260, 240, 820, 295),
                tess("200 г", 500, 325, 620, 352),
                tess("цена по карте до 29 ноября", 640, 480, 900, 510),
                rapid("270", 430, 360, 650, 490),
                rapid("243", 620, 360, 830, 490),
            ),
        ),
        name = "ПЕЧЕНЬЕ ОВСЯНОЕ С ЧЕРНОСЛИВОМ",
        amount = "200",
        price = "270",
        priceByCard = "243",
        unitPrice = "1215.00",
    )

    // 14.jpg — «Торт ВЫБОР СЕМЬИ Латте», 480 г, 299,99 ₽; мелкая цена без карты не якорь.
    private fun case14() = Case(
        id = "14.jpg",
        frame = OcrFrame(
            width = 722,
            height = 1280,
            tokens = listOf(
                tess("2", 112, 325, 147, 341, 0.273f),
                tess("=", 0, 343, 253, 432, 0.321f),
                tess("занннаенилиаи", 289, 343, 720, 432, 0f),
                tess("_", 128, 419, 176, 420, 0.41f),
                tess("ТортВЫВОР", 221, 436, 385, 462, 0.118f),
                tess("ВЖЕ", 397, 438, 483, 470, 0.014f),
                tess("СЕМЬИ", 223, 467, 313, 487, 0.933f),
                tess("Латте", 322, 469, 391, 489, 0.928f),
                tess("Е", 400, 471, 475, 500, 0.296f),
                tess("(Россия)", 225, 497, 328, 522, 0.919f),
                tess("480г", 337, 500, 388, 519, 0.919f),
                tess("ЕЕ", 396, 497, 470, 522, 0.152f),
                tess("9299”", 224, 573, 461, 649, 0.673f),
                tess("те", 229, 631, 299, 674, 0f),
                tess("ИИ", 314, 649, 445, 680, 0.02f),
                tess("+", 452, 657, 467, 671, 0.858f),
                rapid("-AaTTe.", 51, 138, 138, 181, 0.825f),
                rapid("TONT", 69, 181, 106, 204, 0.417f),
                rapid("TopTBblbOP", 219, 432, 390, 463, 0.752f),
                rapid("B", 399, 442, 432, 453, 0.045f),
                rapid("CO", 435, 441, 478, 456, 0.273f),
                rapid("CEMbM JaTTe", 221, 461, 397, 494, 0.824f),
                rapid("（Poccmg）480r", 222, 493, 432, 524, 0.823f),
                rapid("beaKapTbl,", 402, 529, 464, 543, 0.649f),
                rapid("34739", 406, 539, 464, 564, 0.996f),
                rapid("CKAPTORP", 401, 571, 466, 591, 0.684f),
                rapid("-13%", 225, 579, 305, 619, 0.956f),
                rapid("99", 436, 590, 462, 611, 0.913f),
                rapid("299", 302, 586, 438, 652, 0.999f),
                rapid("OT LeHbl", 238, 610, 289, 633, 0.704f),
                rapid("OeakaprH", 235, 622, 290, 639, 0.749f),
                rapid("170215 720961", 224, 640, 299, 661, 0.948f),
                rapid("山", 312, 651, 335, 666, 0.213f),
                rapid("519014", 231, 656, 270, 667, 0.986f),
                rapid("202619-16", 249, 663, 302, 677, 0.8f),
            ),
        ),
        name = "Торт ВЫБОР СЕМЬИ Латте (Россия)",
        amount = "480",
        price = "299.99",
        unitPrice = "624.98",
    )

    // 15.jpg — четырёхзначные рубли 1699 и отдельные копейки 99, вес 1700 г.
    private fun case15() = Case(
        id = "15.jpg",
        frame = OcrFrame(
            width = 722,
            height = 1280,
            tokens = listOf(
                tess("а", 170, 459, 332, 498, 0.335f),
                tess("(Россия)", 174, 493, 247, 529, 0.895f),
                tess("1700г", 263, 493, 314, 529, 0.934f),
                tess("ыЯ", 338, 498, 414, 563, 0f),
                tess("1574699”", 183, 584, 403, 657, 0.518f),
                tess("ее”.", 195, 661, 220, 666, 0.218f),
                tess("а", 267, 655, 283, 665, 0.268f),
                tess("ПИ", 297, 651, 409, 672, 0f),
                tess("+", 398, 640, 413, 676, 0.934f),
                tess("—", 10, 1016, 37, 1028, 0f),
                tess("}", 112, 1021, 117, 1026, 0.807f),
                tess("7", 190, 1000, 197, 1014, 0.395f),
                tess("Ра", 322, 1000, 430, 1068, 0.219f),
                tess("'", 467, 1011, 469, 1020, 0.93f),
                tess("№", 670, 1017, 722, 1050, 0.568f),
                tess("ит", 10, 1105, 144, 1132, 0.407f),
                tess("Ч", 205, 1100, 218, 1113, 0.513f),
                tess("|", 356, 1112, 357, 1115, 0.784f),
                tess("|", 708, 1132, 716, 1153, 0.362f),
                tess("|", 21, 1121, 121, 1240, 0.401f),
                tess("1)", 147, 1089, 279, 1244, 0.392f),
                rapid("TOPTPREMIUM", 167, 455, 314, 478, 0.939f),
                rapid("CLUB BHWHEBbIM", 169, 475, 337, 503, 0.799f),
                rapid("(PoccMa)1700r", 169, 498, 313, 525, 0.873f),
                rapid("2105", 342, 553, 401, 572, 0.989f),
                rapid("19%", 186, 593, 251, 623, 0.975f),
                rapid("99", 378, 598, 402, 615, 0.999f),
                rapid("1699", 250, 595, 381, 638, 0.981f),
            ),
        ),
        name = "Торт PREMIUM CLUB вишневый (Россия)",
        amount = "1700",
        price = "1699.99",
        unitPrice = "999.99",
    )

    // 17.jpg — транслитерированное название и вес 290 г рядом с ценой 169,99 ₽.
    private fun case17() = Case(
        id = "17.jpg",
        frame = OcrFrame(
            width = 722,
            height = 1280,
            tokens = listOf(
                tess("=", 81, 98, 113, 102, 0.499f),
                tess("ХА", 169, 79, 205, 109, 0.339f),
                tess("ь", 218, 101, 227, 115, 0f),
                tess("Г", 0, 242, 3, 255, 0.701f),
                tess("}", 104, 237, 105, 240, 0.035f),
                tess("и", 251, 255, 258, 266, 0.504f),
                tess(".", 279, 243, 310, 287, 0.514f),
                tess("м", 84, 267, 121, 289, 0f),
                tess("|46г", 242, 270, 287, 303, 0.373f),
                tess("м", 92, 290, 119, 321, 0.297f),
                tess("<", 241, 297, 293, 330, 0.587f),
                tess("она", 24, 315, 87, 343, 0.207f),
                tess("и", 111, 322, 123, 346, 0f),
                tess("Г.", 275, 335, 280, 350, 0.762f),
                tess("=;", 31, 338, 100, 370, 0.259f),
                tess("В", 177, 368, 182, 373, 0f),
                tess("ОСТ", 229, 460, 275, 487, 0.218f),
                tess("оквАШИНО", 278, 456, 353, 499, 0.218f),
                tess("НЫ", 371, 467, 440, 502, 0.332f),
                tess("рассьитчатый", 230, 493, 317, 504, 0f),
                tess("9%,", 322, 495, 340, 506, 0.758f),
                tess("без", 344, 497, 365, 507, 0.805f),
                tess("7", 373, 502, 388, 516, 0.44f),
                tess("Е", 394, 499, 430, 517, 0.304f),
                tess("тины", 230, 506, 343, 521, 0.063f),
                tess("ЕЕ", 369, 517, 433, 533, 0.345f),
                tess(":", 221, 555, 224, 557, 0f),
                tess("ТЕ", 373, 540, 453, 571, 0.287f),
                tess("9169", 227, 568, 420, 631, 0f),
                tess("а", 232, 612, 284, 639, 0.11f),
                tess("к", 304, 632, 311, 640, 0.779f),
                tess("ДИ", 323, 630, 417, 654, 0.382f),
                tess(":", 152, 1203, 155, 1209, 0f),
                tess("4", 636, 1226, 642, 1242, 0.85f),
                tess("\\_", 586, 1262, 611, 1280, 0f),
                rapid("MCTOYHMK", 361, 1, 479, 64, 0.881f),
                rapid("HATYPAADHOTOBE", 289, 0, 488, 103, 0.797f),
                rapid("COCT", 157, 97, 172, 130, 0.797f),
                rapid("图", 0, 137, 17, 163, 0.215f),
                rapid("HEOHA LEHA", 397, 135, 588, 175, 0.781f),
                rapid("ARG", 246, 250, 289, 270, 0.415f),
                rapid("46", 240, 260, 294, 302, 0.978f),
                rapid("GEAKA", 243, 289, 286, 312, 0.757f),
                rapid("EA", 84, 340, 103, 366, 0.676f),
                rapid("TBopor", 224, 456, 280, 478, 0.906f),
                rapid("NPOCTOKBAWMHO", 224, 471, 358, 495, 0.877f),
                rapid("paccbinyaTbin9%6e3", 225, 485, 371, 512, 0.867f),
                rapid("3MX(POCCM）290r", 225, 502, 345, 524, 0.734f),
                rapid("2105", 379, 548, 417, 564, 0.962f),
                rapid("-19%", 230, 573, 293, 603, 0.968f),
                rapid("99", 400, 587, 418, 600, 0.979f),
                rapid("169", 293, 578, 403, 635, 0.803f),
                rapid("25100074922N", 230, 621, 287, 635, 0.681f),
                rapid("K", 296, 625, 420, 651, 0.782f),
            ),
        ),
        name = "Творог ПРОСТОКВАШИНО рассыпчатый 9% без змж (Россия)",
        amount = "290",
        price = "169.99",
        unitPrice = "586.17",
    )

    // 18.jpg — RapidOCR склеил «205,99» в «20599»; правильный вес 400 г, не нижние 140 г.
    private fun case18() = Case(
        id = "18.jpg",
        frame = OcrFrame(
            width = 722,
            height = 1280,
            tokens = listOf(
                tess("Вань", 532, 367, 722, 415, 0.223f),
                tess(">", 680, 356, 722, 419, 0.478f),
                tess("р", 231, 613, 314, 639, 0f),
                tess("_", 375, 599, 417, 665, 0.591f),
                tess("|", 0, 722, 3, 723, 0.766f),
                tess("2205\"", 232, 666, 398, 729, 0.334f),
                tess("]", 238, 829, 258, 852, 0.674f),
                tess("р", 278, 822, 288, 830, 0.335f),
                tess("—", 384, 824, 390, 825, 0f),
                tess("®", 588, 855, 594, 863, 0.414f),
                tess("Ва!", 622, 845, 666, 877, 0.236f),
                tess("=", 682, 837, 722, 870, 0f),
                tess("И:", 171, 1006, 246, 1032, 0.477f),
                tess("щ^)-.", 277, 1013, 348, 1039, 0f),
                tess(">", 388, 1017, 408, 1031, 0.517f),
                tess("у", 409, 1026, 439, 1055, 0.375f),
                tess("м.", 304, 1032, 320, 1055, 0.421f),
                tess("К", 330, 1044, 340, 1051, 0.349f),
                tess("[1", 663, 1060, 674, 1080, 0.626f),
                tess("р.", 693, 1060, 699, 1082, 0.507f),
                tess("ИСКИНО", 0, 1046, 155, 1090, 0.425f),
                tess("к.", 695, 1078, 722, 1100, 0.522f),
                tess("орог", 0, 1105, 91, 1139, 0.862f),
                tess("у", 585, 1129, 717, 1163, 0.052f),
                tess("ТОвВои", 0, 1141, 78, 1157, 0.116f),
                tess("-", 100, 1230, 105, 1233, 0.598f),
                tess("и", 498, 1253, 561, 1280, 0.305f),
                tess("<", 689, 1240, 722, 1280, 0.09f),
                tess("|]", 0, 1246, 17, 1280, 0.545f),
                tess("'.", 171, 1260, 193, 1280, 0.501f),
                tess("7.72", 201, 1264, 231, 1280, 0.679f),
                rapid("TeoporCBEKEE", 225, 582, 356, 612, 0.872f),
                rapid("3ABTPA5%nak.", 227, 596, 354, 626, 0.92f),
                rapid("5e33Mk（PoccMg）", 226, 610, 370, 640, 0.719f),
                rapid("400r", 228, 624, 263, 644, 0.962f),
                rapid("231-", 362, 653, 403, 671, 0.894f),
                rapid("20599", 281, 674, 406, 721, 0.784f),
                rapid("%", 259, 904, 283, 925, 0.988f),
                rapid("140r", 166, 913, 211, 934, 0.877f),
                rapid("AHONO", 616, 910, 726, 965, 0.676f),
                rapid("250", 170, 933, 209, 948, 0.992f),
                rapid("车", 331, 940, 351, 952, 0.072f),
                rapid("11.2926", 477, 940, 518, 952, 0.688f),
                rapid("TBO", 662, 959, 721, 993, 0.855f),
                rapid("140r", 465, 979, 505, 1000, 0.75f),
                rapid("MeHee", 627, 976, 692, 1008, 0.757f),
                rapid("1,8%", 617, 989, 710, 1044, 0.93f),
                rapid("HGKMHO", 2, 1045, 157, 1091, 0.776f),
                rapid("opor", -3, 1100, 92, 1136, 0.957f),
                rapid("AHONGKHHO", 261, 1094, 484, 1155, 0.807f),
                rapid("CTOBOM", -1, 1135, 80, 1160, 0.815f),
                rapid("TBopor", 305, 1152, 432, 1194, 0.948f),
                rapid("nnacTOBOM", 306, 1187, 429, 1219, 0.651f),
                rapid("ON", 1, 1205, 32, 1231, 0.528f),
            ),
        ),
        name = "Творог СВЕЖЕЕ ЗАВТРА 5% пак. без змж (Россия)",
        amount = "400",
        price = "205.99",
        unitPrice = "514.98",
    )

    @Test
    fun cardLabelDeterminesRoleEvenWhenItStandsNextToCentralPrice() {
        val frame = OcrFrame(
            width = 1080,
            height = 720,
            tokens = listOf(
                tess("ПЕЧЕНЬЕ ОВСЯНОЕ С ЧЕРНОСЛИВОМ", 260, 240, 820, 295),
                tess("200 г", 500, 325, 620, 352),
                tess("цена по карте", 480, 300, 620, 330),
                rapid("270", 430, 360, 650, 490),
                rapid("243", 660, 360, 880, 490),
            ),
        )

        val parsed = parser.parse(merger.merge(frame))

        assertThat(parsed).isNotNull()
        assertWithMessage("подпись у 270 должна делать её ценой по карте: ${merger.merge(frame)}")
            .that(parsed!!.name).isEqualTo("ПЕЧЕНЬЕ ОВСЯНОЕ С ЧЕРНОСЛИВОМ")
        assertDecimal("обычная цена", parsed.price, "243")
        assertDecimal("цена по карте", parsed.priceByCard, "270")
        assertDecimal("цена за кг по меньшей цене", calculator.calculate(parsed)!!.value, "1215.00")
    }

    @Test
    fun neighboringPriceBoxesWithoutOverlapAreStillMergedAsOneTag() {
        val frame = OcrFrame(
            width = 1080,
            height = 720,
            tokens = listOf(
                tess("ПЕЧЕНЬЕ ОВСЯНОЕ С ЧЕРНОСЛИВОМ", 260, 240, 820, 295),
                tess("200 г", 500, 325, 620, 352),
                tess("цена по карте", 700, 300, 840, 330),
                rapid("270", 430, 360, 650, 490),
                rapid("243", 660, 360, 880, 490),
            ),
        )

        val parsed = parser.parse(merger.merge(frame))

        assertThat(parsed).isNotNull()
        assertDecimal("обычная цена", parsed!!.price, "270")
        assertDecimal("цена по карте", parsed.priceByCard, "243")
    }

    @Test
    fun twoPricesWithoutCardLabelDoNotProduceDiscount() {
        val frame = OcrFrame(
            width = 1080,
            height = 720,
            tokens = listOf(
                tess("ПЕЧЕНЬЕ ОВСЯНОЕ С ЧЕРНОСЛИВОМ", 300, 210, 800, 255),
                tess("200 г", 500, 390, 620, 420),
                rapid("270", 430, 300, 650, 380),
                rapid("243", 620, 300, 840, 380),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("без подписи вторая цена не создаётся: $text").that(text).doesNotContain("по карте")
        assertThat(parsed).isNotNull()
        assertDecimal("обычная цена", parsed!!.price, "270")
        assertThat(parsed.priceByCard).isNull()
    }

    @Test
    fun cardLabelFromNeighboringTagDoesNotCreateDiscount() {
        val frame = OcrFrame(
            width = 1080,
            height = 720,
            tokens = listOf(
                tess("ПЕЧЕНЬЕ ОВСЯНОЕ С ЧЕРНОСЛИВОМ", 300, 210, 800, 255),
                tess("200 г", 500, 390, 620, 420),
                tess("цена по карте", 40, 300, 240, 330),
                rapid("270", 430, 300, 650, 380),
                rapid("262", 40, 300, 220, 380),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("подпись соседнего ценника не должна дать вторую цену: $text")
            .that(text).doesNotContain("по карте")
        assertThat(parsed).isNotNull()
        assertDecimal("обычная цена", parsed!!.price, "270")
        assertThat(parsed.priceByCard).isNull()
    }

    @Test
    fun cardLabelOfThirdTagIsIgnoredEvenWithTwoPricesOnSelectedTag() {
        val frame = OcrFrame(
            width = 1080,
            height = 720,
            tokens = listOf(
                tess("ПЕЧЕНЬЕ ОВСЯНОЕ С ЧЕРНОСЛИВОМ", 300, 210, 800, 255),
                tess("200 г", 500, 390, 620, 420),
                tess("цена по карте", 40, 300, 240, 330),
                rapid("270", 430, 300, 650, 380),
                rapid("243", 620, 300, 840, 380),
                rapid("262", 40, 300, 220, 380),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("подпись третьего ценника не должна дать скидку: $text")
            .that(text).doesNotContain("по карте")
        assertWithMessage("цена третьего ценника не должна попасть в сводку: $text")
            .that(text).doesNotContain("262")
        assertThat(parsed).isNotNull()
        assertDecimal("обычная цена", parsed!!.price, "270")
        assertThat(parsed.priceByCard).isNull()
    }

    @Test
    fun weightBelowPriceIsRecognizedWhenCardLabelIsPresent() {
        val frame = OcrFrame(
            width = 1080,
            height = 720,
            tokens = listOf(
                tess("ПЕЧЕНЬЕ ОВСЯНОЕ", 300, 210, 800, 255),
                tess("200 г", 500, 390, 620, 420),
                tess("цена по карте", 600, 300, 800, 330),
                rapid("270", 430, 300, 650, 380),
                rapid("243", 620, 300, 840, 380),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("вес под ценой должен попасть в сводку: $text").that(text).contains("200 г")
        assertThat(parsed).isNotNull()
        assertThat(parsed!!.name).isEqualTo("ПЕЧЕНЬЕ ОВСЯНОЕ")
        assertDecimal("вес", parsed.packageAmount, "200")
        assertDecimal("цена по карте", parsed.priceByCard, "243")
    }

    @Test
    fun nameAndWeightAreKeptWhenTheyStandCloserToCardPrice() {
        val frame = OcrFrame(
            width = 1080,
            height = 720,
            tokens = listOf(
                tess("ПЕЧЕНЬЕ ОВСЯНОЕ", 700, 210, 900, 255),
                tess("200 г", 700, 390, 820, 420),
                tess("цена по карте", 820, 300, 940, 330),
                rapid("270", 430, 300, 650, 380),
                rapid("243", 620, 300, 840, 380),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertThat(parsed).isNotNull()
        assertThat(parsed!!.name).isEqualTo("ПЕЧЕНЬЕ ОВСЯНОЕ")
        assertDecimal("вес", parsed.packageAmount, "200")
        assertDecimal("обычная цена", parsed.price, "270")
        assertDecimal("цена по карте", parsed.priceByCard, "243")
    }

    @Test
    fun cardPriceGetsItsOwnKopecksAndNoUnit() {
        val frame = OcrFrame(
            width = 1080,
            height = 720,
            tokens = listOf(
                tess("ПЕЧЕНЬЕ ОВСЯНОЕ", 300, 210, 800, 255),
                tess("200 г", 500, 390, 620, 420),
                tess("99", 600, 340, 640, 380),
                tess("50", 800, 340, 840, 380),
                tess("цена по карте", 600, 300, 800, 330),
                rapid("270", 430, 300, 650, 380),
                rapid("243", 620, 300, 840, 380),
                rapid("py6/wt", 520, 300, 620, 330),
                rapid("py6/kr", 800, 300, 880, 330),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("копейки обеих цен: $text").that(text).contains("270,99")
        assertWithMessage("копейки цены по карте: $text").that(text).contains("243,50")
        assertWithMessage(" unit соседней цены не должен попасть в карточную: $text")
            .that(text).doesNotContain("243,50 ₽/кг")
        assertThat(parsed).isNotNull()
        assertDecimal("обычная цена", parsed!!.price, "270.99")
        assertDecimal("цена по карте", parsed.priceByCard, "243.50")
        assertDecimal("цена за кг по карте", calculator.calculate(parsed)!!.value, "1217.50")
    }

    @Test
    fun kopecksFallbackToRapidOcrWhenTesseractMissesThem() {
        val frame = OcrFrame(
            width = 1080,
            height = 630,
            tokens = listOf(
                tess("Паштет \"В Три Приёма\" со вкусом", 400, 230, 900, 287),
                tess("бекона 70г", 450, 265, 700, 296),
                rapid("24", 550, 300, 742, 458),
                rapid("66", 767, 325, 860, 396),
                rapid("py6/wt", 757, 399, 852, 429, 0.75f),
            ),
        )

        val text = merger.merge(frame)
        assertWithMessage("сводка без копеек Tesseract: $text").that(parser.parse(text)).isNotNull()
        assertThat(parser.parse(text)!!.name).isEqualTo("Паштет «В Три Приёма» со вкусом бекона")
        assertDecimal("цена из запасного источника", parser.parse(text)!!.price, "24.66")
    }

    @Test
    fun threeDigitRublesAtLowerConfidenceThresholdAreUsed() {
        val frame = OcrFrame(
            width = 1000,
            height = 600,
            tokens = listOf(
                tess("Молоко", 380, 250, 550, 290),
                tess("1 кг", 480, 275, 590, 295),
                tess("99", 602, 320, 680, 390),
                rapid("119", 400, 300, 600, 450, 0.65f),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("сводка на границе 3-значного confidence: $text").that(parsed).isNotNull()
        assertDecimal("цена 119 на границе порога", parsed!!.price, "119.99")
    }

    @Test
    fun threeDigitRublesBelowLowerConfidenceThresholdAreIgnored() {
        val frame = OcrFrame(
            width = 1000,
            height = 600,
            tokens = listOf(
                tess("Молоко", 380, 250, 550, 290),
                tess("1 кг", 480, 275, 590, 295),
                tess("99", 602, 320, 680, 390),
                rapid("119", 400, 300, 600, 450, 0.64f),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("порог 0.65 не должен дать цену 119,99: $text")
            .that(text).doesNotContain("119,99")
        assertWithMessage("fallback не должен строить валютную строку: $text")
            .that(text).doesNotContain("₽")
        assertDecimal("цена из fallback", parsed!!.price, "99")
    }

    @Test
    fun rapidCardLabelSelectsItsPriceByHorizontalPosition() {
        val frame = OcrFrame(
            width = 1000,
            height = 600,
            tokens = listOf(
                tess("ПЕЧЕНЬЕ ОВСЯНОЕ", 300, 200, 700, 240),
                rapid("LeHa nO KAPTe", 650, 150, 750, 190, 0.77f),
                // Подпись ближе к 243 по горизонтали, но по 2D — к 270.
                rapid("270", 430, 260, 650, 330),
                rapid("243", 620, 340, 840, 430),
                tess("99", 600, 270, 640, 310),
                tess("50", 780, 360, 820, 400),
                rapid("Bec:200r", 300, 330, 390, 360, 0.9f),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("подпись RapidOCR должна выбрать свою цену: $text").that(parsed).isNotNull()
        assertDecimal("обычная цена", parsed!!.price, "270.99")
        assertDecimal("цена по карте", parsed.priceByCard, "243.50")
        assertDecimal("цена за кг по карте", calculator.calculate(parsed)!!.value, "1217.50")
    }

    @Test
    fun smallDiscountPriceIsKeptRelativeToMainAnchor() {
        val frame = OcrFrame(
            width = 1100,
            height = 600,
            tokens = listOf(
                tess("ПЕЧЕНЬЕ ОВСЯНОЕ", 300, 200, 700, 240),
                rapid("LeHa nO KAPTe", 650, 190, 750, 230, 0.77f),
                // 110 px — меньше глобального порога из-за крупной цифры соседнего ценника,
                // но ≥60% от основной цены 170 px того же ценника.
                rapid("270", 430, 260, 650, 430),
                rapid("243", 620, 300, 840, 410),
                rapid("27", 1400, 250, 1500, 500),
                tess("99", 600, 300, 640, 340),
                tess("50", 790, 320, 830, 360),
                rapid("Bec:200r", 300, 440, 390, 470, 0.9f),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("скидочная цена меньшего размера не должна теряться: $text")
            .that(parsed).isNotNull()
        assertDecimal("обычная цена", parsed!!.price, "270.99")
        assertDecimal("цена по карте", parsed.priceByCard, "243.50")
        assertDecimal("цена за кг по карте", calculator.calculate(parsed)!!.value, "1217.50")
    }

    @Test
    fun rapidQuotedNameWinsOverShortTesseractName() {
        val frame = OcrFrame(
            width = 1000,
            height = 600,
            tokens = listOf(
                tess("ПЕЧЕНЬЕ", 300, 220, 500, 250, 0.65f),
                rapid("NEYEHbE \"OBCAHOE\"", 300, 215, 700, 250, 0.9f),
                tess("200 г", 500, 260, 620, 290),
                rapid("270", 400, 300, 620, 450),
                tess("99", 630, 320, 700, 380),
                rapid("py6/wt", 630, 390, 740, 420, 0.8f),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("транслитерированное имя с кавычками должно выиграть: $text")
            .that(parsed).isNotNull()
        assertWithMessage("имя из RapidOCR").that(parsed!!.name).isEqualTo("ПЕЧЕНЬЕ «ОВСЯНОЕ»")
        assertDecimal("цена", parsed.price, "270.99")
    }

    @Test
    fun lowConfidenceRapidNameIsIgnored() {
        val frame = OcrFrame(
            width = 1000,
            height = 600,
            tokens = listOf(
                tess("ПЕЧЕНЬЕ", 300, 220, 500, 250, 0.65f),
                rapid("NEYEHbE \"OBCAHOE\"", 300, 215, 700, 250, 0.55f),
                tess("200 г", 500, 260, 620, 290),
                rapid("270", 400, 300, 620, 450),
                tess("99", 630, 320, 700, 380),
                rapid("py6/wt", 630, 390, 740, 420, 0.8f),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("имя с низким confidence не должно попасть в сводку: $text")
            .that(text).doesNotContain("ОВСЯНОЕ")
        assertWithMessage("сводка без низкоуверенного имени разбирается: $text")
            .that(parsed).isNotNull()
        assertWithMessage("имя из Tesseract").that(parsed!!.name).isEqualTo("ПЕЧЕНЬЕ")
    }

    @Test
    fun rapidOnlyWeightWithCyrillicUnitIsUsed() {
        val frame = OcrFrame(
            width = 1000,
            height = 600,
            tokens = listOf(
                tess("ПЕЧЕНЬЕ", 300, 220, 700, 250),
                rapid("Bec:200r", 300, 260, 390, 290, 0.9f),
                rapid("270", 400, 300, 620, 450),
                tess("99", 630, 320, 700, 380),
                rapid("py6/wt", 630, 390, 740, 420, 0.8f),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("вес из RapidOCR должен разобраться: $text").that(parsed).isNotNull()
        assertDecimal("вес из RapidOCR", parsed!!.packageAmount, "200")
        assertDecimal("цена", parsed.price, "270.99")
    }

    @Test
    fun reversedDecimalWeightRangeIsNotUsed() {
        val base = case3().frame
        val frame = base.copy(
            tokens = base.tokens.map { token ->
                if ("230-240г" in token.text) {
                    token.copy(text = token.text.replace("230-240г", "240,5-230,5г"))
                } else {
                    token
                }
            },
        )

        val text = merger.merge(frame)

        assertWithMessage("перевёрнутый диапазон не должен стать весом: $text")
            .that(parser.parse(text)).isNull()
    }

    @Test
    fun postnoeAndSauceNoiseAreNotIncludedInName() {
        val base = case1().frame
        // Оставляем одно короткое слово Tesseract, чтобы источником имени стал RapidOCR
        // с кавычками: иначе шум отфильтровался бы вместе со всем Rapid-именем.
        val tokens = base.tokens.filterNot { token ->
            token.source == OcrSource.TESSERACT &&
                ("Биг Ланч" in token.text || "бургиньон" in token.text || "лесными" in token.text)
        } + listOf(
            rapid("постное", 480, 300, 570, 330, 0.9f),
            rapid("томатном соусе", 700, 300, 900, 330, 0.9f),
        )
        val frame = base.copy(tokens = tokens)

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("шум в полосе названия: $text").that(parsed).isNotNull()
        assertWithMessage("имя из RapidOCR без шума: $text")
            .that(parsed!!.name).isEqualTo("«Биг Ланч»")
        assertWithMessage("постное не должно попасть в сводку: $text")
            .that(text).doesNotContain("постное")
        assertWithMessage("соус не должен попасть в сводку: $text")
            .that(text).doesNotContain("томатном")
    }

    @Test
    fun emptyFrameProducesEmptyText() {
        assertThat(merger.merge(OcrFrame(1080, 720, emptyList()))).isEmpty()
    }

    @Test
    fun frameWithOnlyNoiseProducesNoPriceTag() {
        val frame = OcrFrame(
            width = 1080,
            height = 720,
            tokens = listOf(
                tess("21.09.26", 100, 100, 200, 130),
                tess("4600335001176", 100, 140, 300, 170),
                rapid("86665", 100, 180, 200, 210, 0.8f),
            ),
        )

        val text = merger.merge(frame)

        assertWithMessage("шум не должен давать ценник: $text").that(parser.parse(text)).isNull()
    }

    @Test
    fun rublesAtExactConfidenceThresholdAreUsed() {
        val frame = OcrFrame(
            width = 1000,
            height = 600,
            tokens = listOf(
                tess("Молоко", 380, 250, 550, 290),
                tess("1 кг", 480, 275, 590, 295),
                tess("99", 602, 320, 680, 390),
                rapid("49", 400, 300, 600, 450, 0.7f),
            ),
        )

        val text = merger.merge(frame)
        assertWithMessage("сводка на границе confidence: $text").that(parser.parse(text)).isNotNull()
        assertDecimal("цена на границе confidence", parser.parse(text)!!.price, "49.99")
    }

    @Test
    fun rublesBelowCalibratedThresholdAreIgnored() {
        val frame = OcrFrame(
            width = 1000,
            height = 600,
            tokens = listOf(
                tess("Паштет", 380, 250, 550, 290),
                tess("70 г", 450, 275, 560, 296),
                tess("99", 602, 320, 680, 390),
                rapid("49", 400, 300, 600, 450, 0.69f),
            ),
        )

        val text = merger.merge(frame)

        // Порог откалиброван на реальных JPEG: якорь 0.69 не должен собраться с копейками 99.
        assertWithMessage("низкий confidence не должен дать цену 49,99: $text")
            .that(text).doesNotContain("49,99")
        assertWithMessage("без якоря валютная строка не строится: $text")
            .that(text).doesNotContain("₽")
        assertWithMessage("fallback всё равно разбирается: $text").that(parser.parse(text)).isNotNull()
        assertDecimal("цена из fallback", parser.parse(text)!!.price, "99")
    }

    @Test
    fun smallDigitsNearFrameCenterAreNotTreatedAsPriceAnchor() {
        val frame = OcrFrame(
            width = 1000,
            height = 600,
            tokens = listOf(
                tess("Молоко", 400, 200, 600, 230),
                tess("1 кг", 430, 230, 560, 250),
                // Мелкая цифра ближе к центру кадра, чем настоящая цена.
                rapid("12", 480, 290, 540, 320),
                rapid("139", 450, 300, 650, 450, 0.95f),
                tess("99", 660, 320, 740, 390),
                rapid("py6/wt", 650, 400, 760, 430, 0.8f),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("мелкая цифра не должна стать ценой: $text").that(parsed).isNotNull()
        assertDecimal("цена крупного ценника", parsed!!.price, "139.99")
    }

    @Test
    fun decimalWeightRangeWithCommaIsKept() {
        val base = case3().frame
        val frame = base.copy(
            tokens = base.tokens.map { token ->
                if ("230-240г" in token.text) {
                    token.copy(text = token.text.replace("230-240г", "230,5-240,5г"))
                } else {
                    token
                }
            },
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("диапазон с запятой должен попасть в сводку: $text").that(parsed).isNotNull()
        assertDecimal("верхняя граница диапазона", parsed!!.packageAmount, "240.5")
        assertWithMessage("подпись десятичного диапазона").that(parsed.packageAmountLabel)
            .isEqualTo("230,5-240,5 г")
    }

    @Test
    fun noiseInsideAnchorBandIsNotIncludedInName() {
        val base = case1().frame
        val frame = base.copy(
            tokens = base.tokens + listOf(
                tess("Акция", 500, 320, 570, 345),
                tess("Стакан", 500, 322, 580, 347),
            ),
        )

        val text = merger.merge(frame)
        assertWithMessage("сводка с шумом внутри ценника: $text").that(parser.parse(text)).isNotNull()
        assertThat(parser.parse(text)!!.name)
            .isEqualTo("Лапша «Биг Ланч» бургиньон с говядиной и лесными грибами")
    }

    @Test
    fun sideTagKopecksAndUnitAreNotBorrowed() {
        val frame = OcrFrame(
            width = 1080,
            height = 720,
            tokens = listOf(
                tess("Консервы рыбные шпроты в", 494, 216, 875, 255),
                tess("масле 230-240г", 562, 247, 805, 276, 0.94f),
                // Центральный ценник: копейки 99 и шт.
                tess("99", 731, 349, 791, 398),
                rapid("139", 576, 297, 795, 413),
                rapid("py6/ut", 725, 393, 794, 422, 0.79f),
                // Соседний ценник: копейки 88 и кг не должны попасть в центральную сводку.
                rapid("99", 819, 311, 897, 370),
                tess("88", 899, 311, 960, 370),
                rapid("py6./kr", 899, 367, 980, 394, 0.79f),
            ),
        )

        val text = merger.merge(frame)
        assertWithMessage("сводка с соседним ценником: $text").that(text).contains("139,99")
        assertWithMessage("единица центрального ценника: $text").that(text).contains("₽/шт")
        assertWithMessage("копейки соседа не должны попасть в цену: $text").that(text).doesNotContain("139,88")
        assertWithMessage("единица соседа не должна попасть в цену: $text").that(text).doesNotContain("₽/кг")
        assertDecimal("цена центрального ценника", parser.parse(text)!!.price, "139.99")
    }

    @Test
    fun anchorIsNearestToFrameCenterEvenWhenSideTagHasHigherConfidence() {
        val frame = OcrFrame(
            width = 1000,
            height = 600,
            tokens = listOf(
                // Боковой ценник идёт первым и имеет confidence выше центрального.
                rapid("99", 50, 270, 200, 400, 0.99f),
                tess("99", 63, 309, 143, 370),
                rapid("py6/ut", 55, 405, 180, 435, 0.8f),
                rapid("139", 450, 270, 600, 400, 0.91f),
                tess("Консервы рыбные шпроты в", 430, 200, 700, 245),
                tess("масле 230-240г", 480, 240, 620, 275, 0.94f),
                tess("99", 602, 280, 680, 340),
                rapid("py6/uT", 611, 385, 691, 412, 0.79f),
            ),
        )

        val text = merger.merge(frame)
        assertWithMessage("сводка с двумя ценниками: $text").that(parser.parse(text)).isNotNull()
        val parsed = parser.parse(text)!!
        assertThat(parsed.name).isEqualTo("Консервы рыбные шпроты в масле")
        assertDecimal("цена центрального ценника", parsed.price, "139.99")
    }

    @Test
    fun fourDigitRublesBeatSmallerNoiseNumber() {
        val frame = OcrFrame(
            width = 1000,
            height = 600,
            tokens = listOf(
                tess("Торт", 300, 200, 500, 240),
                tess("1700 г", 450, 250, 560, 280),
                rapid("1699", 400, 300, 650, 500, 0.98f),
                rapid("2105", 700, 250, 760, 280, 0.99f),
                tess("99", 660, 320, 720, 380),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("четырёхзначная цена: $text").that(text).contains("1699,99")
        assertWithMessage("мелкое число не должно стать ценой: $text").that(text).doesNotContain("2105")
        assertWithMessage("ценник разобран: $text").that(parsed).isNotNull()
        parsed!!.let {
            assertDecimal("цена", it.price, "1699.99")
            assertDecimal("вес", it.packageAmount, "1700")
            assertThat(it.packageUnit).isEqualTo(WeightUnit.GRAM)
            assertThat(it.name).contains("Торт")
        }
        val unitPrice = calculator.calculate(parsed)
        assertThat(unitPrice).isNotNull()
        assertDecimal("цена за кг", unitPrice!!.value, "999.99")
        assertThat(unitPrice.displayUnit).isEqualTo(UnitPrice.Unit.KILOGRAM)
    }

    @Test
    fun zeroWeightIsSkippedInFavorOfNextCandidate() {
        val frame = OcrFrame(
            width = 1000,
            height = 600,
            tokens = listOf(
                tess("Творог", 300, 200, 500, 240),
                tess("000 г", 450, 250, 560, 280, 0.95f),
                tess("900 г", 450, 290, 560, 320, 0.4f),
                rapid("250", 400, 330, 620, 480, 0.95f),
                tess("99", 630, 350, 700, 420),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("нулевой вес не должен разбираться: $text").that(parsed).isNotNull()
        parsed!!.let {
            assertDecimal("вес из второго кандидата", it.packageAmount, "900")
            assertThat(it.packageUnit).isEqualTo(WeightUnit.GRAM)
            assertThat(it.name).contains("Творог")
            assertDecimal("цена при пропуске нулевого веса", it.price, "250.99")
        }
        assertWithMessage("нули не должны остаться в весе: $text").that(text).doesNotContain("000 г")
        assertDecimal("цена за кг", calculator.calculate(parsed)!!.value, "278.88")
    }

    @Test
    fun fiveDigitPriceIsNotAppendedWithSeparateKopecks() {
        val frame = OcrFrame(
            width = 1000,
            height = 600,
            tokens = listOf(
                rapid("400r", 300, 250, 360, 280, 0.9f),
                rapid("140r", 200, 500, 260, 530, 0.85f),
                rapid("20599", 400, 300, 620, 450, 0.8f),
                tess("99", 630, 320, 700, 390),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("склеенная цена: $text").that(text).contains("205,99 ₽")
        assertWithMessage("копейки не дублируются: $text").that(text).doesNotContain("205,99,99")
        assertWithMessage("рубли не дублируются: $text").that(text).doesNotContain("20599,99")
        assertWithMessage("цена разобрана: $text").that(parsed).isNotNull()
        assertDecimal("цена", parsed!!.price, "205.99")
        assertDecimal("верхний вес", parsed.packageAmount, "400")
    }

    @Test
    fun fiveDigitNoiseDoesNotBecomePrice() {
        val frame = OcrFrame(
            width = 1000,
            height = 600,
            tokens = listOf(
                tess("Торт", 300, 200, 500, 240),
                tess("480 г", 450, 250, 560, 280),
                rapid("299", 400, 300, 650, 500, 0.98f),
                tess("99", 660, 320, 720, 380),
                // Похожий на склеенную цену код ближе к центру кадра, но слишком мелкий для ценника.
                rapid("12345", 480, 290, 560, 350, 0.95f),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("код не должен стать ценой: $text").that(text).doesNotContain("123,45")
        assertWithMessage("настоящая цена сохранена: $text").that(text).contains("299,99")
        assertWithMessage("ценник разобран: $text").that(parsed).isNotNull()
        assertDecimal("цена", parsed!!.price, "299.99")
        assertDecimal("вес", parsed.packageAmount, "480")
    }

    @Test
    fun fourDigitRublesAtLowerConfidenceThresholdAreUsed() {
        val frame = OcrFrame(
            width = 1000,
            height = 600,
            tokens = listOf(
                tess("Торт", 300, 200, 500, 240),
                tess("1700 г", 450, 250, 560, 280),
                rapid("1699", 400, 300, 650, 500, 0.65f),
                tess("99", 660, 320, 720, 380),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("сводка на границе 4-значного confidence: $text").that(parsed).isNotNull()
        assertDecimal("цена 1699 на границе порога", parsed!!.price, "1699.99")
    }

    @Test
    fun fourDigitRublesBelowLowerConfidenceThresholdAreIgnored() {
        val frame = OcrFrame(
            width = 1000,
            height = 600,
            tokens = listOf(
                tess("Торт", 300, 200, 500, 240),
                tess("1700 г", 450, 250, 560, 280),
                rapid("1699", 400, 300, 650, 500, 0.64f),
                tess("99", 660, 320, 720, 380),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("порог 0.65 не должен дать цену 1699,99: $text")
            .that(text).doesNotContain("1699,99")
        assertWithMessage("fallback не должен строить валютную строку: $text")
            .that(text).doesNotContain("₽")
        assertDecimal("цена из fallback", parsed!!.price, "99")
    }

    @Test
    fun combinedPriceAtLowerConfidenceThresholdAreUsed() {
        val frame = OcrFrame(
            width = 1000,
            height = 600,
            tokens = listOf(
                tess("Творог", 300, 200, 500, 240),
                tess("400 г", 450, 250, 560, 280),
                rapid("20599", 400, 300, 620, 450, 0.65f),
                tess("99", 630, 320, 700, 390),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("сводка на границе confidence склеенной цены: $text").that(parsed).isNotNull()
        assertWithMessage("склеенная цена на границе порога: $text").that(text).contains("205,99")
        parsed!!.let {
            assertDecimal("цена", it.price, "205.99")
            assertDecimal("вес", it.packageAmount, "400")
        }
    }

    @Test
    fun combinedPriceBelowLowerConfidenceThresholdAreIgnored() {
        val frame = OcrFrame(
            width = 1000,
            height = 600,
            tokens = listOf(
                tess("Творог", 300, 200, 500, 240),
                tess("400 г", 450, 250, 560, 280),
                rapid("20599", 400, 300, 620, 450, 0.64f),
                tess("99", 630, 320, 700, 390),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("порог 0.65 не должен дать склеенную цену: $text")
            .that(text).doesNotContain("205,99")
        assertDecimal("цена из fallback", parsed!!.price, "99")
        assertDecimal("вес из fallback", parsed.packageAmount, "400")
    }

    @Test
    fun zeroWeightRangeIsSkippedInFavorOfNextCandidate() {
        val frame = OcrFrame(
            width = 1000,
            height = 600,
            tokens = listOf(
                tess("Творог", 300, 200, 500, 240),
                tess("000-500 г", 450, 250, 620, 280, 0.95f),
                tess("900 г", 450, 290, 560, 320, 0.4f),
                rapid("250", 400, 330, 620, 480, 0.95f),
                tess("99", 630, 350, 700, 420),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("нулевой диапазон не должен разбираться: $text").that(parsed).isNotNull()
        assertWithMessage("нули не должны остаться в весе: $text").that(text).doesNotContain("000-500")
        parsed!!.let {
            assertDecimal("вес из второго кандидата", it.packageAmount, "900")
            assertDecimal("цена", it.price, "250.99")
        }
    }

    @Test
    fun garbledRapidNameDoesNotReplaceReadableTesseractName() {
        val frame = OcrFrame(
            width = 1000,
            height = 600,
            tokens = listOf(
                tess("Паштет", 300, 200, 420, 235, 0.96f),
                tess("со вкусом", 430, 200, 560, 235, 0.95f),
                tess("индейки", 570, 200, 700, 235, 0.95f),
                tess("70 г", 500, 250, 580, 280, 0.9f),
                rapid("24", 400, 300, 600, 450, 0.98f),
                tess("99", 610, 320, 670, 380),
                rapid("ГГГГГГГГГГГГ", 300, 180, 700, 240, 0.95f),
                rapid("ЩЩЩЩЩЩЩЩЩЩЩЩ", 310, 210, 710, 260, 0.95f),
                rapid("ЫЫЫЫЫЫЫЫЫЫЫЫ", 320, 240, 720, 280, 0.95f),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("имя Tesseract должно пережить шум RapidOCR: $text")
            .that(text).contains("Паштет со вкусом индейки")
        assertWithMessage("искажённый RapidOCR не должен попасть в имя: $text")
            .that(text).doesNotContain("ГГГГГГГГГГГГ")
        assertWithMessage("ценник разобран: $text").that(parsed).isNotNull()
        parsed!!.let {
            assertThat(it.name).isEqualTo("Паштет со вкусом индейки")
            assertDecimal("вес", it.packageAmount, "70")
            assertDecimal("цена", it.price, "24.99")
        }
        assertDecimal("цена за кг", calculator.calculate(parsed)!!.value, "357.00")
    }

    @Test
    fun rapidKnownPrefixWinsOverReadableTesseractName() {
        val frame = OcrFrame(
            width = 722,
            height = 1280,
            tokens = listOf(
                tess("СЕМЬИ", 223, 467, 313, 487, 0.933f),
                tess("Латте", 322, 469, 391, 489, 0.928f),
                tess("(Россия)", 225, 497, 328, 522, 0.919f),
                tess("480г", 337, 500, 388, 519, 0.919f),
                rapid("TopTBblbOP", 219, 432, 390, 463, 0.752f),
                rapid("CEMbM JaTTe", 221, 461, 397, 494, 0.824f),
                rapid("（Poccmg）480r", 222, 493, 432, 524, 0.823f),
                rapid("299", 302, 586, 438, 652, 0.999f),
                tess("99", 436, 590, 462, 611, 0.913f),
            ),
        )

        val text = merger.merge(frame)
        val parsed = parser.parse(text)

        assertWithMessage("префикс из RapidOCR должен сохраниться: $text").that(text).contains("Торт ВЫБОР")
        assertWithMessage("слово из Tesseract должно остаться: $text").that(text).contains("СЕМЬИ")
        assertWithMessage("цена разобрана: $text").that(parsed).isNotNull()
        assertDecimal("цена", parsed!!.price, "299.99")
    }

    @Test
    fun localRealTagFixturesMatchSharedImageTestCases() {
        val local = listOf(
            case1(), case2(), case3(), case4(), case5(), case6(), case7(),
            case8(), case9(), case10(), case11(), case12(), case13(),
            case14(), case15(), case17(), case18(),
        ).associateBy { it.id }

        assertThat(local.keys).containsExactlyElementsIn(RealPriceTagCases.all.map { it.id })
        RealPriceTagCases.all.forEach { shared ->
            val case = local[shared.id] ?: error("Нет локального кейса ${shared.id}")
            assertThat(case.name).isEqualTo(shared.name)
            assertThat(case.amount).isEqualTo(shared.amount)
            assertThat(case.label).isEqualTo(shared.amountLabel)
            assertThat(case.unit).isEqualTo(shared.packageUnit)
            assertThat(case.price).isEqualTo(shared.price)
            assertThat(case.priceByCard).isEqualTo(shared.priceByCard)
            assertThat(case.unitPrice).isEqualTo(shared.unitPrice)
            assertThat(case.unitPriceUnit).isEqualTo(shared.unitPriceUnit)
        }
    }

    private fun tess(
        text: String,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        confidence: Float = 0.9f,
    ) = OcrToken(text, OcrBox(left, top, right, bottom), confidence, OcrSource.TESSERACT)

    private fun rapid(
        text: String,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        confidence: Float = 1f,
    ) = OcrToken(text, OcrBox(left, top, right, bottom), confidence, OcrSource.RAPID_OCR)
}
