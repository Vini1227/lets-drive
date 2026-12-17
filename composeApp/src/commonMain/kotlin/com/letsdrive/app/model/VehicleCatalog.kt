package com.letsdrive.app.model

import com.letsdrive.app.domain.SeparationDetector

data class VehicleBrand(
    val name: String,
    val models: List<String>
)

data class VehicleColorOption(
    val name: String,
    val hex: Long
)

data class VehicleSelection(
    val brand: String = "",
    val model: String = "",
    val color: String? = null,
    val isCustom: Boolean = false,
    val customText: String = ""
)

object VehicleCatalog {
    const val CUSTOM_OPTION = "Outro"

    val brands: List<VehicleBrand> = listOf(
        VehicleBrand("BYD", listOf("Dolphin", "Dolphin Mini", "King", "Seal", "Song Plus", "Song Pro", "Yuan Plus")),
        VehicleBrand("CAOA Chery", listOf("Arrizo 6", "Tiggo 5x", "Tiggo 7", "Tiggo 8")),
        VehicleBrand(
            "Chevrolet",
            listOf(
                "Astra", "Blazer", "Celta", "Classic", "Cobalt", "Corsa",
                "Cruze", "Equinox", "Montana", "Onix", "Onix Plus", "Prisma",
                "S10", "Spin", "Tracker", "Vectra"
            )
        ),
        VehicleBrand("Citroën", listOf("Basalt", "C3", "C3 Aircross", "C4 Cactus")),
        VehicleBrand(
            "Fiat",
            listOf(
                "Argo", "Cronos", "Fastback", "Fiorino", "Idea", "Mobi",
                "Palio", "Pulse", "Punto", "Siena", "Strada", "Titano",
                "Toro", "Uno"
            )
        ),
        VehicleBrand(
            "Ford",
            listOf("Bronco Sport", "EcoSport", "Fiesta", "Focus", "Fusion", "Ka", "Maverick", "Ranger", "Territory")
        ),
        VehicleBrand("GWM", listOf("Haval H6", "Ora 03")),
        VehicleBrand("Honda", listOf("City", "Civic", "CR-V", "Fit", "HR-V", "WR-V", "ZR-V")),
        VehicleBrand("Hyundai", listOf("Azera", "Creta", "HB20", "HB20S", "i30", "ix35", "Tucson")),
        VehicleBrand("Jeep", listOf("Commander", "Compass", "Renegade")),
        VehicleBrand("Mitsubishi", listOf("Eclipse Cross", "L200 Triton", "Outlander", "Pajero")),
        VehicleBrand("Nissan", listOf("Frontier", "Kicks", "March", "Sentra", "Versa")),
        VehicleBrand("Peugeot", listOf("208", "2008", "3008")),
        VehicleBrand("Renault", listOf("Captur", "Duster", "Kardian", "Kwid", "Logan", "Oroch", "Sandero")),
        VehicleBrand("Toyota", listOf("Corolla", "Corolla Cross", "Etios", "Hilux", "RAV4", "SW4", "Yaris")),
        VehicleBrand(
            "Volkswagen",
            listOf(
                "Amarok", "Fox", "Gol", "Golf", "Jetta", "Nivus",
                "Polo", "Saveiro", "T-Cross", "Taos", "Tiguan", "Up!",
                "Virtus", "Voyage"
            )
        )
    )

    val colors: List<VehicleColorOption> = listOf(
        VehicleColorOption("Prata", 0xFFC4C9D0),
        VehicleColorOption("Branco", 0xFFF8FAFC),
        VehicleColorOption("Preto", 0xFF18181B),
        VehicleColorOption("Cinza", 0xFF6B7280),
        VehicleColorOption("Vermelho", 0xFFDC2626),
        VehicleColorOption("Azul", 0xFF2563EB),
        VehicleColorOption("Verde", 0xFF16A34A),
        VehicleColorOption("Dourado", 0xFFD97706)
    )

    fun modelsForBrand(brandName: String): List<String> {
        return brands.firstOrNull { it.name.equals(brandName.trim(), ignoreCase = true) }
            ?.models
            .orEmpty()
    }

    fun format(selection: VehicleSelection, fallback: String = "Meu Veículo"): String {
        val cleanColor = selection.color?.trim()?.takeIf { it.isNotBlank() }
        val base = when {
            selection.isCustom -> selection.customText.trim()
            selection.brand.isNotBlank() && selection.model.isNotBlank() ->
                "${selection.brand.trim()} ${selection.model.trim()}"
            selection.brand.isNotBlank() -> selection.brand.trim()
            else -> ""
        }
        if (base.isBlank()) return fallback
        return if (cleanColor != null && !base.contains(cleanColor, ignoreCase = true)) {
            "$base • $cleanColor"
        } else {
            base
        }
    }

    fun parse(rawLabel: String): VehicleSelection {
        val clean = SeparationDetector.decodeVehicleAndQuickStatus(rawLabel).first.trim()
        if (clean.isBlank() ||
            clean.equals("Meu Veículo", ignoreCase = true) ||
            clean.equals("Veículo", ignoreCase = true)
        ) {
            return VehicleSelection()
        }

        val knownColorNames = colors.map { it.name }
        val separatorIdx = clean.lastIndexOf(" • ")
        val (basePart, matchedColor) = if (separatorIdx >= 0) {
            val maybeBase = clean.substring(0, separatorIdx).trim()
            val maybeColor = clean.substring(separatorIdx + 3).trim()
            val knownColor = knownColorNames.firstOrNull { it.equals(maybeColor, ignoreCase = true) }
            if (knownColor != null) maybeBase to knownColor else clean to null
        } else {
            clean to null
        }

        val sortedBrands = brands.sortedByDescending { it.name.length }
        for (brand in sortedBrands) {
            if (basePart.equals(brand.name, ignoreCase = true)) {
                return VehicleSelection(brand = brand.name, color = matchedColor)
            }
            if (basePart.startsWith("${brand.name} ", ignoreCase = true)) {
                val remainder = basePart.substring(brand.name.length).trim()
                val exactModel = brand.models
                    .sortedByDescending { it.length }
                    .firstOrNull { remainder.equals(it, ignoreCase = true) }
                return if (exactModel != null) {
                    VehicleSelection(brand = brand.name, model = exactModel, color = matchedColor)
                } else if (remainder.isNotBlank()) {
                    VehicleSelection(isCustom = true, customText = basePart, color = matchedColor)
                } else {
                    VehicleSelection(brand = brand.name, color = matchedColor)
                }
            }
        }

        for (brand in sortedBrands) {
            val matchingModel = brand.models
                .sortedByDescending { it.length }
                .firstOrNull { basePart.equals(it, ignoreCase = true) }
            if (matchingModel != null) {
                return VehicleSelection(brand = brand.name, model = matchingModel, color = matchedColor)
            }
        }

        return VehicleSelection(isCustom = true, customText = basePart, color = matchedColor)
    }
}
