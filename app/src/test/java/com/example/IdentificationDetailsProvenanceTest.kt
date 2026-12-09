package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.StarterSpecies
import com.example.data.ai.IdentificationProvenanceBuilder
import com.example.data.ai.OfflineWildlifeKnowledgeBase
import com.example.data.classification.ClassificationIndex
import com.example.data.classification.ModelPredictionInput
import com.example.data.classification.MultiLabelSemanticResolver
import com.example.data.classification.SoftMaxTaxonomyResolver
import com.example.data.classification.TaxonomicResolutionResult
import com.example.data.local.LocalSightingsStore
import com.example.data.local.WildDexDatabase
import com.example.data.models.AiEngineSource
import com.example.data.models.IdentificationCandidate
import com.example.data.models.IdentificationDetails
import com.example.data.models.Lore
import com.example.data.models.Rarity
import com.example.data.models.SpeciesEntry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IdentificationDetailsProvenanceTest {

    private lateinit var context: Context
    private lateinit var index: ClassificationIndex
    private lateinit var softMaxResolver: SoftMaxTaxonomyResolver
    private lateinit var observerResolver: MultiLabelSemanticResolver

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        index = ClassificationIndex.fromAssets(context)
        softMaxResolver = SoftMaxTaxonomyResolver(index)
        observerResolver = MultiLabelSemanticResolver(index)
    }

    @Test
    fun `scout direct identification retains exact raw candidates, scores, and WildDex index mapping`() {
        val resolution = softMaxResolver.resolve(
            listOf(
                ModelPredictionInput(index = 277, rawLabel = "red fox, Vulpes vulpes", score = 0.842f),
                ModelPredictionInput(index = 278, rawLabel = "kit fox, Vulpes macrotis", score = 0.095f),
                ModelPredictionInput(index = 398, rawLabel = "abacus", score = 0.031f)
            )
        ) as TaxonomicResolutionResult.Accepted

        val entry = OfflineWildlifeKnowledgeBase.composeEntry(
            resolution = resolution,
            index = index,
            photoUri = "file:///tmp/fox.jpg",
            aiSource = AiEngineSource.SCOUT
        )

        val details = entry.identificationDetails
        assertNotNull(details)
        assertEquals("Scout", details!!.modelName)
        assertEquals("SCOUT", details.modelKey)
        assertEquals("red fox, Vulpes vulpes", details.topLabel)
        assertEquals(0.842, details.topScore!!, 0.0005)
        assertEquals(3, details.candidates.size)
        assertEquals(IdentificationCandidate.ROLE_SELECTED, details.candidates[0].role)
        assertEquals(0.842, details.candidates[0].score, 0.0005)
        assertEquals("kit fox, Vulpes macrotis", details.candidates[1].rawLabel)
        assertEquals(0.095, details.candidates[1].score, 0.0005)
        assertEquals(IdentificationCandidate.ROLE_EXCLUDED, details.candidates[2].role)

        val mapping = details.mapping!!
        assertEquals("red fox, Vulpes vulpes", mapping.originalClassification)
        assertEquals("Red Fox", mapping.indexEntryName)
        assertEquals("Red Fox", mapping.resolvedCommonName)
        assertEquals("Vulpes vulpes", mapping.resolvedScientificName)
        assertEquals("Direct index match", mapping.mappingRelation)
        assertEquals("ImageNet-1K", mapping.sourceIndexName)
        assertNull(mapping.ancestorRolledUpConfidence)
    }

    @Test
    fun `ranger tight contest LCA rollup keeps unmodified raw model candidate scores alongside combined group entry`() {
        val resolution = softMaxResolver.resolve(
            listOf(
                ModelPredictionInput(index = 277, rawLabel = "red fox, Vulpes vulpes", score = 0.56f),
                ModelPredictionInput(index = 278, rawLabel = "kit fox, Vulpes macrotis", score = 0.43f)
            )
        ) as TaxonomicResolutionResult.Accepted

        val entry = OfflineWildlifeKnowledgeBase.composeEntry(
            resolution = resolution,
            index = index,
            photoUri = "",
            aiSource = AiEngineSource.RANGER
        )

        val details = entry.identificationDetails!!
        assertEquals("Ranger", details.modelName)
        // Raw candidate scores are NEVER altered to the summed roll-up score
        assertEquals(0.56, details.topScore!!, 0.0005)
        assertEquals(0.56, details.candidates[0].score, 0.0005)
        assertEquals(0.43, details.candidates[1].score, 0.0005)
        assertEquals(IdentificationCandidate.ROLE_ROLLED_UP, details.candidates[0].role)
        assertEquals(IdentificationCandidate.ROLE_ROLLED_UP, details.candidates[1].role)

        val mapping = details.mapping!!
        assertEquals("Shared ancestor consensus", mapping.mappingRelation)
        assertEquals(listOf("red fox, Vulpes vulpes", "kit fox, Vulpes macrotis"), mapping.rolledUpCandidates)
        assertNotNull(mapping.ancestorRolledUpConfidence)
        assertEquals(0.99, mapping.ancestorRolledUpConfidence!!, 0.01)
    }

    @Test
    fun `scout composite split disambiguation captures composite source candidates and winning node`() {
        val resolution = softMaxResolver.resolve(
            listOf(
                ModelPredictionInput(index = 271, rawLabel = "red wolf, maned wolf, Canis rufus, Canis niger", score = 0.81f),
                ModelPredictionInput(index = 269, rawLabel = "timber wolf, grey wolf, gray wolf, Canis lupus", score = 0.16f)
            )
        ) as TaxonomicResolutionResult.Accepted

        val entry = OfflineWildlifeKnowledgeBase.composeEntry(
            resolution = resolution,
            index = index,
            photoUri = "",
            aiSource = AiEngineSource.SCOUT
        )

        val mapping = entry.identificationDetails!!.mapping!!
        assertEquals("Composite label disambiguated", mapping.mappingRelation)
        assertEquals("red wolf, maned wolf, Canis rufus, Canis niger", mapping.originalClassification)
        assertEquals("Red Wolf", mapping.indexEntryName)
        assertTrue(mapping.rolledUpCandidates.contains("Red Wolf"))
        assertTrue(mapping.rolledUpCandidates.contains("Maned Wolf"))
    }

    @Test
    fun `observer multilabel resolution captures specific descendant selection, attributes, and raw scores`() {
        val birdRecord = index.findNodesByNameOrSynonym("Bird")
        assertTrue(birdRecord.isNotEmpty())
        val resolution = observerResolver.resolve(
            listOf(
                ModelPredictionInput(index = 20, rawLabel = "Bird", score = 0.92f),
                ModelPredictionInput(index = 174, rawLabel = "Waterfowl", score = 0.85f),
                ModelPredictionInput(index = 338, rawLabel = "Duck", score = 0.78f),
                ModelPredictionInput(index = 277, rawLabel = "Pet", score = 0.64f),
                ModelPredictionInput(index = null, rawLabel = "Sky", score = 0.55f)
            )
        ) as TaxonomicResolutionResult.Accepted

        val entry = OfflineWildlifeKnowledgeBase.composeEntry(
            resolution = resolution,
            index = index,
            photoUri = "",
            aiSource = AiEngineSource.OBSERVER
        )

        val details = entry.identificationDetails!!
        assertEquals("Observer", details.modelName)
        assertEquals("Bird", details.topLabel)
        assertEquals(0.92, details.topScore!!, 0.0005)
        assertEquals(5, details.candidates.size)
        assertTrue(details.candidates.any { it.rawLabel == "Duck" && it.role == IdentificationCandidate.ROLE_SELECTED })
        assertTrue(details.candidates.any { it.rawLabel == "Pet" && it.role == IdentificationCandidate.ROLE_ATTRIBUTE })

        val mapping = details.mapping!!
        assertEquals("Duck", mapping.originalClassification)
        assertEquals("Specific match selected", mapping.mappingRelation)
        assertTrue(mapping.supportingAttributes.contains("Pet"))
        assertEquals("ML Kit Image Labeling", mapping.sourceIndexName)
    }

    @Test
    fun `gemini provenance avoids fabricated scores or fixed-index mappings and starter samples keep null details`() {
        val geminiDetails = IdentificationProvenanceBuilder.buildForGemini(
            aiSource = AiEngineSource.GEMINI_CLOUD,
            resolvedCommonName = "Snow Leopard",
            resolvedScientificName = "Panthera uncia"
        )
        assertEquals("Gemini", geminiDetails.modelName)
        assertNull(geminiDetails.topScore)
        assertTrue(geminiDetails.candidates.isEmpty())
        assertNull(geminiDetails.mapping)
        assertTrue(geminiDetails.executionNote!!.contains("Snow Leopard"))

        StarterSpecies.samples.forEach { sample ->
            assertNull(sample.identificationDetails)
        }
    }

    @Test
    fun `room v1 to v2 migration preserves historical records without fabricating details while persisting new captures and renames`() = runBlocking {
        val dbFile = File(context.filesDir, "migration_test_${System.nanoTime()}.db")
        try {
            // 1. Create authentic v1 SQLite schema without identificationDetailsJson column
            val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
            sqlite.execSQL(
                """
                CREATE TABLE IF NOT EXISTS sightings (
                    localId TEXT NOT NULL PRIMARY KEY,
                    ownerUid TEXT,
                    syncState TEXT NOT NULL,
                    speciesKey TEXT NOT NULL,
                    commonName TEXT NOT NULL,
                    scientificName TEXT NOT NULL,
                    rarity TEXT NOT NULL,
                    habitat TEXT NOT NULL,
                    diet TEXT NOT NULL,
                    shortDescription TEXT NOT NULL,
                    abilitiesJson TEXT NOT NULL,
                    movesJson TEXT NOT NULL,
                    loreScientific TEXT NOT NULL,
                    loreFolklore TEXT NOT NULL,
                    lorePoetic TEXT NOT NULL,
                    favorite INTEGER NOT NULL,
                    sourceType TEXT NOT NULL,
                    aiSource TEXT,
                    confidenceScore REAL,
                    drawableKey TEXT,
                    photoUri TEXT,
                    capturedAtMs INTEGER NOT NULL,
                    updatedAtMs INTEGER NOT NULL,
                    lastSyncError TEXT
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS index_sightings_ownerUid_syncState ON sightings (ownerUid, syncState)"
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS index_sightings_capturedAtMs ON sightings (capturedAtMs)"
            )
            sqlite.execSQL(
                """
                INSERT INTO sightings (
                    localId, ownerUid, syncState, speciesKey, commonName, scientificName,
                    rarity, habitat, diet, shortDescription, abilitiesJson, movesJson,
                    loreScientific, loreFolklore, lorePoetic, favorite, sourceType,
                    aiSource, confidenceScore, drawableKey, photoUri, capturedAtMs, updatedAtMs, lastSyncError
                ) VALUES (
                    'legacy_fox_1', NULL, 'LOCAL_ONLY', 'red_fox', 'Red Fox', 'Vulpes vulpes',
                    'UNCOMMON', 'Forests', 'Omnivore', 'Historical capture before technical details.',
                    '[{"name":"Agility","level":0.88}]', '[{"name":"Pounce","type":"Agile"}]',
                    'Sci', 'Folk', 'Poem', 1, 'scanned',
                    'OBSERVER', 0.87, NULL, NULL, 1700000000000, 1700000000000, NULL
                )
                """.trimIndent()
            )
            sqlite.version = 1
            sqlite.close()

            // 2. Open migrated v2 Room database
            val db = Room.databaseBuilder(context, WildDexDatabase::class.java, dbFile.absolutePath)
                .addMigrations(WildDexDatabase.MIGRATION_1_2)
                .allowMainThreadQueries()
                .build()
            try {
                val store = LocalSightingsStore(db)
                val migratedList = store.observeSightings(activeUid = null).first()
                assertEquals(1, migratedList.size)
                val legacy = migratedList.first()
                assertEquals("legacy_fox_1", legacy.id)
                assertEquals("Red Fox", legacy.commonName)
                assertEquals(0.87, legacy.confidenceScore!!, 0.001)
                assertNull(legacy.identificationDetails)

                // 3. Save a newly identified capture with full provenance and rename it
                val resolution = softMaxResolver.resolve(
                    listOf(ModelPredictionInput(index = 277, rawLabel = "red fox, Vulpes vulpes", score = 0.891f))
                ) as TaxonomicResolutionResult.Accepted
                val newCapture = OfflineWildlifeKnowledgeBase.composeEntry(
                    resolution = resolution,
                    index = index,
                    photoUri = "",
                    aiSource = AiEngineSource.SCOUT
                )
                val savedEntity = store.saveNewSighting(newCapture, activeUid = null)
                store.renameSighting(savedEntity.localId, "Rusty", favorite = true, activeUid = null)

                val reloaded = store.observeSightings(activeUid = null).first().first { it.id == savedEntity.localId }
                assertEquals("Rusty", reloaded.commonName)
                assertEquals("Scout", reloaded.identificationDetails!!.modelName)
                assertEquals(0.891, reloaded.identificationDetails!!.topScore!!, 0.0005)
                // Resolved identification remains independent of user nickname
                assertEquals("Red Fox", reloaded.identificationDetails!!.mapping!!.resolvedCommonName)
            } finally {
                db.close()
            }
        } finally {
            dbFile.delete()
        }
    }

    @Test
    fun `toCreateMap omits identificationDetails on legacy records and serializes bounded map when present`() {
        val legacyEntry = SpeciesEntry(
            speciesKey = "red_fox",
            commonName = "Red Fox",
            scientificName = "Vulpes vulpes",
            rarity = Rarity.UNCOMMON.name,
            habitat = "Forests",
            diet = "Omnivore",
            shortDescription = "Clever woodland fox.",
            lore = Lore("Sci", "Folk", "Poem"),
            sourceType = "scanned",
            aiSource = AiEngineSource.OBSERVER.storageKey,
            confidenceScore = 0.85,
            identificationDetails = null
        )
        val legacyMap = legacyEntry.toCreateMap("alice_uid")
        assertFalse(legacyMap.containsKey("identificationDetails"))

        val resolution = softMaxResolver.resolve(
            listOf(ModelPredictionInput(index = 277, rawLabel = "red fox, Vulpes vulpes", score = 0.90f))
        ) as TaxonomicResolutionResult.Accepted
        val newEntry = OfflineWildlifeKnowledgeBase.composeEntry(
            resolution = resolution,
            index = index,
            photoUri = "",
            aiSource = AiEngineSource.RANGER
        )
        val newMap = newEntry.toCreateMap("alice_uid")
        assertTrue(newMap.containsKey("identificationDetails"))
        @Suppress("UNCHECKED_CAST")
        val detailsMap = newMap["identificationDetails"] as Map<String, Any>
        assertEquals(IdentificationDetails.CURRENT_SCHEMA_VERSION, detailsMap["schemaVersion"])
        assertEquals("Ranger", detailsMap["modelName"])
        assertTrue(detailsMap["mapping"] is Map<*, *>)
    }
}
