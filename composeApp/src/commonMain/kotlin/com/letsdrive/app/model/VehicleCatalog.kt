package com.letsdrive.app.model

import com.letsdrive.app.domain.SeparationDetector

enum class TransportAvatarType(val label: String) {
    CAR("Carro"),
    MOTORCYCLE("Moto"),
    PERSON("Pessoa")
}

data class VehicleBrand(
    val name: String,
    val models: List<String>
)

data class VehicleColorOption(
    val name: String,
    val hex: Long
)

data class VehicleSelection(
    val avatarType: TransportAvatarType = TransportAvatarType.CAR,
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

    val motorcycleBrands: List<VehicleBrand> = listOf(
        VehicleBrand("BMW", listOf("F 850 GS", "G 310 GS", "G 310 R", "R 1250 GS", "S 1000 RR")),
        VehicleBrand("Dafra", listOf("Apache RTR 200", "Citycom 300", "Cruisym 150", "NH 190")),
        VehicleBrand(
            "Honda",
            listOf(
                "Biz 125", "CB 300F Twister", "CB 500X", "CG 160 Fan",
                "CG 160 Start", "CG 160 Titan", "Elite 125", "NXR 160 Bros",
                "PCX 160", "Pop 110i", "Sahara 300", "XRE 190", "XRE 300"
            )
        ),
        VehicleBrand("Kawasaki", listOf("Ninja 400", "Ninja 650", "Versys 650", "Z400", "Z900")),
        VehicleBrand("Mottu", listOf("Sport 110i")),
        VehicleBrand("Royal Enfield", listOf("Classic 350", "Himalayan 450", "Hunter 350", "Meteor 350")),
        VehicleBrand("Shineray", listOf("Jef 150", "Phoenix 50", "SHI 175", "Worker 125")),
        VehicleBrand("Suzuki", listOf("Burgman 125", "GSX-S750", "Haojue DK 160", "V-Strom 650")),
        VehicleBrand("Triumph", listOf("Scrambler 400 X", "Speed 400", "Tiger 900")),
        VehicleBrand(
            "Yamaha",
            listOf(
                "Crosser 150", "Factor 150", "Fazer FZ15", "Fazer FZ25",
                "Fluo 125", "Lander 250", "MT-03", "MT-07",
                "Neo 125", "NMax 160", "R15", "R3"
            )
        )
    )

    val personModePresets: List<String> = listOf(
        "A pé",
        "De carona",
        "Aguardando no local"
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

    private val motorcycleOnlyBrandNames = setOf(
        "Yamaha", "Mottu", "Royal Enfield", "Kawasaki", "Triumph", "Shineray", "Dafra", "Harley"
    )

    private val motorcycleKeywords = listOf(
        "moto", "scooter", "cg 1", "biz ", "pcx", "xre", "bros", "fazer",
        "twister", "lander", "nmax", "mt-0", "cb 300", "cb 500", "pop 110",
        "sahara 300", "crosser", "factor", "fluo", "burgman", "tiger 900"
    )

    private val personKeywords = listOf(
        "pessoa", "a pé", "a pe", "pedestre", "de carona", "passageiro", "no local", "em casa"
    )

    fun brandsForType(type: TransportAvatarType): List<VehicleBrand> = when (type) {
        TransportAvatarType.CAR -> brands
        TransportAvatarType.MOTORCYCLE -> motorcycleBrands
        TransportAvatarType.PERSON -> emptyList()
    }

    fun modelsForBrand(
        brandName: String,
        type: TransportAvatarType = TransportAvatarType.CAR
    ): List<String> {
        return brandsForType(type)
            .firstOrNull { it.name.equals(brandName.trim(), ignoreCase = true) }
            ?.models
            .orEmpty()
    }

    fun detectAvatarType(rawLabel: String): TransportAvatarType {
        val clean = SeparationDetector.decodeVehicleAndQuickStatus(rawLabel).first.trim()
        if (clean.isBlank()) return TransportAvatarType.CAR
        val lower = clean.lowercase()

        if (personKeywords.any { lower == it || lower.startsWith("pessoa") || lower.contains(it) }) {
            return TransportAvatarType.PERSON
        }

        if (motorcycleOnlyBrandNames.any { lower.startsWith(it.lowercase()) }) {
            return TransportAvatarType.MOTORCYCLE
        }

        val matchesCatalogMoto = motorcycleBrands.any { brand ->
            brand.models.any { model ->
                clean.equals("${brand.name} $model", ignoreCase = true) ||
                    clean.startsWith("${brand.name} $model •", ignoreCase = true) ||
                    clean.equals(model, ignoreCase = true)
            }
        }
        if (matchesCatalogMoto || motorcycleKeywords.any { lower.contains(it) }) {
            return TransportAvatarType.MOTORCYCLE
        }

        return TransportAvatarType.CAR
    }

    fun format(selection: VehicleSelection, fallback: String = "Meu Veículo"): String {
        if (selection.avatarType == TransportAvatarType.PERSON) {
            val note = selection.customText
                .removePrefix("Pessoa")
                .trim()
                .removePrefix("•")
                .trim()
            return if (note.isBlank()) "Pessoa • A pé" else "Pessoa • $note"
        }

        val cleanColor = selection.color?.trim()?.takeIf { it.isNotBlank() }
        val base = when {
            selection.isCustom -> {
                val raw = selection.customText.trim()
                if (selection.avatarType == TransportAvatarType.MOTORCYCLE &&
                    raw.isNotBlank() &&
                    detectAvatarType(raw) != TransportAvatarType.MOTORCYCLE
                ) {
                    "Moto $raw"
                } else {
                    raw
                }
            }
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

        val avatarType = detectAvatarType(clean)
        if (avatarType == TransportAvatarType.PERSON) {
            val note = clean
                .removePrefix("Pessoa")
                .trim()
                .removePrefix("•")
                .trim()
                .ifBlank { "A pé" }
            return VehicleSelection(
                avatarType = TransportAvatarType.PERSON,
                isCustom = true,
                customText = note
            )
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

        val catalogBrands = brandsForType(avatarType).sortedByDescending { it.name.length }
        for (brand in catalogBrands) {
            if (basePart.equals(brand.name, ignoreCase = true)) {
                return VehicleSelection(avatarType = avatarType, brand = brand.name, color = matchedColor)
            }
            if (basePart.startsWith("${brand.name} ", ignoreCase = true)) {
                val remainder = basePart.substring(brand.name.length).trim()
                val exactModel = brand.models
                    .sortedByDescending { it.length }
                    .firstOrNull { remainder.equals(it, ignoreCase = true) }
                return if (exactModel != null) {
                    VehicleSelection(avatarType = avatarType, brand = brand.name, model = exactModel, color = matchedColor)
                } else if (remainder.isNotBlank()) {
                    VehicleSelection(avatarType = avatarType, isCustom = true, customText = basePart, color = matchedColor)
                } else {
                    VehicleSelection(avatarType = avatarType, brand = brand.name, color = matchedColor)
                }
            }
        }

        for (brand in catalogBrands) {
            val matchingModel = brand.models
                .sortedByDescending { it.length }
                .firstOrNull { basePart.equals(it, ignoreCase = true) }
            if (matchingModel != null) {
                return VehicleSelection(avatarType = avatarType, brand = brand.name, model = matchingModel, color = matchedColor)
            }
        }

        return VehicleSelection(
            avatarType = avatarType,
            isCustom = true,
            customText = basePart,
            color = matchedColor
        )
    }
}
