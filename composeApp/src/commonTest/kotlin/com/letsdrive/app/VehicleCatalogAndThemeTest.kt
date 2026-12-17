package com.letsdrive.app

import com.letsdrive.app.model.VehicleCatalog
import com.letsdrive.app.model.VehicleSelection
import com.letsdrive.app.state.SessionStorageManager
import com.letsdrive.app.ui.components.MapBaseStyle
import com.letsdrive.app.ui.theme.AppThemeMode
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VehicleCatalogAndThemeTest {

    private val storageManager = SessionStorageManager()

    @AfterTest
    fun resetThemeMode() {
        storageManager.persistThemeMode(AppThemeMode.DARK)
    }

    @Test
    fun parseLegacyModelOnlyResolvesBrandAndFormatsCleanly() {
        val parsed = VehicleCatalog.parse("corsa")
        assertFalse(parsed.isCustom)
        assertEquals("Chevrolet", parsed.brand)
        assertEquals("Corsa", parsed.model)
        assertNull(parsed.color)
        assertEquals("Chevrolet Corsa", VehicleCatalog.format(parsed))
    }

    @Test
    fun parseAndFormatCompoundModelsWithOptionalColor() {
        val chevy = VehicleCatalog.format(
            VehicleSelection(brand = "Chevrolet", model = "Onix Plus", color = "Branco")
        )
        assertEquals("Chevrolet Onix Plus • Branco", chevy)
        val parsedChevy = VehicleCatalog.parse(chevy)
        assertFalse(parsedChevy.isCustom)
        assertEquals("Chevrolet", parsedChevy.brand)
        assertEquals("Onix Plus", parsedChevy.model)
        assertEquals("Branco", parsedChevy.color)

        val toyota = VehicleCatalog.parse("Toyota Corolla Cross || QS:WAIT:123")
        assertFalse(toyota.isCustom)
        assertEquals("Toyota", toyota.brand)
        assertEquals("Corolla Cross", toyota.model)
        assertNull(toyota.color)
    }

    @Test
    fun customVehicleOutsideCatalogIsPreservedWithColor() {
        val raw = "Yamaha Fazer 250 • Azul"
        val parsed = VehicleCatalog.parse(raw)
        assertTrue(parsed.isCustom)
        assertEquals("Yamaha Fazer 250", parsed.customText)
        assertEquals("Azul", parsed.color)
        assertEquals(raw, VehicleCatalog.format(parsed))
    }

    @Test
    fun appThemeModePersistsAcrossSessionRestorations() {
        storageManager.persistThemeMode(AppThemeMode.LIGHT)
        assertEquals(AppThemeMode.LIGHT, storageManager.loadThemeMode())
        assertEquals(AppThemeMode.LIGHT, storageManager.loadRestoredSessionData().themeMode)

        storageManager.persistThemeMode(AppThemeMode.SYSTEM)
        assertEquals(AppThemeMode.SYSTEM, storageManager.loadThemeMode())
        assertEquals(AppThemeMode.SYSTEM, storageManager.loadRestoredSessionData().themeMode)

        storageManager.persistThemeMode(AppThemeMode.DARK)
        assertEquals(AppThemeMode.DARK, storageManager.loadRestoredSessionData().themeMode)
    }

    @Test
    fun mapBaseStylesConfigureUberMinimalistAndDetailedLayersProperly() {
        assertFalse(MapBaseStyle.UBER_DARK.isLight)
        assertTrue(MapBaseStyle.UBER_DARK.hasReferenceOverlay)

        assertTrue(MapBaseStyle.UBER_LIGHT.isLight)
        assertTrue(MapBaseStyle.UBER_LIGHT.hasReferenceOverlay)

        assertTrue(MapBaseStyle.DETAILED_STREETS.isLight)
        assertFalse(MapBaseStyle.DETAILED_STREETS.hasReferenceOverlay)

        assertFalse(MapBaseStyle.GRID_ONLY.isLight)
        assertFalse(MapBaseStyle.GRID_ONLY.hasReferenceOverlay)
    }
}
