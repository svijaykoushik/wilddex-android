package com.example

import com.example.data.StarterSpecies
import com.example.data.dex.DexProfiles
import com.example.data.models.AiEngineSource
import com.example.data.models.Rarity
import com.example.data.models.SpeciesEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DexProfilesTest {

    private fun saved(key: String, source: AiEngineSource?) = SpeciesEntry(
        speciesKey = key,
        rarity = Rarity.UNCOMMON.name,
        habitat = "old habitat",
        aiSource = source?.storageKey
    )

    @Test
    fun `every packaged profile is complete and within the stored field limits`() {
        assertEquals(25, DexProfiles.all.size)
        DexProfiles.all.forEach { p ->
            assertTrue(p.commonName, p.entry.isNotBlank() && p.entry.length <= 500)
            assertTrue(p.commonName, p.habitat.isNotBlank() && p.habitat.length <= 160)
            assertTrue(p.commonName, p.diet.isNotBlank() && p.diet.length <= 80)
            assertTrue(p.commonName, p.abilities.size in 1..6 && p.moves.size in 1..6)
            assertTrue(p.commonName, p.abilities.all { it.name.isNotBlank() && it.description.isNotBlank() })
            assertTrue(p.commonName, p.moves.all { it.name.isNotBlank() && it.description.isNotBlank() })
            assertTrue(p.commonName, listOf(p.size, p.weight).none { it.startsWith("unknown", ignoreCase = true) })
        }
        val keys = DexProfiles.all.flatMap { it.speciesKeys }
        assertEquals("species keys must be unique", keys.size, keys.toSet().size)
    }

    @Test
    fun `sightings saved before the profiles still resolve`() {
        listOf("red_fox", "grey_wolf", "african_lion", "domestic_dog", "bengal_tiger", "common_raven").forEach {
            assertNotNull(it, DexProfiles.forEntry(saved(it, AiEngineSource.SCOUT)))
        }
        StarterSpecies.samples.forEach { assertNotNull(it.speciesKey, DexProfiles.forEntry(it)) }
    }

    @Test
    fun `profile overrides stored rarity and habitat only for offline entries`() {
        val offline = saved("red_fox", AiEngineSource.RANGER)
        assertEquals(Rarity.COMMON, offline.rarityTier)
        assertTrue(offline.displayHabitat != "old habitat")

        val online = saved("red_fox", AiEngineSource.GEMINI_CLOUD)
        assertNull(DexProfiles.forEntry(online))
        assertEquals(Rarity.UNCOMMON, online.rarityTier)
        assertEquals("old habitat", online.displayHabitat)
        assertNull(DexProfiles.forEntry(saved("red_fox", null)))
    }
}
