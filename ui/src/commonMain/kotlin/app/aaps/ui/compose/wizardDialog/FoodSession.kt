package app.aaps.ui.compose.wizardDialog

import app.aaps.core.data.model.FD
import app.aaps.core.data.ue.Action
import app.aaps.core.data.ue.Sources
import app.aaps.core.interfaces.db.PersistenceLayer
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
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The longest note of a meal made of several foods. */
private const val MAX_MEAL_NOTE = 100

/** The longest name of a saved food. */
private const val MAX_FAVORITE_NAME = 100

/** kJ for 1 kcal, for the energy of a saved food. */
private const val KJ_PER_KCAL = 4.184

/**
 * What happens in the food sheet, for every dialog that has one. It only builds a proposal: the dialog decides what it
 * does with the numbers after the person confirmed them.
 *
 * @param scope the scope of the dialog's view model
 * @param eCarbsPercent the part of the fat and protein energy that counts as extended carbs (a setting of the person),
 * see [FoodRules.extendedCarbs]. It is read each time the extended carbs are made
 * @param maxCarbs the carbs limit of the dialog
 */
class FoodSession(
    private val scope: CoroutineScope,
    private val foodAnalyzer: FoodAnalyzer,
    private val foodProductLookup: FoodProductLookup,
    private val persistenceLayer: PersistenceLayer,
    private val aapsLogger: AAPSLogger,
    private val eCarbsPercent: () -> Int,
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
        val extra = FoodRules.extendedCarbs(newFat, newProtein, eCarbsPercent())
        return copy(
            items = items,
            baseItems = baseItems,
            // The limit of the person is applied when the numbers go into the wizard (see applyFood).
            carbs = (carbs + carbsChange).coerceIn(0, FoodAnalysisChecks.MAX_CARBS),
            fat = newFat,
            protein = newProtein,
            eCarbs = extra.grams,
            eCarbsDelayMinutes = extra.delayMinutes,
            eCarbsDurationHours = extra.durationHours,
            favoriteSave = FavoriteSave.NONE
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
            reasoning = analysis?.reasoning ?: reasoning,
            favoriteSave = FavoriteSave.NONE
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
                    it.copy(step = FoodStep.PRODUCT, product = result.product, productGrams = result.product.suggestedGrams, productSource = ProductSource.BARCODE)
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
        val a = product.analysisFor(food.productGrams, eCarbsPercent())
        // A saved food without a weight: the amount is a percent of one portion, not a weight. The food has no weight to change.
        val items = if (food.productSource == ProductSource.FAVORITE_PORTION) a.items.map { it.copy(grams = 0) } else a.items
        // A saved food is not scanned, so there is no camera for the next one.
        val next = if (scanNext && food.productSource == ProductSource.BARCODE) FoodStep.SCAN else FoodStep.RESULT
        _foodState.update {
            it.withAdded(items, null, a.note).copy(step = next, product = null, failure = null, barcode = "")
        }
    }

    /**
     * The product is not wanted (a wrong scan): back to the meal, or to the input when there is no meal yet. A saved food goes
     * back to the list of saved foods, so the person can pick another one.
     */
    fun cancelProduct() {
        _foodState.update {
            val back = when {
                it.productSource != ProductSource.BARCODE -> FoodStep.FAVORITES
                it.items.isEmpty()                        -> FoodStep.INPUT
                else                                      -> FoodStep.RESULT
            }
            it.copy(step = back, product = null, failure = null)
        }
    }

    // --- Saved foods (the food database, the same as in the food management) ---

    /** Shows the list of saved foods. The list is read again each time, so a change in the food management is seen. */
    fun openFavorites() {
        _foodState.update {
            it.copy(
                step = FoodStep.FAVORITES, favoriteQuery = "", favoriteCategory = null, favoriteSubCategory = null,
                favoritesLoaded = false, favoriteError = null, failure = null
            )
        }
        readFavorites()
    }

    /** Reads the saved foods, so the save of a meal can offer the categories that exist already. */
    fun loadFavoriteCategories() = readFavorites()

    private fun readFavorites() {
        foodJob = scope.launch {
            val foods = tryFood("Failed to read the saved foods") { persistenceLayer.getFoods() }
            _foodState.update {
                it.copy(
                    favorites = foods?.map { food -> food.toFavorite() } ?: emptyList(),
                    favoritesLoaded = true,
                    favoriteError = if (foods == null) FavoriteError.LOAD else null
                )
            }
        }
    }

    /** From the list of saved foods back to the input. */
    fun closeFavorites() {
        _foodState.update { it.copy(step = FoodStep.INPUT, favoriteQuery = "", favoriteError = null) }
    }

    fun updateFavoriteQuery(value: String) {
        _foodState.update { it.copy(favoriteQuery = value) }
    }

    /** Filters the list by a category, or shows all with null. The subcategory belongs to the old category, so it goes. */
    fun selectFavoriteCategory(category: String?) {
        _foodState.update { it.copy(favoriteCategory = category, favoriteSubCategory = null) }
    }

    fun selectFavoriteSubCategory(subCategory: String?) {
        _foodState.update { it.copy(favoriteSubCategory = subCategory) }
    }

    /**
     * The person picked a saved food. It goes to the same amount step as a product of a barcode. A food with a weight in grams
     * is given in grams, the first proposal is its portion. Any other food is given in percent of one portion.
     */
    fun pickFavorite(favorite: FoodFavorite) {
        if (_foodState.value.step != FoodStep.FAVORITES) return
        val product = favorite.toProduct()
        _foodState.update {
            it.copy(
                step = FoodStep.PRODUCT,
                product = product,
                productGrams = product.suggestedGrams,
                productSource = if (favorite.inGrams) ProductSource.FAVORITE_GRAMS else ProductSource.FAVORITE_PORTION
            )
        }
    }

    /**
     * Deletes a saved food. It is marked as not valid in the database, like a delete in the food management, so the delete
     * also goes to Nightscout. The person confirmed it before.
     */
    fun deleteFavorite(favorite: FoodFavorite) {
        _foodState.update { it.copy(favoriteError = null) }
        scope.launch {
            val deleted = tryFood("Failed to delete the saved food ${favorite.id}") {
                persistenceLayer.invalidateFood(favorite.id, Action.FOOD_REMOVED, Sources.Food)
            } != null
            _foodState.update { state ->
                if (deleted) state.copy(favorites = state.favorites.filter { it.id != favorite.id })
                else state.copy(favoriteError = FavoriteError.DELETE)
            }
        }
    }

    /**
     * Saves the meal as one food in the food database: the totals of carbs, fat and protein, which the person may have
     * changed. When every food of the meal has a weight, the portion is the weight of the meal in grams. Else the portion is
     * one [portionUnit]. The extended carbs are not saved: they are made again from fat and protein when the food is used.
     *
     * @param portionUnit the word for one portion, in the language of the person, for a meal without a known weight
     */
    fun saveFavorite(name: String, category: String, subCategory: String, portionUnit: String) {
        val state = _foodState.value
        val cleanName = name.trim().take(MAX_FAVORITE_NAME)
        if (state.step != FoodStep.RESULT || state.items.isEmpty() || cleanName.isEmpty()) return
        val weighed = state.items.all { it.grams > 0 }
        val kcal = 4 * state.carbs + 9 * state.fat + 4 * state.protein
        val food = FD(
            name = cleanName,
            category = category.trim().ifEmpty { null },
            subCategory = subCategory.trim().ifEmpty { null },
            portion = if (weighed) state.items.sumOf { it.grams }.toDouble() else 1.0,
            unit = if (weighed) FoodFavorite.GRAMS else portionUnit,
            carbs = state.carbs,
            fat = state.fat,
            protein = state.protein,
            energy = (kcal * KJ_PER_KCAL).roundToInt()
        )
        scope.launch {
            val saved = tryFood("Failed to save the meal as a food") { persistenceLayer.insertOrUpdateFood(food) } != null
            _foodState.update { it.copy(favoriteSave = if (saved) FavoriteSave.SAVED else FavoriteSave.FAILED) }
        }
    }

    /**
     * Runs a call to the food database. A failure is written to the log and gives null, so the sheet can tell the person.
     * A cancel (the sheet was closed) is not a failure and is passed on.
     */
    private suspend fun <T> tryFood(what: String, block: suspend () -> T): T? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            aapsLogger.error(LTag.UI, what, e)
            null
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

    fun updateFoodCarbs(value: Int) = _foodState.update { it.copy(carbs = value.coerceIn(0, maxOf(maxCarbs(), 0)), favoriteSave = FavoriteSave.NONE) }

    /**
     * The person gives the extended carbs by hand. The duration follows the grams with the rule of [FoodRules.durationHoursFor],
     * so a duration that the person set before is replaced. To keep a duration of their own, they change it after the grams.
     * The delay does not depend on the grams. It stays, and when the extended carbs start from zero it is the default.
     */
    fun updateFoodECarbs(value: Int) = _foodState.update {
        val grams = value.coerceIn(0, FoodAnalysisChecks.MAX_CARBS)
        // Extended carbs need a duration of at least one hour. Without them there is no delay and no duration.
        it.copy(
            eCarbs = grams,
            eCarbsDelayMinutes = when {
                grams == 0     -> 0
                it.eCarbs == 0 -> FoodRules.DELAY_MINUTES
                else           -> it.eCarbsDelayMinutes
            },
            eCarbsDurationHours = if (grams == 0) 0 else FoodRules.durationHoursFor(grams)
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

private fun FD.toFavorite() = FoodFavorite(
    id = id,
    name = name,
    category = category,
    portion = portion,
    unit = unit,
    carbs = carbs,
    fat = fat ?: 0,
    protein = protein ?: 0,
    subCategory = subCategory
)

/**
 * The saved food as a product, so the amount step of a barcode can be used. With a weight in grams the values are for
 * 100 g. Without one, "100" is one whole portion, so the amount is in percent of a portion.
 */
internal fun FoodFavorite.toProduct(): FoodProduct =
    if (inGrams) FoodProduct(
        name = name,
        carbsPer100g = carbs * 100.0 / portion,
        fatPer100g = fat * 100.0 / portion,
        proteinPer100g = protein * 100.0 / portion,
        packageGrams = null,
        servingGrams = portion.roundToInt().coerceIn(1, FoodProduct.MAX_GRAMS)
    )
    else FoodProduct(
        name = name,
        carbsPer100g = carbs.toDouble(),
        fatPer100g = fat.toDouble(),
        proteinPer100g = protein.toDouble(),
        packageGrams = null,
        servingGrams = 100
    )
