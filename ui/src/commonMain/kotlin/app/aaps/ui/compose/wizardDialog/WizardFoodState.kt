package app.aaps.ui.compose.wizardDialog

import androidx.compose.runtime.Immutable
import app.aaps.core.interfaces.food.FoodAnalysisFailure
import app.aaps.core.interfaces.food.FoodConfidence
import app.aaps.core.interfaces.food.FoodItem
import app.aaps.core.interfaces.food.FoodProduct
import app.aaps.core.interfaces.food.FoodRules
import kotlin.math.roundToInt

/** The steps of the food dialog. */
enum class FoodStep {
    /** Not shown. */
    HIDDEN,
    /** The person describes the meal or adds a photo, or chooses to scan a barcode. */
    INPUT,
    /** The camera looks for the barcode of a product. */
    SCAN,
    /** Waiting for the answer. */
    LOADING,
    /** A product was found. The person gives the amount. */
    PRODUCT,
    /** The list of saved foods. The person picks one or deletes one. */
    FAVORITES,
    /** The proposal. The person can change every number. */
    RESULT
}

/** Where the product of the [FoodStep.PRODUCT] step comes from, and in which unit its amount is given. */
enum class ProductSource {

    /** A barcode. The amount is in grams. */
    BARCODE,

    /** A saved food with a weight in grams. The amount is in grams. */
    FAVORITE_GRAMS,

    /** A saved food without a weight (a piece, a portion). The amount is in percent of one portion. */
    FAVORITE_PORTION
}

/** What happened to the last "save as favorite" of this meal. */
enum class FavoriteSave { NONE, SAVED, FAILED }

/** A call to the food database for the list of saved foods failed. */
enum class FavoriteError { LOAD, DELETE }

/**
 * A food of the food database, as the list of saved foods shows it.
 *
 * @param portion the common portion in [unit], for example 250 for 250 g
 */
@Immutable
data class FoodFavorite(
    val id: Long,
    val name: String,
    val category: String?,
    val portion: Double,
    val unit: String,
    val carbs: Int,
    val fat: Int,
    val protein: Int,
    val subCategory: String? = null
) {

    /** The amount can be given in grams. Other units (pieces, ml, portions) are given in percent of one portion. */
    val inGrams: Boolean get() = unit.trim().equals(GRAMS, ignoreCase = true) && portion > 0

    companion object {

        const val GRAMS = "g"
    }
}

/**
 * The state of the food dialog. The photo is not here: it is only held in memory by the ViewModel while it is needed.
 *
 * The numbers of the proposal are editable. They are only used in the wizard after the person confirmed them.
 */
@Immutable
data class WizardFoodState(
    val step: FoodStep = FoodStep.HIDDEN,
    val description: String = "",
    /** How many photos are added, none to [app.aaps.core.interfaces.food.FoodAnalysisChecks.MAX_PHOTOS]. */
    val photoCount: Int = 0,
    /** Why the last request did not give a proposal. Null when there was no problem. */
    val failure: FoodAnalysisFailure? = null,

    // A product from a barcode
    /** The digits of the barcode: what the person typed, or what the camera read. Shown while the product is looked up and in the error. */
    val barcode: String = "",
    val product: FoodProduct? = null,
    val productGrams: Int = 0,
    val productSource: ProductSource = ProductSource.BARCODE,

    // Saved foods (the food database)
    val favorites: List<FoodFavorite> = emptyList(),
    /** The list was read from the database. Before that, an empty list does not mean "no saved foods". */
    val favoritesLoaded: Boolean = false,
    val favoriteQuery: String = "",
    /** The category the list is filtered by, or null for all. */
    val favoriteCategory: String? = null,
    /** The subcategory inside [favoriteCategory], or null for all. */
    val favoriteSubCategory: String? = null,
    val favoriteSave: FavoriteSave = FavoriteSave.NONE,
    /** Why the list of saved foods could not be read or a food could not be deleted. Null when there was no problem. */
    val favoriteError: FavoriteError? = null,

    /** The meal has a part that a model estimated. A meal of products only has numbers from the database. */
    val hasAi: Boolean = false,

    // The proposal
    val items: List<FoodItem> = emptyList(),
    /** The items as the model gave them. A changed weight is always counted from these, so many small changes do not add up rounding errors. */
    val baseItems: List<FoodItem> = emptyList(),
    val carbs: Int = 0,
    val fat: Int = 0,
    val protein: Int = 0,
    val eCarbs: Int = 0,
    val eCarbsDelayMinutes: Int = 0,
    val eCarbsDurationHours: Int = 0,
    val confidence: FoodConfidence = FoodConfidence.LOW,
    val note: String = "",
    val reasoning: String = ""
) {

    val canAnalyze: Boolean get() = description.isNotBlank() || photoCount > 0

    /**
     * How much of the energy of the fat and protein the extended carbs cover now, in percent. It follows the number of
     * extended carbs, also when the person changes it by hand. 100 is the full Warsaw method (10 g of carbs for 100 kcal).
     * Null when there is too little fat and protein for extended carbs (see [FoodRules.MIN_FAT_PROTEIN_GRAMS]).
     */
    val eCarbsEffectivePercent: Int?
        get() {
            val kcal = 9 * fat + 4 * protein
            if (fat + protein < FoodRules.MIN_FAT_PROTEIN_GRAMS || kcal <= 0) return null
            return (eCarbs * 1000.0 / kcal).roundToInt()
        }

    /** The categories of the saved foods, to filter the list and to pick one when a meal is saved. */
    val favoriteCategories: List<String>
        get() = favorites.mapNotNull { it.category }.filter { it.isNotBlank() }.distinct().sorted()

    /**
     * The category filter that is in use. Null also when no food has the chosen category any more (the last one was
     * deleted), so the list is not empty with no chip left to switch the filter off.
     */
    val activeFavoriteCategory: String?
        get() = favoriteCategory?.takeIf { it in favoriteCategories }

    /** The subcategory filter that is in use. Only inside a category, as in the food management. */
    val activeFavoriteSubCategory: String?
        get() = activeFavoriteCategory?.let { category -> favoriteSubCategory?.takeIf { it in subCategoriesOf(category) } }

    /** The subcategories of the foods of [category], or of all foods when [category] is blank. */
    fun subCategoriesOf(category: String): List<String> =
        favorites.filter { category.isBlank() || it.category == category.trim() }
            .mapNotNull { it.subCategory }.filter { it.isNotBlank() }.distinct().sorted()

    /** The saved foods of the chosen category and subcategory whose name, category or subcategory contains the search text. */
    val shownFavorites: List<FoodFavorite>
        get() {
            val category = activeFavoriteCategory
            val subCategory = activeFavoriteSubCategory
            val query = favoriteQuery.trim()
            return favorites.filter { food ->
                (category == null || food.category == category) &&
                    (subCategory == null || food.subCategory == subCategory) &&
                    (query.isEmpty() || listOfNotNull(food.name, food.category, food.subCategory).any { it.contains(query, ignoreCase = true) })
            }
        }
}
