package app.aaps.ui.compose.wizardDialog

import app.aaps.core.interfaces.food.FoodAnalysis
import app.aaps.core.interfaces.food.FoodAnalysisChecks
import app.aaps.core.interfaces.food.FoodAnalysisFailure
import app.aaps.core.interfaces.food.FoodAnalysisResult
import app.aaps.core.interfaces.food.FoodAnalyzer
import app.aaps.core.interfaces.food.FoodConfidence
import app.aaps.core.interfaces.food.FoodItem
import app.aaps.core.interfaces.food.FoodProduct
import app.aaps.core.interfaces.food.FoodProductLookup
import app.aaps.core.interfaces.food.FoodRules
import app.aaps.core.interfaces.food.MAX_BARCODE_DIGITS
import app.aaps.core.interfaces.food.ProductLookupResult
import app.aaps.core.interfaces.food.isProductBarcode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The longest note of a meal made of several foods. */
private const val MAX_MEAL_NOTE = 100

/**
 * What happens in the food sheet, for every dialog that has one. It only builds a proposal: the dialog decides what it
 * does with the numbers after the person confirmed them.
 *
 * @param scope the scope of the dialog's view model
 * @param maxCarbs the carbs limit of the dialog
 */
class FoodSession(
    private val scope: CoroutineScope,
    private val foodAnalyzer: FoodAnalyzer,
    private val foodProductLookup: FoodProductLookup,
    private val maxCarbs: () -> Int
) {

    private val _foodState = MutableStateFlow(WizardFoodState())
    val foodState: StateFlow<WizardFoodState> = _foodState.asStateFlow()

    /** The photos of the meal, at most [FoodAnalysisChecks.MAX_PHOTOS]. Only in memory, only until the answer is there or the sheet is closed. */
    private val foodPhotos = mutableListOf<ByteArray>()
    private var foodJob: Job? = null

    fun openFood() {
        _foodState.value = WizardFoodState(step = FoodStep.INPUT)
    }

    fun closeFood() {
        foodJob?.cancel()
        foodPhotos.clear()
        _foodState.value = WizardFoodState()
    }

    fun updateFoodDescription(value: String) {
        _foodState.update { it.copy(description = value, failure = null) }
    }

    /** Adds a photo of the meal. A photo over the limit is dropped: the buttons are off then, but a late answer of the camera can come. */
    fun addFoodPhoto(bytes: ByteArray) {
        if (foodPhotos.size >= FoodAnalysisChecks.MAX_PHOTOS) return
        foodPhotos.add(bytes)
        _foodState.update { it.copy(photoCount = foodPhotos.size, failure = null) }
    }

    fun removeFoodPhoto(index: Int) {
        if (index !in foodPhotos.indices) return
        foodPhotos.removeAt(index)
        _foodState.update { it.copy(photoCount = foodPhotos.size) }
    }

    /** Asks for the estimate. The numbers go nowhere until the person confirms them in the sheet. */
    fun analyzeFood() {
        val input = _foodState.value
        if (!input.canAnalyze || input.step == FoodStep.LOADING) return
        // No barcode number: the loading step shows a number only while a barcode is looked up.
        _foodState.update { it.copy(step = FoodStep.LOADING, failure = null, barcode = "") }
        foodJob = scope.launch {
            val result = foodAnalyzer.analyze(input.description, foodPhotos.toList())
            // The photos are not needed any more. They were sent, or the request failed and the person can add them again.
            foodPhotos.clear()
            when (result) {
                // The estimate joins the meal. The text is cleared, so a next estimate starts empty.
                is FoodAnalysisResult.Success -> _foodState.update {
                    it.withAdded(result.analysis.items, result.analysis, result.analysis.note)
                        .copy(step = FoodStep.RESULT, photoCount = 0, failure = null, description = "")
                }

                is FoodAnalysisResult.Failure -> _foodState.update { it.copy(step = FoodStep.INPUT, photoCount = 0, failure = result.reason) }
            }
        }
    }

    /** From the meal to the input, to add one more food. The meal so far stays. */
    fun addMoreFood() {
        _foodState.update { it.copy(step = FoodStep.INPUT, failure = null) }
    }

    /** From the input back to the meal, when there is something in it. */
    fun showMeal() {
        _foodState.update { if (it.items.isEmpty()) it else it.copy(step = FoodStep.RESULT, failure = null) }
    }

    /**
     * Takes one food out of the meal, for example after a wrong scan. The totals go down by the numbers of that food, so a
     * carbs number that the person typed is kept. The extended carbs are made again with the fixed rule. When it was the last
     * food, the meal is empty and the person is back at the input. The note is not changed: the person edits it.
     */
    fun removeFoodItem(index: Int) = _foodState.update { state ->
        val old = state.items.getOrNull(index) ?: return@update state
        if (state.items.size == 1) {
            return@update state.copy(
                step = FoodStep.INPUT, items = emptyList(), baseItems = emptyList(), hasAi = false,
                carbs = 0, fat = 0, protein = 0, eCarbs = 0, eCarbsDelayMinutes = 0, eCarbsDurationHours = 0, note = "", reasoning = ""
            )
        }
        state.withTotals(
            items = state.items.toMutableList().also { it.removeAt(index) },
            baseItems = state.baseItems.toMutableList().also { it.removeAt(index) },
            carbsChange = -old.carbs, fatChange = -old.fat, proteinChange = -old.protein
        )
    }

    /** What stays of a meal when the numbers change: the totals move by the difference, the extended carbs follow the rule. */
    private fun WizardFoodState.withTotals(
        items: List<FoodItem>,
        baseItems: List<FoodItem>,
        carbsChange: Int,
        fatChange: Int,
        proteinChange: Int
    ): WizardFoodState {
        val newFat = (fat + fatChange).coerceIn(0, FoodAnalysisChecks.MAX_FAT_PROTEIN)
        val newProtein = (protein + proteinChange).coerceIn(0, FoodAnalysisChecks.MAX_FAT_PROTEIN)
        val extra = FoodRules.extendedCarbs(newFat, newProtein)
        return copy(
            items = items,
            baseItems = baseItems,
            // The limit of the person is applied when the numbers go into the wizard (see applyFood).
            carbs = (carbs + carbsChange).coerceIn(0, FoodAnalysisChecks.MAX_CARBS),
            fat = newFat,
            protein = newProtein,
            eCarbs = extra.grams,
            eCarbsDelayMinutes = extra.delayMinutes,
            eCarbsDurationHours = extra.durationHours
        )
    }

    /**
     * Puts foods into the meal. The first estimate of the model keeps its own numbers, the extended carbs of the model
     * included. After that the totals move by the numbers of the added foods and the extended carbs follow the fixed rule.
     *
     * @param analysis the estimate of the model, or null for a product from the database
     */
    private fun WizardFoodState.withAdded(added: List<FoodItem>, analysis: FoodAnalysis?, addedNote: String): WizardFoodState {
        val joinedNote = listOf(note, addedNote).filter { it.isNotBlank() }.joinToString(", ").take(MAX_MEAL_NOTE)
        val newConfidence = when {
            analysis == null -> if (hasAi) confidence else FoodConfidence.HIGH
            hasAi            -> minOf(confidence, analysis.confidence) // the weakest of the estimates
            else             -> analysis.confidence
        }
        val base = if (items.isEmpty() && analysis != null) {
            copy(
                items = added, baseItems = added, carbs = analysis.carbs, fat = analysis.fat, protein = analysis.protein,
                eCarbs = analysis.eCarbs, eCarbsDelayMinutes = analysis.eCarbsDelayMinutes, eCarbsDurationHours = analysis.eCarbsDurationHours
            )
        } else {
            withTotals(
                items = items + added, baseItems = baseItems + added,
                carbsChange = added.sumOf { it.carbs }, fatChange = added.sumOf { it.fat }, proteinChange = added.sumOf { it.protein }
            )
        }
        return base.copy(
            hasAi = hasAi || analysis != null,
            confidence = newConfidence,
            note = joinedNote,
            reasoning = analysis?.reasoning ?: reasoning
        )
    }

    // --- Barcode of a packaged product ---

    fun startBarcodeScan() {
        _foodState.update { it.copy(step = FoodStep.SCAN, failure = null) }
    }

    /** Back from the camera to the input. */
    fun cancelBarcodeScan() {
        _foodState.update { it.copy(step = FoodStep.INPUT) }
    }

    /**
     * The camera read a code. It reports every frame that shows one, so only the first is taken: after it the step is not
     * [FoodStep.SCAN] any more. Only the digits of the code are sent to the food database.
     */
    fun onBarcodeScanned(code: String) {
        if (_foodState.value.step != FoodStep.SCAN) return
        lookupProduct(code)
    }

    /** What the person types in the barcode field: only digits, as many as a barcode has at most. */
    fun updateBarcodeText(value: String) {
        _foodState.update { it.copy(barcode = value.filter { c -> c in '0'..'9' }.take(MAX_BARCODE_DIGITS), failure = null) }
    }

    /** The person typed the number of the barcode instead of scanning it. */
    fun lookupTypedBarcode() {
        val state = _foodState.value
        if (state.step != FoodStep.INPUT) return
        lookupProduct(state.barcode)
    }

    private fun lookupProduct(code: String) {
        if (!isProductBarcode(code)) return
        // The number stays in the field. When the lookup fails the person sees it, and can correct a digit.
        _foodState.update { it.copy(step = FoodStep.LOADING, failure = null, barcode = code) }
        foodJob = scope.launch {
            when (val result = foodProductLookup.lookup(code)) {
                is ProductLookupResult.Found -> _foodState.update {
                    it.copy(step = FoodStep.PRODUCT, product = result.product, productGrams = result.product.suggestedGrams)
                }

                ProductLookupResult.NotFound -> productFailed(FoodAnalysisFailure.PRODUCT_NOT_FOUND)
                ProductLookupResult.NoNutrition -> productFailed(FoodAnalysisFailure.PRODUCT_NO_NUTRITION)
                ProductLookupResult.Failure -> productFailed(FoodAnalysisFailure.NETWORK)
            }
        }
    }

    private fun productFailed(reason: FoodAnalysisFailure) = _foodState.update { it.copy(step = FoodStep.INPUT, failure = reason) }

    fun updateProductGrams(value: Int) = _foodState.update { it.copy(productGrams = value.coerceIn(1, FoodProduct.MAX_GRAMS)) }

    /**
     * The amount is given: the product with this amount joins the meal.
     *
     * @param scanNext true to open the camera for the next product, false to go to the meal
     */
    fun addProduct(scanNext: Boolean) {
        val food = _foodState.value
        val product = food.product ?: return
        if (food.step != FoodStep.PRODUCT) return
        val a = product.analysisFor(food.productGrams)
        _foodState.update {
            it.withAdded(a.items, null, a.note).copy(step = if (scanNext) FoodStep.SCAN else FoodStep.RESULT, product = null, failure = null, barcode = "")
        }
    }

    /** The product is not wanted (a wrong scan): back to the meal, or to the input when there is no meal yet. */
    fun cancelProduct() {
        _foodState.update { it.copy(step = if (it.items.isEmpty()) FoodStep.INPUT else FoodStep.RESULT, product = null, failure = null) }
    }

    /**
     * The person weighed one food and gives its weight. Its carbs, fat and protein follow in the same proportion, and the
     * totals change by the difference. The extended carbs are made again from the new fat and protein with the fixed rule
     * of [FoodRules], so a number the person typed there is replaced. A food without a known weight cannot be changed.
     */
    fun updateFoodItemGrams(index: Int, grams: Int) = _foodState.update { state ->
        val base = state.baseItems.getOrNull(index) ?: return@update state
        val old = state.items.getOrNull(index) ?: return@update state
        if (base.grams <= 0) return@update state
        val changed = base.withGrams(grams.coerceIn(1, FoodProduct.MAX_GRAMS))
        state.withTotals(
            items = state.items.toMutableList().also { it[index] = changed },
            baseItems = state.baseItems,
            carbsChange = changed.carbs - old.carbs, fatChange = changed.fat - old.fat, proteinChange = changed.protein - old.protein
        )
    }

    fun updateFoodCarbs(value: Int) = _foodState.update { it.copy(carbs = value.coerceIn(0, maxOf(maxCarbs(), 0))) }

    fun updateFoodECarbs(value: Int) = _foodState.update {
        val grams = value.coerceIn(0, FoodAnalysisChecks.MAX_CARBS)
        // Extended carbs need a duration of at least one hour. Without them there is no delay and no duration.
        it.copy(
            eCarbs = grams,
            eCarbsDelayMinutes = if (grams == 0) 0 else it.eCarbsDelayMinutes,
            eCarbsDurationHours = if (grams == 0) 0 else it.eCarbsDurationHours.coerceAtLeast(1)
        )
    }

    fun updateFoodECarbsDelay(value: Int) = _foodState.update { it.copy(eCarbsDelayMinutes = value.coerceIn(0, FoodAnalysisChecks.MAX_DELAY_MINUTES)) }

    fun updateFoodECarbsDuration(value: Int) = _foodState.update { it.copy(eCarbsDurationHours = value.coerceIn(1, FoodAnalysisChecks.MAX_DURATION_HOURS)) }

    fun updateFoodNote(value: String) = _foodState.update { it.copy(note = value) }
}

/** What the person typed in the note field stays. The note of the food is added behind it. */
internal fun mergeNotes(old: String, added: String): String = when {
    added.isEmpty() -> old
    old.isBlank()   -> added
    else            -> "$old, $added"
}
