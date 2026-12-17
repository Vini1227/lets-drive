package com.letsdrive.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.letsdrive.app.model.TransportAvatarType
import com.letsdrive.app.model.VehicleCatalog
import com.letsdrive.app.model.VehicleSelection
import com.letsdrive.app.ui.theme.LetsDriveThemeTokens

private enum class PickerModalStep {
    BRAND,
    MODEL
}

/**
 * Seletor estruturado de veículo (Marca + Modelo + Cor opcional) em padrão fintech/Uber.
 */
@Composable
fun VehicleSelectorField(
    vehicleLabel: String,
    onVehicleChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val colors = LetsDriveThemeTokens.colors
    var selection by remember(vehicleLabel) {
        mutableStateOf(VehicleCatalog.parse(vehicleLabel))
    }
    var activeModal by remember { mutableStateOf<PickerModalStep?>(null) }

    fun applySelection(next: VehicleSelection) {
        selection = next
        val hasContent = next.avatarType == TransportAvatarType.PERSON ||
            next.isCustom ||
            next.brand.isNotBlank() ||
            next.model.isNotBlank()
        val formatted = if (hasContent) {
            VehicleCatalog.format(next, fallback = "")
        } else {
            ""
        }
        onVehicleChange(formatted)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Seletor segmentado: Carro | Moto | Pessoa (define catálogo e ícone no mapa)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceElevated)
                .border(1.dp, colors.borderSubtle, RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TransportAvatarType.entries.forEach { type ->
                val selected = selection.avatarType == type
                val typeIcon = when (type) {
                    TransportAvatarType.CAR -> Icons.Default.DirectionsCar
                    TransportAvatarType.MOTORCYCLE -> Icons.Default.TwoWheeler
                    TransportAvatarType.PERSON -> Icons.Default.Person
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) colors.accentSoft else Color.Transparent)
                        .clickable {
                            if (selection.avatarType != type) {
                                when (type) {
                                    TransportAvatarType.PERSON -> applySelection(
                                        VehicleSelection(
                                            avatarType = TransportAvatarType.PERSON,
                                            isCustom = true,
                                            customText = VehicleCatalog.personModePresets.first()
                                        )
                                    )
                                    TransportAvatarType.CAR,
                                    TransportAvatarType.MOTORCYCLE -> applySelection(
                                        VehicleSelection(
                                            avatarType = type,
                                            color = selection.color
                                        )
                                    )
                                }
                            }
                        }
                        .padding(vertical = if (compact) 7.dp else 9.dp)
                ) {
                    Icon(
                        imageVector = typeIcon,
                        contentDescription = type.label,
                        tint = if (selected) colors.highlightText else colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = type.label,
                        color = if (selected) colors.highlightText else colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(Modifier.height(if (compact) 8.dp else 10.dp))

        if (selection.avatarType == TransportAvatarType.PERSON) {
            Text(
                text = "Como vai aparecer no mapa (ícone de pessoa)",
                color = colors.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VehicleCatalog.personModePresets.forEach { preset ->
                    val selected = selection.customText.equals(preset, ignoreCase = true)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (selected) colors.accentSoft else colors.surfaceElevated)
                            .border(
                                width = 1.dp,
                                color = if (selected) colors.accent else colors.borderSubtle,
                                shape = RoundedCornerShape(20.dp)
                            )
                            .clickable {
                                applySelection(
                                    selection.copy(
                                        avatarType = TransportAvatarType.PERSON,
                                        isCustom = true,
                                        customText = preset
                                    )
                                )
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = preset,
                            color = if (selected) colors.highlightText else colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        } else if (!selection.isCustom) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SelectorDropdownBox(
                    label = if (selection.avatarType == TransportAvatarType.MOTORCYCLE) "Marca (Moto)" else "Marca",
                    value = selection.brand.ifBlank { "Selecionar" },
                    isPlaceholder = selection.brand.isBlank(),
                    compact = compact,
                    onClick = { activeModal = PickerModalStep.BRAND },
                    modifier = Modifier.weight(1f)
                )

                val modelText = when {
                    selection.model.isNotBlank() -> selection.model
                    selection.brand.isNotBlank() -> "Escolher modelo"
                    else -> "Modelo"
                }
                SelectorDropdownBox(
                    label = "Modelo",
                    value = modelText,
                    isPlaceholder = selection.model.isBlank(),
                    compact = compact,
                    onClick = {
                        activeModal = if (selection.brand.isBlank()) {
                            PickerModalStep.BRAND
                        } else {
                            PickerModalStep.MODEL
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selection.avatarType == TransportAvatarType.MOTORCYCLE) "Outra moto" else "Outro veículo",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Escolher da lista",
                        color = colors.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                applySelection(
                                    VehicleSelection(
                                        avatarType = selection.avatarType,
                                        color = selection.color
                                    )
                                )
                                activeModal = PickerModalStep.BRAND
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = selection.customText,
                    onValueChange = { typed ->
                        applySelection(selection.copy(isCustom = true, customText = typed))
                    },
                    placeholder = {
                        Text(
                            text = if (selection.avatarType == TransportAvatarType.MOTORCYCLE) {
                                "Ex: Honda CB Twister / Yamaha"
                            } else {
                                "Ex: BMW 320i / Audi A3"
                            },
                            fontSize = 12.sp
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fintechTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (selection.avatarType != TransportAvatarType.PERSON) {
            Spacer(Modifier.height(if (compact) 8.dp else 12.dp))

            Text(
                text = "Cor (opcional)",
                color = colors.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VehicleCatalog.colors.forEach { option ->
                    val selected = selection.color.equals(option.name, ignoreCase = true)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (selected) colors.accentSoft else colors.surfaceElevated)
                            .border(
                                width = 1.dp,
                                color = if (selected) colors.accent else colors.borderSubtle,
                                shape = RoundedCornerShape(20.dp)
                            )
                            .clickable {
                                val nextColor = if (selected) null else option.name
                                applySelection(selection.copy(color = nextColor))
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(Color(option.hex))
                                .border(0.8.dp, colors.borderStrong, CircleShape)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = option.name,
                            color = if (selected) colors.highlightText else colors.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }

    activeModal?.let { step ->
        VehicleCatalogPickerDialog(
            avatarType = selection.avatarType,
            step = step,
            currentBrand = selection.brand,
            currentModel = selection.model,
            onDismiss = { activeModal = null },
            onSelectBrandOnly = { brand ->
                val models = VehicleCatalog.modelsForBrand(brand, selection.avatarType)
                applySelection(
                    selection.copy(
                        brand = brand,
                        model = models.firstOrNull().orEmpty(),
                        isCustom = false,
                        customText = ""
                    )
                )
                activeModal = PickerModalStep.MODEL
            },
            onSelectBrandAndModel = { brand, model ->
                applySelection(
                    selection.copy(
                        brand = brand,
                        model = model,
                        isCustom = false,
                        customText = ""
                    )
                )
                activeModal = null
            },
            onSelectModel = { model ->
                applySelection(
                    selection.copy(
                        model = model,
                        isCustom = false,
                        customText = ""
                    )
                )
                activeModal = null
            },
            onSelectCustom = {
                applySelection(
                    VehicleSelection(
                        avatarType = selection.avatarType,
                        isCustom = true,
                        customText = if (selection.isCustom) selection.customText else "",
                        color = selection.color
                    )
                )
                activeModal = null
            }
        )
    }
}

@Composable
private fun SelectorDropdownBox(
    label: String,
    value: String,
    isPlaceholder: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LetsDriveThemeTokens.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.inputBg)
            .border(1.dp, colors.borderStrong, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = if (compact) 8.dp else 10.dp)
    ) {
        Text(
            text = label,
            color = colors.textTertiary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = value,
                color = if (isPlaceholder) colors.textTertiary else colors.textPrimary,
                fontSize = if (compact) 13.sp else 14.sp,
                fontWeight = if (isPlaceholder) FontWeight.Normal else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 4.dp)
            )
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = "Selecionar $label",
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun VehicleCatalogPickerDialog(
    avatarType: TransportAvatarType,
    step: PickerModalStep,
    currentBrand: String,
    currentModel: String,
    onDismiss: () -> Unit,
    onSelectBrandOnly: (String) -> Unit,
    onSelectBrandAndModel: (brand: String, model: String) -> Unit,
    onSelectModel: (String) -> Unit,
    onSelectCustom: () -> Unit
) {
    val colors = LetsDriveThemeTokens.colors
    var searchQuery by remember(avatarType, step, currentBrand) { mutableStateOf("") }
    val normalizedQuery = searchQuery.trim()
    val catalogBrands = remember(avatarType) { VehicleCatalog.brandsForType(avatarType) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .border(1.dp, colors.borderSubtle, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (step == PickerModalStep.BRAND) {
                            if (avatarType == TransportAvatarType.MOTORCYCLE) "Escolher moto" else "Escolher marca ou modelo"
                        } else {
                            "Modelos • $currentBrand"
                        },
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Fechar",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = when {
                                step != PickerModalStep.BRAND -> "Filtrar modelo de $currentBrand..."
                                avatarType == TransportAvatarType.MOTORCYCLE -> "Ex: Honda, CG 160, Yamaha, Fazer..."
                                else -> "Ex: Chevrolet, Corsa, HB20..."
                            },
                            fontSize = 12.sp
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fintechTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))

                if (step == PickerModalStep.BRAND) {
                    val directModelMatches = remember(normalizedQuery, catalogBrands) {
                        if (normalizedQuery.length < 2) {
                            emptyList()
                        } else {
                            catalogBrands.flatMap { brand ->
                                brand.models
                                    .filter { it.contains(normalizedQuery, ignoreCase = true) }
                                    .map { model -> brand.name to model }
                            }.take(8)
                        }
                    }
                    val filteredBrands = remember(normalizedQuery, catalogBrands) {
                        if (normalizedQuery.isBlank()) {
                            catalogBrands
                        } else {
                            catalogBrands.filter { brand ->
                                brand.name.contains(normalizedQuery, ignoreCase = true) ||
                                    brand.models.any { it.contains(normalizedQuery, ignoreCase = true) }
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (directModelMatches.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Modelos encontrados",
                                    color = colors.textTertiary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                )
                            }
                            items(directModelMatches) { (brandName, modelName) ->
                                PickerOptionRow(
                                    title = "$brandName $modelName",
                                    subtitle = "Selecionar diretamente",
                                    selected = brandName == currentBrand && modelName == currentModel,
                                    onClick = { onSelectBrandAndModel(brandName, modelName) }
                                )
                            }
                            item {
                                HorizontalDivider(
                                    color = colors.borderSubtle,
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            }
                        }

                        items(filteredBrands) { brand ->
                            PickerOptionRow(
                                title = brand.name,
                                subtitle = "${brand.models.size} modelos",
                                selected = brand.name == currentBrand,
                                onClick = { onSelectBrandOnly(brand.name) }
                            )
                        }

                        item {
                            HorizontalDivider(
                                color = colors.borderSubtle,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                            PickerOptionRow(
                                title = "${VehicleCatalog.CUSTOM_OPTION} (digitar manualmente)",
                                subtitle = if (avatarType == TransportAvatarType.MOTORCYCLE) {
                                    "Outro modelo de moto ou scooter"
                                } else {
                                    "Outro modelo de carro"
                                },
                                selected = false,
                                onClick = onSelectCustom
                            )
                        }
                    }
                } else {
                    val models = remember(avatarType, currentBrand, normalizedQuery) {
                        val all = VehicleCatalog.modelsForBrand(currentBrand, avatarType)
                        if (normalizedQuery.isBlank()) all else all.filter { it.contains(normalizedQuery, ignoreCase = true) }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(models) { model ->
                            PickerOptionRow(
                                title = model,
                                subtitle = null,
                                selected = model == currentModel,
                                onClick = { onSelectModel(model) }
                            )
                        }
                        item {
                            HorizontalDivider(
                                color = colors.borderSubtle,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                            PickerOptionRow(
                                title = "Outro modelo...",
                                subtitle = "Digitar nome do veículo manualmente",
                                selected = false,
                                onClick = onSelectCustom
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerOptionRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LetsDriveThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) colors.accentSoft else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (selected) colors.accent else colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = colors.textTertiary,
                    fontSize = 11.sp
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
