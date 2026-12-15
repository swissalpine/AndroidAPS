package app.aaps.ui.compose.wizardDialog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaps.core.interfaces.InterfacesStrings
import app.aaps.core.interfaces.food.FoodAnalysisChecks
import app.aaps.core.interfaces.food.FoodAnalysisFailure
import app.aaps.core.interfaces.food.FoodConfidence
import app.aaps.core.interfaces.food.FoodProduct
import app.aaps.core.interfaces.food.isProductBarcode
import app.aaps.core.interfaces.navigation.ElementType
import app.aaps.core.keys.interfaces.TextRef
import app.aaps.core.ui.CoreUiStrings
import app.aaps.core.ui.compose.AapsSpacing
import app.aaps.core.ui.compose.BarcodeScanner
import app.aaps.core.ui.compose.dialogs.OkCancelDialog
import app.aaps.core.ui.compose.FoodPhotoLauncher
import app.aaps.core.ui.compose.NumberInputRow
import app.aaps.core.ui.compose.icons.IcBarcode
import app.aaps.core.ui.compose.navigation.color
import app.aaps.core.ui.compose.rememberFoodPhotoLauncher
import app.aaps.core.ui.compose.stringResource
import app.aaps.ui.UiStrings
import kotlin.math.roundToInt

/**
 * What the sheet can do, and what the person did in it. One object, so the sheet does not take twenty functions.
 */
internal class WizardFoodActions(
    val onDescriptionChange: (String) -> Unit,
    val onRemovePhoto: (index: Int) -> Unit,
    val onEstimate: () -> Unit,
    val onScan: () -> Unit,
    val onScanCancel: () -> Unit,
    val onBarcode: (String) -> Unit,
    val onBarcodeTextChange: (String) -> Unit,
    val onBarcodeLookup: () -> Unit,
    val onItemGramsChange: (index: Int, grams: Int) -> Unit,
    val onProductGramsChange: (Int) -> Unit,
    val onProductAdd: (scanNext: Boolean) -> Unit,
    val onProductCancel: () -> Unit,
    val onItemRemove: (index: Int) -> Unit,
    val onAddMore: () -> Unit,
    val onShowMeal: () -> Unit,
    val onCarbsChange: (Int) -> Unit,
    val onECarbsChange: (Int) -> Unit,
    val onDelayChange: (Int) -> Unit,
    val onDurationChange: (Int) -> Unit,
    val onNoteChange: (String) -> Unit,
    val onFavorites: () -> Unit,
    val onFavoritesClose: () -> Unit,
    val onFavoriteQueryChange: (String) -> Unit,
    val onFavoriteCategory: (String?) -> Unit,
    val onFavoriteSubCategory: (String?) -> Unit,
    val onFavoritePick: (FoodFavorite) -> Unit,
    val onFavoriteDelete: (FoodFavorite) -> Unit,
    val onFavoriteSaveStart: () -> Unit,
    val onFavoriteSave: (name: String, category: String, subCategory: String, portionUnit: String) -> Unit,
    val onUse: () -> Unit,
    val onDismiss: () -> Unit
)

/**
 * The food sheet of a dialog, shown while [session] has a step. It is always part of the dialog, also when the sheet is
 * closed, so the photo of the camera app has a place to come back to.
 *
 * @param onUse the person confirmed the numbers
 */
@Composable
internal fun FoodSheetHost(
    session: FoodSession,
    maxCarbs: Int,
    aiAvailable: Boolean,
    barcodeAvailable: Boolean,
    onUse: () -> Unit
) {
    val state by session.foodState.collectAsStateWithLifecycle()
    val photo = rememberFoodPhotoLauncher(session::addFoodPhoto)
    if (state.step == FoodStep.HIDDEN) return
    val actions = remember(session, onUse) {
        WizardFoodActions(
            onDescriptionChange = session::updateFoodDescription,
            onRemovePhoto = session::removeFoodPhoto,
            onEstimate = session::analyzeFood,
            onScan = session::startBarcodeScan,
            onScanCancel = session::cancelBarcodeScan,
            onBarcode = session::onBarcodeScanned,
            onBarcodeTextChange = session::updateBarcodeText,
            onBarcodeLookup = session::lookupTypedBarcode,
            onItemGramsChange = session::updateFoodItemGrams,
            onProductGramsChange = session::updateProductGrams,
            onProductAdd = session::addProduct,
            onProductCancel = session::cancelProduct,
            onItemRemove = session::removeFoodItem,
            onAddMore = session::addMoreFood,
            onShowMeal = session::showMeal,
            onCarbsChange = session::updateFoodCarbs,
            onECarbsChange = session::updateFoodECarbs,
            onDelayChange = session::updateFoodECarbsDelay,
            onDurationChange = session::updateFoodECarbsDuration,
            onNoteChange = session::updateFoodNote,
            onFavorites = session::openFavorites,
            onFavoritesClose = session::closeFavorites,
            onFavoriteQueryChange = session::updateFavoriteQuery,
            onFavoriteCategory = session::selectFavoriteCategory,
            onFavoriteSubCategory = session::selectFavoriteSubCategory,
            onFavoritePick = session::pickFavorite,
            onFavoriteDelete = session::deleteFavorite,
            onFavoriteSaveStart = session::loadFavoriteCategories,
            onFavoriteSave = session::saveFavorite,
            onUse = onUse,
            onDismiss = session::closeFood
        )
    }
    WizardFoodSheet(
        state = state,
        maxCarbs = maxCarbs,
        photo = photo,
        aiAvailable = aiAvailable,
        barcodeAvailable = barcodeAvailable,
        actions = actions
    )
}

/** The button that opens the food sheet. */
@Composable
internal fun FoodButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        // Black text: white is hard to read on the carbs orange
        colors = ButtonDefaults.buttonColors(containerColor = ElementType.CARBS.color(), contentColor = Color.Black),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
    ) {
        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(UiStrings.wizard_food_button), modifier = Modifier.padding(start = 8.dp))
    }
}

/**
 * The extended carbs of a food estimate, so the person sees them before the confirmation, with a button that removes them.
 *
 * @param startMinutes minutes from now until the eCarbs start
 */
@Composable
internal fun FoodECarbsRow(eCarbs: FoodECarbs, startMinutes: Int, onRemove: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(InterfacesStrings.wizard_ecarbs, eCarbs.grams, eCarbs.durationHours, startMinutes),
            style = MaterialTheme.typography.bodyMedium,
            color = ElementType.CARBS.color(),
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onRemove) {
            Text(stringResource(UiStrings.wizard_food_remove_item))
        }
    }
}

/**
 * The dialog that estimates a meal. The person describes the meal, adds a photo or scans the barcode of a product, then checks
 * and changes the proposal. Nothing goes into the dialog behind it until the person taps the button of the last step.
 *
 * @param photo how to take or pick a photo, or null where that is not possible
 * @param aiAvailable the AI can estimate a meal (an API key is saved)
 * @param barcodeAvailable the camera can scan a barcode
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WizardFoodSheet(
    state: WizardFoodState,
    maxCarbs: Int,
    photo: FoodPhotoLauncher?,
    aiAvailable: Boolean,
    barcodeAvailable: Boolean,
    actions: WizardFoodActions
) {
    ModalBottomSheet(
        onDismissRequest = actions.onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        // Lighter than the wizard behind it, so the two can be told apart, also with the dark theme.
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // The icon and its colour are those of the button that opens this sheet.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = ElementType.CARBS.color())
                Text(
                    text = stringResource(UiStrings.wizard_food_title),
                    style = MaterialTheme.typography.titleLarge
                )
            }
            when (state.step) {
                FoodStep.INPUT     -> FoodInput(state, photo, aiAvailable, barcodeAvailable, actions)
                FoodStep.SCAN      -> FoodScan(actions)
                FoodStep.LOADING   -> FoodLoading(state.barcode)
                FoodStep.PRODUCT   -> FoodProductStep(state, actions)
                FoodStep.FAVORITES -> FoodFavorites(state, actions)
                FoodStep.RESULT    -> FoodResult(state, maxCarbs, actions)
                FoodStep.HIDDEN    -> Unit
            }
        }
    }
}

@Composable
private fun FoodInput(
    state: WizardFoodState,
    photo: FoodPhotoLauncher?,
    aiAvailable: Boolean,
    barcodeAvailable: Boolean,
    actions: WizardFoodActions
) {
    // A meal that is being put together: say what is in it, and the way back to it.
    if (state.items.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(UiStrings.wizard_food_meal_so_far, state.items.size, state.carbs),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = actions.onShowMeal) { Text(stringResource(UiStrings.wizard_food_show_meal)) }
        }
    }
    if (aiAvailable) {
        TextField(
            value = state.description,
            onValueChange = actions.onDescriptionChange,
            label = { Text(stringResource(UiStrings.wizard_food_description_label)) },
            supportingText = { Text(stringResource(UiStrings.wizard_food_description_example)) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            maxLines = 5
        )
        if (photo != null) {
            // Up to two photos of the same meal, for example from above and from the side.
            val canAddPhoto = state.photoCount < FoodAnalysisChecks.MAX_PHOTOS
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = photo.takePhoto, enabled = canAddPhoto, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(UiStrings.wizard_food_take_photo), modifier = Modifier.padding(start = 8.dp))
                }
                OutlinedButton(onClick = photo.pickPhoto, enabled = canAddPhoto, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(UiStrings.wizard_food_pick_photo), modifier = Modifier.padding(start = 8.dp))
                }
            }
            Text(
                text = stringResource(UiStrings.wizard_food_photo_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            for (index in 0 until state.photoCount) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(UiStrings.wizard_food_photo_added, index + 1),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { actions.onRemovePhoto(index) }) {
                        Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(stringResource(UiStrings.wizard_food_remove_photo), modifier = Modifier.padding(start = 4.dp))
                    }
                }
            }
        }
    }
    state.failure?.let {
        // The error of a product names the number that was looked up, so a wrong scan can be seen.
        val text = when (it) {
            FoodAnalysisFailure.PRODUCT_NOT_FOUND,
            FoodAnalysisFailure.PRODUCT_NO_NUTRITION -> stringResource(it.message(), state.barcode)

            else                                     -> stringResource(it.message())
        }
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    }
    if (aiAvailable) {
        Text(
            text = stringResource(UiStrings.wizard_food_privacy),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(onClick = actions.onEstimate, enabled = state.canAnalyze, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(UiStrings.wizard_food_estimate), modifier = Modifier.padding(start = 8.dp))
        }
    }
    if (barcodeAvailable) {
        OutlinedButton(onClick = actions.onScan, modifier = Modifier.fillMaxWidth()) {
            Icon(IcBarcode, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(UiStrings.wizard_food_scan), modifier = Modifier.padding(start = 8.dp))
        }
        // The number under the barcode, when the camera cannot read it. A number that was looked up and not found stays here.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextField(
                value = state.barcode,
                onValueChange = actions.onBarcodeTextChange,
                label = { Text(stringResource(UiStrings.wizard_food_barcode_number)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            Button(onClick = actions.onBarcodeLookup, enabled = isProductBarcode(state.barcode)) {
                Text(stringResource(UiStrings.wizard_food_barcode_lookup))
            }
        }
        Text(
            text = stringResource(UiStrings.wizard_food_barcode_privacy),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    // Saved foods need no AI and no camera, so the button is always there.
    OutlinedButton(onClick = actions.onFavorites, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(UiStrings.wizard_food_favorites), modifier = Modifier.padding(start = 8.dp))
    }
}

/** The saved foods of the food database, with a search field. A tap on a food gives its amount, the bin deletes it. */
@Composable
private fun FoodFavorites(state: WizardFoodState, actions: WizardFoodActions) {
    var toDelete by remember { mutableStateOf<FoodFavorite?>(null) }
    TextField(
        value = state.favoriteQuery,
        onValueChange = actions.onFavoriteQueryChange,
        label = { Text(stringResource(CoreUiStrings.search)) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    state.favoriteError?.let {
        Text(
            text = stringResource(
                when (it) {
                    FavoriteError.LOAD   -> UiStrings.wizard_food_favorites_load_failed
                    FavoriteError.DELETE -> UiStrings.wizard_food_favorite_delete_failed
                }
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
        )
    }
    val category = state.activeFavoriteCategory
    ChoiceChips(state.favoriteCategories, category) { actions.onFavoriteCategory(if (category == it) null else it) }
    if (category != null) {
        val subCategory = state.activeFavoriteSubCategory
        ChoiceChips(state.subCategoriesOf(category), subCategory) { actions.onFavoriteSubCategory(if (subCategory == it) null else it) }
    }
    val shown = state.shownFavorites
    when {
        !state.favoritesLoaded -> Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
        state.favorites.isEmpty() -> if (state.favoriteError != FavoriteError.LOAD) Text(
            text = stringResource(UiStrings.wizard_food_favorites_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        else -> Column {
            shown.forEachIndexed { index, favorite ->
                if (index > 0) HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { actions.onFavoritePick(favorite) }
                            .padding(vertical = 8.dp)
                    ) {
                        Text(text = favorite.name, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = stringResource(
                                UiStrings.wizard_food_favorite_line,
                                formatPortion(favorite.portion), favorite.unit, favorite.carbs, favorite.fat, favorite.protein
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { toDelete = favorite }) {
                        Icon(Icons.Filled.Delete, contentDescription = stringResource(CoreUiStrings.delete))
                    }
                }
            }
        }
    }
    OutlinedButton(onClick = actions.onFavoritesClose, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(CoreUiStrings.cancel))
    }
    toDelete?.let { favorite ->
        OkCancelDialog(
            title = stringResource(UiStrings.wizard_food_favorite_delete_title),
            message = stringResource(UiStrings.wizard_food_favorite_delete_message, favorite.name),
            icon = Icons.Filled.Delete,
            onConfirm = {
                actions.onFavoriteDelete(favorite)
                toDelete = null
            },
            onDismiss = { toDelete = null }
        )
    }
}

/** A row of chips to pick one of [values]. Nothing is shown when there are none. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceChips(values: List<String>, selected: String?, onClick: (String) -> Unit) {
    if (values.isEmpty()) return
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(AapsSpacing.medium)
    ) {
        values.forEach { value ->
            FilterChip(
                selected = selected == value,
                onClick = { onClick(value) },
                label = { Text(value) }
            )
        }
    }
}

/** A portion without needless decimals: 250 and not 250.0, but 0.5 stays. */
private fun formatPortion(portion: Double): String =
    if (portion == portion.roundToInt().toDouble()) portion.roundToInt().toString() else ((portion * 10).roundToInt() / 10.0).toString()

@Composable
private fun FoodScan(actions: WizardFoodActions) {
    Text(
        text = stringResource(UiStrings.wizard_food_scan_hint),
        style = MaterialTheme.typography.bodyMedium
    )
    BarcodeScanner(
        onScanned = actions.onBarcode,
        modifier = Modifier
            .fillMaxWidth()
            .height(320.dp)
            .clip(RoundedCornerShape(12.dp))
    )
    OutlinedButton(onClick = actions.onScanCancel, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(CoreUiStrings.cancel))
    }
}

@Composable
private fun FoodLoading(barcode: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator()
        // A barcode is being looked up: show its number. The meal estimate has none.
        Text(if (barcode.isEmpty()) stringResource(UiStrings.wizard_food_loading) else stringResource(UiStrings.wizard_food_loading_barcode, barcode))
    }
}

/** A product was found: its name, its values for 100 g and the amount the person eats. */
@Composable
private fun FoodProductStep(state: WizardFoodState, actions: WizardFoodActions) {
    val product = state.product ?: return
    Text(
        text = product.name.ifBlank { stringResource(UiStrings.wizard_food_product_unnamed) },
        style = MaterialTheme.typography.titleMedium
    )
    // A saved food without a weight is given in percent of one portion. Its values are those of one portion.
    val perPortion = state.productSource == ProductSource.FAVORITE_PORTION
    Text(
        text = stringResource(
            if (perPortion) UiStrings.wizard_food_favorite_per_portion else UiStrings.wizard_food_product_per_100g,
            product.carbsPer100g, product.fatPer100g, product.proteinPer100g
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    NumberInputRow(
        labelRef = if (perPortion) UiStrings.wizard_food_favorite_amount_percent else UiStrings.wizard_food_product_amount,
        value = state.productGrams.toDouble(),
        onValueChange = { actions.onProductGramsChange(it.toInt()) },
        valueRange = 1.0..FoodProduct.MAX_GRAMS.toDouble(),
        step = 10.0,
        unitLabel = TextRef.Literal(if (perPortion) "%" else "g")
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        // Only a barcode has a next product to scan.
        if (state.productSource == ProductSource.BARCODE) {
            OutlinedButton(onClick = { actions.onProductAdd(true) }, modifier = Modifier.weight(1f)) {
                Text(stringResource(UiStrings.wizard_food_product_add_scan))
            }
        }
        Button(onClick = { actions.onProductAdd(false) }, modifier = Modifier.weight(1f)) {
            Text(stringResource(UiStrings.wizard_food_product_add_done))
        }
    }
    TextButton(onClick = actions.onProductCancel, modifier = Modifier.fillMaxWidth()) { Text(stringResource(CoreUiStrings.cancel)) }
}

@Composable
private fun FoodResult(state: WizardFoodState, maxCarbs: Int, actions: WizardFoodActions) {
    Text(
        text = stringResource(if (state.hasAi) UiStrings.wizard_food_warning else UiStrings.wizard_food_warning_product),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.error
    )
    // A meal of products only has no confidence: its numbers are not a guess of a model.
    if (state.hasAi) {
        Text(
            text = stringResource(UiStrings.wizard_food_confidence, stringResource(state.confidence.label())),
            style = MaterialTheme.typography.bodyMedium,
            color = if (state.confidence == FoodConfidence.LOW) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    state.items.forEachIndexed { index, item ->
        val name = item.name.ifBlank { stringResource(UiStrings.wizard_food_product_unnamed) }
        if (item.grams > 0) {
            // The weight can be corrected, for example after weighing the food. Carbs, fat and protein follow.
            NumberInputRow(
                labelRef = TextRef.Literal(name),
                value = item.grams.toDouble(),
                onValueChange = { actions.onItemGramsChange(index, it.toInt()) },
                valueRange = 1.0..FoodProduct.MAX_GRAMS.toDouble(),
                step = 5.0,
                unitLabel = TextRef.Literal("g")
            )
        }
        // A wrong food (for example a wrong scan) can be taken out of the meal.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (item.grams > 0) stringResource(UiStrings.wizard_food_item_carbs, item.carbs)
                else stringResource(UiStrings.wizard_food_item_without_weight, name, item.carbs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { actions.onItemRemove(index) }) {
                Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(UiStrings.wizard_food_remove_item), modifier = Modifier.padding(start = 4.dp))
            }
        }
    }
    if (state.reasoning.isNotBlank()) {
        Text(text = state.reasoning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    NumberInputRow(
        labelRef = InterfacesStrings.carbs,
        value = state.carbs.toDouble(),
        onValueChange = { actions.onCarbsChange(it.toInt()) },
        valueRange = 0.0..maxCarbs.toDouble(),
        step = 1.0,
        unitLabel = TextRef.Literal("g")
    )
    // Fat and protein are only shown. They have already been turned into the extra carbs below.
    Text(text = stringResource(UiStrings.wizard_food_fat, state.fat), style = MaterialTheme.typography.bodyMedium)
    Text(text = stringResource(UiStrings.wizard_food_protein, state.protein), style = MaterialTheme.typography.bodyMedium)
    NumberInputRow(
        labelRef = UiStrings.wizard_food_ecarbs,
        value = state.eCarbs.toDouble(),
        onValueChange = { actions.onECarbsChange(it.toInt()) },
        valueRange = 0.0..FoodAnalysisChecks.MAX_CARBS.toDouble(),
        step = 1.0,
        unitLabel = TextRef.Literal("g")
    )
    state.eCarbsEffectivePercent?.let { percent ->
        Text(
            text = stringResource(UiStrings.wizard_food_ecarbs_percent, percent),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    if (state.eCarbs > 0) {
        NumberInputRow(
            labelRef = UiStrings.wizard_food_ecarbs_delay,
            value = state.eCarbsDelayMinutes.toDouble(),
            onValueChange = { actions.onDelayChange(it.toInt()) },
            valueRange = 0.0..FoodAnalysisChecks.MAX_DELAY_MINUTES.toDouble(),
            step = 15.0,
            unitLabel = CoreUiStrings.units_min
        )
        NumberInputRow(
            labelRef = CoreUiStrings.duration,
            value = state.eCarbsDurationHours.toDouble(),
            onValueChange = { actions.onDurationChange(it.toInt()) },
            valueRange = 1.0..FoodAnalysisChecks.MAX_DURATION_HOURS.toDouble(),
            step = 1.0,
            unitLabel = CoreUiStrings.units_hours
        )
    }
    TextField(
        value = state.note,
        onValueChange = actions.onNoteChange,
        label = { Text(stringResource(UiStrings.wizard_food_note)) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = false,
        maxLines = 3
    )
    FavoriteSaveRow(state, actions)
    Spacer(modifier = Modifier.height(4.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = actions.onAddMore, modifier = Modifier.weight(1f)) { Text(stringResource(UiStrings.wizard_food_add_food)) }
        Button(onClick = actions.onUse, modifier = Modifier.weight(2f)) { Text(stringResource(UiStrings.wizard_food_use)) }
    }
}

/** The button that saves the meal in the food database, and what happened to the last save. */
@Composable
private fun FavoriteSaveRow(state: WizardFoodState, actions: WizardFoodActions) {
    var showDialog by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(
        onClick = {
            actions.onFavoriteSaveStart()
            showDialog = true
        },
        // Saved once: a second tap would save the same meal again.
        enabled = state.favoriteSave != FavoriteSave.SAVED,
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(
            text = stringResource(if (state.favoriteSave == FavoriteSave.SAVED) UiStrings.wizard_food_favorite_saved else UiStrings.wizard_food_save_favorite),
            modifier = Modifier.padding(start = 8.dp)
        )
    }
    if (state.favoriteSave == FavoriteSave.FAILED) {
        Text(
            text = stringResource(UiStrings.wizard_food_favorite_save_failed),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
        )
    }
    if (showDialog) {
        // The first proposal for the name is the note of the meal, else the names of its foods.
        val proposal = state.note.ifBlank { state.items.joinToString(", ") { it.name } }
        var name by rememberSaveable { mutableStateOf(proposal) }
        var category by rememberSaveable { mutableStateOf("") }
        var subCategory by rememberSaveable { mutableStateOf("") }
        val portionUnit = stringResource(UiStrings.wizard_food_favorite_portion_unit)
        AlertDialog(
            onDismissRequest = { showDialog = false },
            icon = { Icon(Icons.Filled.Star, contentDescription = null) },
            title = { Text(stringResource(UiStrings.wizard_food_save_favorite)) },
            text = {
                // Scrolls, because many categories make the dialog higher than a small screen.
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(CoreUiStrings.name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text(stringResource(UiStrings.wizard_food_favorite_category)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    // A tap takes a category that exists already, so the same one is not typed in two ways.
                    ChoiceChips(state.favoriteCategories, category) { category = if (category == it) "" else it }
                    TextField(
                        value = subCategory,
                        onValueChange = { subCategory = it },
                        label = { Text(stringResource(CoreUiStrings.subcategory)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ChoiceChips(state.subCategoriesOf(category), subCategory) { subCategory = if (subCategory == it) "" else it }
                    Text(
                        text = stringResource(UiStrings.wizard_food_favorite_save_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        actions.onFavoriteSave(name, category, subCategory, portionUnit)
                        showDialog = false
                    },
                    enabled = name.isNotBlank()
                ) { Text(stringResource(CoreUiStrings.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) { Text(stringResource(CoreUiStrings.cancel)) }
            }
        )
    }
}

private fun FoodAnalysisFailure.message(): TextRef = when (this) {
    FoodAnalysisFailure.UNAUTHORIZED         -> UiStrings.wizard_food_error_unauthorized
    FoodAnalysisFailure.RATE_LIMITED         -> UiStrings.wizard_food_error_rate_limited
    FoodAnalysisFailure.NETWORK              -> UiStrings.wizard_food_error_network
    FoodAnalysisFailure.BAD_RESPONSE         -> UiStrings.wizard_food_error_bad_response
    FoodAnalysisFailure.NOT_READY            -> UiStrings.wizard_food_error_not_ready
    FoodAnalysisFailure.PRODUCT_NOT_FOUND    -> UiStrings.wizard_food_error_product_not_found
    FoodAnalysisFailure.PRODUCT_NO_NUTRITION -> UiStrings.wizard_food_error_product_no_nutrition
    FoodAnalysisFailure.NO_FOOD,
    FoodAnalysisFailure.NO_INPUT             -> UiStrings.wizard_food_error_no_food
}

private fun FoodConfidence.label(): TextRef = when (this) {
    FoodConfidence.LOW    -> UiStrings.wizard_food_confidence_low
    FoodConfidence.MEDIUM -> UiStrings.wizard_food_confidence_medium
    FoodConfidence.HIGH   -> UiStrings.wizard_food_confidence_high
}
