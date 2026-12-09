package com.example.data.ai

import com.example.AppConfig
import com.example.data.classification.ClassificationIndex
import com.example.data.classification.ClassificationNode
import com.example.data.classification.TaxonomicResolutionResult
import com.example.data.models.Ability
import com.example.data.models.AiEngineSource
import com.example.data.models.Lore
import com.example.data.models.Move
import com.example.data.models.Rarity
import com.example.data.models.SpeciesEntry
import java.util.Locale

enum class WildlifeGroup(
    val defaultScientific: String,
    val defaultRarity: Rarity,
    val defaultHabitat: String,
    val defaultDiet: String,
    val defaultAbilities: List<Ability>,
    val defaultMoves: List<Move>
) {
    CANID(
        defaultScientific = "Canidae",
        defaultRarity = Rarity.UNCOMMON,
        defaultHabitat = "Forests, Grasslands & Neighborhoods",
        defaultDiet = "Omnivore",
        defaultAbilities = listOf(Ability("Keen Scent", 0.90f), Ability("Pack Sprint", 0.84f), Ability("Alert Ears", 0.86f)),
        defaultMoves = listOf(Move("Quick Dash", "Agile"), Move("Trail Track", "Stealth"), Move("Bark Echo", "Sound"))
    ),
    FELID(
        defaultScientific = "Felidae",
        defaultRarity = Rarity.UNCOMMON,
        defaultHabitat = "Woodlands, Savannas & Cozy Homes",
        defaultDiet = "Carnivore",
        defaultAbilities = listOf(Ability("Silent Stalk", 0.92f), Ability("Night Vision", 0.89f), Ability("Spring Leap", 0.87f)),
        defaultMoves = listOf(Move("Shadow Pounce", "Stealth"), Move("Razor Reflex", "Agile"), Move("Apex Focus", "Power"))
    ),
    RAPTOR(
        defaultScientific = "Accipitriformes",
        defaultRarity = Rarity.RARE,
        defaultHabitat = "Cliffs, Open Skies & Forest Canopies",
        defaultDiet = "Carnivore",
        defaultAbilities = listOf(Ability("Eagle Eye", 0.96f), Ability("Thermal Soar", 0.91f), Ability("Talon Grip", 0.88f)),
        defaultMoves = listOf(Move("Sky Dive", "Flying"), Move("Wind Slash", "Flying"), Move("Lock-On Gaze", "Stealth"))
    ),
    SONGBIRD(
        defaultScientific = "Passeriformes",
        defaultRarity = Rarity.COMMON,
        defaultHabitat = "Gardens, Woodlands & Hedgerows",
        defaultDiet = "Omnivore",
        defaultAbilities = listOf(Ability("Darting Flight", 0.85f), Ability("Melodic Call", 0.90f), Ability("Seed Spotter", 0.78f)),
        defaultMoves = listOf(Move("Dawn Chorus", "Sound"), Move("Flutter Dash", "Flying"), Move("Twig Hop", "Agile"))
    ),
    WATERFOWL(
        defaultScientific = "Anseriformes",
        defaultRarity = Rarity.COMMON,
        defaultHabitat = "Lakes, Marshes & Quiet Rivers",
        defaultDiet = "Omnivore",
        defaultAbilities = listOf(Ability("Waterproof Down", 0.86f), Ability("Paddle Glide", 0.82f), Ability("Flock Watch", 0.79f)),
        defaultMoves = listOf(Move("Ripple Glide", "Water"), Move("Splash Takeoff", "Flying"), Move("Marsh Call", "Sound"))
    ),
    SEABIRD(
        defaultScientific = "Charadriiformes",
        defaultRarity = Rarity.UNCOMMON,
        defaultHabitat = "Coasts, Polar Shores & Open Ocean",
        defaultDiet = "Carnivore",
        defaultAbilities = listOf(Ability("Ocean Endurance", 0.91f), Ability("Wave Dive", 0.87f), Ability("Salt Shield", 0.80f)),
        defaultMoves = listOf(Move("Tide Plunge", "Water"), Move("Gale Wing", "Flying"), Move("Harbor Cry", "Sound"))
    ),
    EXOTIC_BIRD(
        defaultScientific = "Aves",
        defaultRarity = Rarity.RARE,
        defaultHabitat = "Tropical Rain Forests, Savannas & Woodlands",
        defaultDiet = "Omnivore",
        defaultAbilities = listOf(Ability("Prism Plumage", 0.92f), Ability("Voice Mimic", 0.89f), Ability("Canopy Climb", 0.82f)),
        defaultMoves = listOf(Move("Echo Mimic", "Sound"), Move("Feather Flash", "Flying"), Move("Cracker Beak", "Power"))
    ),
    AMPHIBIAN(
        defaultScientific = "Amphibia",
        defaultRarity = Rarity.UNCOMMON,
        defaultHabitat = "Rainy Ponds, Mossy Logs & Wetlands",
        defaultDiet = "Insectivore",
        defaultAbilities = listOf(Ability("Spring Legs", 0.90f), Ability("Moss Camouflage", 0.86f), Ability("Aqua Skin", 0.84f)),
        defaultMoves = listOf(Move("Pond Vault", "Agile"), Move("Tongue Snap", "Water"), Move("Rain Chorus", "Sound"))
    ),
    LIZARD(
        defaultScientific = "Squamata",
        defaultRarity = Rarity.UNCOMMON,
        defaultHabitat = "Sunlit Rocks, Scrublands & Trees",
        defaultDiet = "Insectivore",
        defaultAbilities = listOf(Ability("Sun Charge", 0.83f), Ability("Wall Cling", 0.88f), Ability("Quick Dart", 0.86f)),
        defaultMoves = listOf(Move("Tail Whip", "Agile"), Move("Bask Boost", "Power"), Move("Scale Blend", "Stealth"))
    ),
    SNAKE(
        defaultScientific = "Serpentes",
        defaultRarity = Rarity.RARE,
        defaultHabitat = "Tall Grass, Forests & Desert Sands",
        defaultDiet = "Carnivore",
        defaultAbilities = listOf(Ability("Heat Sense", 0.92f), Ability("Silent Coil", 0.94f), Ability("Lightning Strike", 0.88f)),
        defaultMoves = listOf(Move("Coil Ambush", "Stealth"), Move("Sand Slither", "Agile"), Move("Fang Snap", "Power"))
    ),
    TURTLE(
        defaultScientific = "Testudines",
        defaultRarity = Rarity.UNCOMMON,
        defaultHabitat = "Reefs, Ponds & Sandy Banks",
        defaultDiet = "Omnivore",
        defaultAbilities = listOf(Ability("Iron Shell", 0.95f), Ability("Steady Swim", 0.80f), Ability("Long Endurance", 0.92f)),
        defaultMoves = listOf(Move("Shell Fortress", "Power"), Move("Current Drift", "Water"), Move("Snap Guard", "Water"))
    ),
    CROCODILIAN(
        defaultScientific = "Crocodylia",
        defaultRarity = Rarity.RARE,
        defaultHabitat = "Rivers, Estuaries & Swamps",
        defaultDiet = "Carnivore",
        defaultAbilities = listOf(Ability("Armored Hide", 0.95f), Ability("River Stealth", 0.92f), Ability("Crush Jaw", 0.96f)),
        defaultMoves = listOf(Move("River Ambush", "Water"), Move("Apex Bite", "Power"), Move("Low Ripple", "Stealth"))
    ),
    SHARK_RAY(
        defaultScientific = "Chondrichthyes",
        defaultRarity = Rarity.RARE,
        defaultHabitat = "Coastal Reefs & Deep Open Seas",
        defaultDiet = "Carnivore",
        defaultAbilities = listOf(Ability("Electro Sense", 0.95f), Ability("Torpedo Surge", 0.92f), Ability("Ocean Mastery", 0.90f)),
        defaultMoves = listOf(Move("Tidal Surge", "Water"), Move("Fin Slice", "Power"), Move("Deep Patrol", "Stealth"))
    ),
    FISH(
        defaultScientific = "Actinopterygii",
        defaultRarity = Rarity.COMMON,
        defaultHabitat = "Streams, Reefs, Lakes & Coastal Waters",
        defaultDiet = "Omnivore",
        defaultAbilities = listOf(Ability("Stream Swim", 0.84f), Ability("Lateral Sense", 0.80f), Ability("Quick Turn", 0.83f)),
        defaultMoves = listOf(Move("Aqua Dart", "Water"), Move("Stream Leap", "Agile"), Move("Bubble Burst", "Water"))
    ),
    MARINE_MAMMAL(
        defaultScientific = "Cetacea",
        defaultRarity = Rarity.RARE,
        defaultHabitat = "Open Oceans, Bays & Kelp Forests",
        defaultDiet = "Carnivore",
        defaultAbilities = listOf(Ability("Sonar Echo", 0.94f), Ability("Deep Dive", 0.92f), Ability("Pod Teamwork", 0.90f)),
        defaultMoves = listOf(Move("Wave Breach", "Water"), Move("Sonar Pulse", "Sound"), Move("Hydro Glide", "Agile"))
    ),
    BUTTERFLY_MOTH(
        defaultScientific = "Lepidoptera",
        defaultRarity = Rarity.UNCOMMON,
        defaultHabitat = "Wildflower Meadows & Forest Edges",
        defaultDiet = "Herbivore",
        defaultAbilities = listOf(Ability("Pollen Finder", 0.88f), Ability("Wing Dazzle", 0.86f), Ability("Breeze Ride", 0.84f)),
        defaultMoves = listOf(Move("Petal Flutter", "Flying"), Move("Wing Mirage", "Agile"), Move("Nectar Sip", "Flying"))
    ),
    POLLINATOR(
        defaultScientific = "Hymenoptera",
        defaultRarity = Rarity.COMMON,
        defaultHabitat = "Clover Fields, Orchards & Gardens",
        defaultDiet = "Herbivore",
        defaultAbilities = listOf(Ability("Hive Compass", 0.92f), Ability("Rapid Wing", 0.88f), Ability("Nectar Radar", 0.90f)),
        defaultMoves = listOf(Move("Pollen Whirl", "Flying"), Move("Hive Hum", "Sound"), Move("Swift Sting", "Agile"))
    ),
    INSECT(
        defaultScientific = "Insecta",
        defaultRarity = Rarity.COMMON,
        defaultHabitat = "Leaf Litter, Bark & Meadow Stems",
        defaultDiet = "Herbivore",
        defaultAbilities = listOf(Ability("Chitin Armor", 0.85f), Ability("Mini Titan", 0.88f), Ability("Grip Claws", 0.82f)),
        defaultMoves = listOf(Move("Shell Ram", "Power"), Move("Leaf Camouflage", "Stealth"), Move("Wing Buzz", "Flying"))
    ),
    ARACHNID(
        defaultScientific = "Arachnida",
        defaultRarity = Rarity.UNCOMMON,
        defaultHabitat = "Tree Hollows, Desert Stones & Gardens",
        defaultDiet = "Carnivore",
        defaultAbilities = listOf(Ability("Vibration Sense", 0.92f), Ability("Silk Craft", 0.90f), Ability("Ambush Patience", 0.88f)),
        defaultMoves = listOf(Move("Silk Snare", "Stealth"), Move("Shadow Step", "Agile"), Move("Pincer Clamp", "Power"))
    ),
    CRUSTACEAN(
        defaultScientific = "Crustacea",
        defaultRarity = Rarity.UNCOMMON,
        defaultHabitat = "Tide Pools, Rocky Coasts & Seafloors",
        defaultDiet = "Omnivore",
        defaultAbilities = listOf(Ability("Claw Clamp", 0.89f), Ability("Tide Armor", 0.87f), Ability("Sideways Sprint", 0.84f)),
        defaultMoves = listOf(Move("Pincer Snap", "Power"), Move("Sand Burrow", "Stealth"), Move("Tide Scuttle", "Water"))
    ),
    MARINE_INVERTEBRATE(
        defaultScientific = "Invertebrata",
        defaultRarity = Rarity.RARE,
        defaultHabitat = "Coral Gardens, Tide Pools & Seafloors",
        defaultDiet = "Omnivore",
        defaultAbilities = listOf(Ability("Shape Shift", 0.92f), Ability("Tide Drift", 0.88f), Ability("Natural Shield", 0.86f)),
        defaultMoves = listOf(Move("Jet Dash", "Water"), Move("Ink Mirage", "Stealth"), Move("Grip Surge", "Power"))
    ),
    PRIMATE(
        defaultScientific = "Primates",
        defaultRarity = Rarity.RARE,
        defaultHabitat = "Rainforest Canopies & Mountain Woods",
        defaultDiet = "Omnivore",
        defaultAbilities = listOf(Ability("Branch Acrobat", 0.93f), Ability("Sharp Mind", 0.95f), Ability("Troop Bond", 0.88f)),
        defaultMoves = listOf(Move("Canopy Swing", "Agile"), Move("Clever Trick", "Stealth"), Move("Troop Call", "Sound"))
    ),
    URSINE(
        defaultScientific = "Ursidae",
        defaultRarity = Rarity.RARE,
        defaultHabitat = "Pine Forests, Rivers & Arctic Ice",
        defaultDiet = "Omnivore",
        defaultAbilities = listOf(Ability("Titan Strength", 0.96f), Ability("Super Sniff", 0.93f), Ability("River Catch", 0.86f)),
        defaultMoves = listOf(Move("Heavy Slam", "Power"), Move("Timber Roar", "Sound"), Move("Salmon Swipe", "Water"))
    ),
    UNGULATE(
        defaultScientific = "Ungulata",
        defaultRarity = Rarity.UNCOMMON,
        defaultHabitat = "Meadows, Forests & Open Plains",
        defaultDiet = "Herbivore",
        defaultAbilities = listOf(Ability("Bound Stride", 0.90f), Ability("Horizon Watch", 0.87f), Ability("Herd Guard", 0.82f)),
        defaultMoves = listOf(Move("Meadow Leap", "Agile"), Move("Horn Charge", "Power"), Move("Alert Stomp", "Sound"))
    ),
    PACHYDERM(
        defaultScientific = "Proboscidea",
        defaultRarity = Rarity.LEGENDARY,
        defaultHabitat = "Savannas, River Valleys & Forests",
        defaultDiet = "Herbivore",
        defaultAbilities = listOf(Ability("Earth Shaker", 0.98f), Ability("Deep Memory", 0.96f), Ability("Herd Shield", 0.92f)),
        defaultMoves = listOf(Move("Seismic Stomp", "Power"), Move("Trumpet Echo", "Sound"), Move("Trunk Surge", "Water"))
    ),
    MARSUPIAL(
        defaultScientific = "Marsupialia",
        defaultRarity = Rarity.RARE,
        defaultHabitat = "Eucalyptus Woods & Outback Scrub",
        defaultDiet = "Herbivore",
        defaultAbilities = listOf(Ability("Elastic Bound", 0.91f), Ability("Pouch Shield", 0.85f), Ability("Leaf Focus", 0.82f)),
        defaultMoves = listOf(Move("Outback Vault", "Agile"), Move("Tail Balance", "Power"), Move("Tree Hug", "Stealth"))
    ),
    EQUINE(
        defaultScientific = "Equidae",
        defaultRarity = Rarity.COMMON,
        defaultHabitat = "Pastures, Prairies & Highlands",
        defaultDiet = "Herbivore",
        defaultAbilities = listOf(Ability("Gallop Surge", 0.92f), Ability("Iron Hoof", 0.86f), Ability("Stamina", 0.90f)),
        defaultMoves = listOf(Move("Thunder Gallop", "Agile"), Move("Hoof Kick", "Power"), Move("Plains Whinny", "Sound"))
    ),
    GENERAL_MAMMAL(
        defaultScientific = "Mammalia",
        defaultRarity = Rarity.COMMON,
        defaultHabitat = "Backyards, Burrows & Woodland Floors",
        defaultDiet = "Omnivore",
        defaultAbilities = listOf(Ability("Burrow Dash", 0.88f), Ability("Whisker Radar", 0.84f), Ability("Keen Senses", 0.82f)),
        defaultMoves = listOf(Move("Zigzag Sprint", "Agile"), Move("Leaf Dodge", "Stealth"), Move("Alert Call", "Sound"))
    ),
    GENERAL_BIRD(
        defaultScientific = "Aves",
        defaultRarity = Rarity.COMMON,
        defaultHabitat = "Woodlands, Skies & Wetlands",
        defaultDiet = "Omnivore",
        defaultAbilities = listOf(Ability("Swift Wing", 0.87f), Ability("Horizon Gaze", 0.85f), Ability("Feather Glide", 0.83f)),
        defaultMoves = listOf(Move("Sky Swoop", "Flying"), Move("Wind Gust", "Flying"), Move("Dawn Call", "Sound"))
    ),
    GENERAL_REPTILE(
        defaultScientific = "Reptilia",
        defaultRarity = Rarity.UNCOMMON,
        defaultHabitat = "Warm Rocks, Scrublands & Forest Edges",
        defaultDiet = "Carnivore",
        defaultAbilities = listOf(Ability("Scale Armor", 0.86f), Ability("Sun Bask", 0.84f), Ability("Silent Stalk", 0.85f)),
        defaultMoves = listOf(Move("Scale Guard", "Power"), Move("Quick Dart", "Agile"), Move("Shadow Blend", "Stealth"))
    ),
    GENERAL_WILDLIFE(
        defaultScientific = "Animalia",
        defaultRarity = Rarity.COMMON,
        defaultHabitat = "Natural Habitats & Wild Landscapes",
        defaultDiet = "Varied",
        defaultAbilities = listOf(Ability("Wild Instinct", 0.85f), Ability("Keen Awareness", 0.82f), Ability("Adaptive Stride", 0.80f)),
        defaultMoves = listOf(Move("Wild Dash", "Agile"), Move("Habitat Blend", "Stealth"), Move("Alert Call", "Sound"))
    )
}

/**
 * Curated Pokédex profile content kept independently from classification definitions.
 * Mapped profiles hold their canonical WildDex node ID; the 3 unmapped starter-style profiles
 * (Common Raven, Honeybee, Green Tree Frog) retain `canonicalNodeId = null` without inventing nodes.
 */
data class ExactSpeciesProfile(
    val canonicalNodeId: String?,
    val commonName: String,
    val scientificName: String,
    val group: WildlifeGroup,
    val rarity: Rarity,
    val habitat: String,
    val diet: String,
    val shortDescription: String,
    val abilities: List<Ability>,
    val moves: List<Move>,
    val lore: Lore
)

object OfflineWildlifeKnowledgeBase {

    private val curatedProfiles: List<ExactSpeciesProfile> = buildCuratedProfiles()

    private val profilesByNodeId: Map<String, ExactSpeciesProfile> = curatedProfiles
        .mapNotNull { profile -> profile.canonicalNodeId?.let { it to profile } }
        .toMap()

    private val profilesByNormalizedName: Map<String, ExactSpeciesProfile> = curatedProfiles
        .associateBy { it.commonName.lowercase(Locale.US) }

    /**
     * Primary-hierarchy taxon node ID -> presentation template mapping.
     * Strictly uses biological ancestry (`ancestor_path`); never secondary groupings.
     */
    private val cladeTemplatesByNodeId: Map<String, WildlifeGroup> = mapOf(
        "wdx:node:canine" to WildlifeGroup.CANID,
        "wdx:node:feline" to WildlifeGroup.FELID,
        "wdx:node:bird_of_prey" to WildlifeGroup.RAPTOR,
        "wdx:node:passerine" to WildlifeGroup.SONGBIRD,
        "wdx:node:waterfowl" to WildlifeGroup.WATERFOWL,
        "wdx:node:aquatic_bird" to WildlifeGroup.SEABIRD,
        "wdx:node:seabird" to WildlifeGroup.SEABIRD,
        "wdx:node:parrot" to WildlifeGroup.EXOTIC_BIRD,
        "wdx:node:gallinaceous_bird" to WildlifeGroup.EXOTIC_BIRD,
        "wdx:node:amphibian" to WildlifeGroup.AMPHIBIAN,
        "wdx:node:lizard" to WildlifeGroup.LIZARD,
        "wdx:node:snake" to WildlifeGroup.SNAKE,
        "wdx:node:turtle" to WildlifeGroup.TURTLE,
        "wdx:node:crocodilian_reptile" to WildlifeGroup.CROCODILIAN,
        "wdx:node:cartilaginous_fish" to WildlifeGroup.SHARK_RAY,
        "wdx:node:fish" to WildlifeGroup.FISH,
        "wdx:node:cetacean" to WildlifeGroup.MARINE_MAMMAL,
        "wdx:node:lepidopterous_insect" to WildlifeGroup.BUTTERFLY_MOTH,
        "wdx:node:butterfly" to WildlifeGroup.BUTTERFLY_MOTH,
        "wdx:node:hymenopterous_insect" to WildlifeGroup.POLLINATOR,
        "wdx:node:bee" to WildlifeGroup.POLLINATOR,
        "wdx:node:insect" to WildlifeGroup.INSECT,
        "wdx:node:arachnid" to WildlifeGroup.ARACHNID,
        "wdx:node:crustacean" to WildlifeGroup.CRUSTACEAN,
        "wdx:node:mollusk" to WildlifeGroup.MARINE_INVERTEBRATE,
        "wdx:node:cnidarian" to WildlifeGroup.MARINE_INVERTEBRATE,
        "wdx:node:echinoderm" to WildlifeGroup.MARINE_INVERTEBRATE,
        "wdx:node:primate" to WildlifeGroup.PRIMATE,
        "wdx:node:bear" to WildlifeGroup.URSINE,
        "wdx:node:proboscidean" to WildlifeGroup.PACHYDERM,
        "wdx:node:marsupial" to WildlifeGroup.MARSUPIAL,
        "wdx:node:equine" to WildlifeGroup.EQUINE,
        "wdx:node:ungulate" to WildlifeGroup.UNGULATE,
        "wdx:node:mammal" to WildlifeGroup.GENERAL_MAMMAL,
        "wdx:node:bird" to WildlifeGroup.GENERAL_BIRD,
        "wdx:node:reptile" to WildlifeGroup.GENERAL_REPTILE,
        "wdx:node:animal" to WildlifeGroup.GENERAL_WILDLIFE
    )

    fun allCuratedProfiles(): List<ExactSpeciesProfile> = curatedProfiles

    fun curatedProfileForNodeId(nodeId: String): ExactSpeciesProfile? = profilesByNodeId[nodeId]

    fun curatedProfileByCommonName(commonName: String): ExactSpeciesProfile? =
        profilesByNormalizedName[commonName.trim().lowercase(Locale.US)]

    fun formatDisplayName(node: ClassificationNode): String {
        profilesByNodeId[node.id]?.let { return it.commonName }
        return toDisplayTitle(node.canonicalName)
    }

    fun composeEntry(
        resolution: TaxonomicResolutionResult.Accepted,
        index: ClassificationIndex,
        photoUri: String,
        aiSource: AiEngineSource
    ): SpeciesEntry {
        val node = resolution.node
        val clampedConfidence = resolution.confidence.toDouble()
            .takeIf { it.isFinite() }
            ?.coerceIn(0.0, 1.0)

        // 1. Prefer handwritten Pokédex profile keyed to the canonical classification node ID.
        profilesByNodeId[node.id]?.let { exact ->
            val provenance = IdentificationProvenanceBuilder.buildForOfflineResolution(
                resolution = resolution,
                index = index,
                aiSource = aiSource,
                resolvedCommonName = exact.commonName,
                resolvedScientificName = exact.scientificName
            )
            return SpeciesEntry(
                speciesKey = buildSlug(exact.commonName),
                commonName = exact.commonName,
                scientificName = exact.scientificName,
                rarity = exact.rarity.name,
                habitat = exact.habitat,
                diet = exact.diet,
                shortDescription = exact.shortDescription,
                abilities = exact.abilities,
                moves = exact.moves,
                lore = exact.lore,
                favorite = false,
                sourceType = "scanned",
                aiSource = aiSource.storageKey,
                confidenceScore = clampedConfidence,
                photoUri = photoUri,
                identificationDetails = provenance
            )
        }

        // 2. Otherwise synthesize cohesive Pokédex presentation strictly from primary-hierarchy ancestry + index gloss.
        val template = presentationTemplateForNode(node)
        val displayName = toDisplayTitle(node.canonicalName)
        val scientific = index.scientificLabelForNode(node)
        val rawDefinition = node.definition.trim()
        val clueHint = resolution.supportingClues
            .firstOrNull { !it.startsWith(node.canonicalName, ignoreCase = true) }

        val shortDesc = buildString {
            if (rawDefinition.isNotBlank()) {
                val sentence = rawDefinition.replaceFirstChar { it.titlecase(Locale.US) }
                    .let { if (it.endsWith(".")) it else "$it." }
                append(sentence)
            } else {
                append("$displayName spotted in the wild and logged by ${AppConfig.APP_NAME}'s offline guide.")
            }
            if (!clueHint.isNullOrBlank()) {
                append(" Field cues matched $clueHint.")
            }
        }.take(500)

        val scientificLore = if (rawDefinition.isNotBlank()) {
            "$displayName ($scientific): ${rawDefinition.replaceFirstChar { it.lowercase(Locale.US) }}. " +
                "Often found in ${template.defaultHabitat.lowercase(Locale.US)}."
        } else {
            "$displayName belongs to $scientific, thriving across ${template.defaultHabitat.lowercase(Locale.US)} " +
                "with a ${template.defaultDiet.lowercase(Locale.US)} lifestyle."
        }

        val resolvedCommon = displayName.take(80)
        val resolvedScientific = scientific.take(100)
        val provenance = IdentificationProvenanceBuilder.buildForOfflineResolution(
            resolution = resolution,
            index = index,
            aiSource = aiSource,
            resolvedCommonName = resolvedCommon,
            resolvedScientificName = resolvedScientific
        )

        return SpeciesEntry(
            speciesKey = buildSlug(displayName),
            commonName = resolvedCommon,
            scientificName = resolvedScientific,
            rarity = template.defaultRarity.name,
            habitat = template.defaultHabitat.take(160),
            diet = template.defaultDiet.take(80),
            shortDescription = shortDesc,
            abilities = template.defaultAbilities,
            moves = template.defaultMoves,
            lore = Lore(
                scientific = scientificLore,
                folklore = "Field trainers prize sightings of $displayName for its signature ${template.defaultAbilities.first().name.lowercase(Locale.US)} in the wild.",
                poetic = "A quiet flash of wild life—$displayName moving in rhythm with its natural home."
            ),
            favorite = false,
            sourceType = "scanned",
            aiSource = aiSource.storageKey,
            confidenceScore = clampedConfidence,
            photoUri = photoUri,
            identificationDetails = provenance
        )
    }

    internal fun presentationTemplateForNode(node: ClassificationNode): WildlifeGroup {
        for (i in node.ancestorPath.indices.reversed()) {
            cladeTemplatesByNodeId[node.ancestorPath[i]]?.let { return it }
        }
        return WildlifeGroup.GENERAL_WILDLIFE
    }

    private fun toDisplayTitle(input: String): String {
        val cleaned = input.trim().replace('_', ' ')
        return cleaned.split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                if (word.any { it.isUpperCase() } && word.any { it.isLowerCase() }) {
                    word
                } else {
                    word.lowercase(Locale.US).replaceFirstChar { ch -> ch.titlecase(Locale.US) }
                }
            }
    }

    private fun buildSlug(name: String): String =
        name.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "wild_creature" }
            .take(60)

    private fun buildCuratedProfiles(): List<ExactSpeciesProfile> = listOf(
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:red_fox",
            commonName = "Red Fox",
            scientificName = "Vulpes vulpes",
            group = WildlifeGroup.CANID,
            rarity = Rarity.UNCOMMON,
            habitat = "Forests, Meadows & Parks",
            diet = "Omnivore",
            shortDescription = "A quick, clever woodland runner with a bright russet coat and white-tipped tail.",
            abilities = listOf(Ability("Agility", 0.88f), Ability("Night Vision", 0.82f), Ability("Stealth", 0.91f)),
            moves = listOf(Move("Pounce", "Agile"), Move("Quick Dash", "Speed"), Move("Forest Blend", "Stealth")),
            lore = Lore(
                scientific = "Red foxes thrive across forests, farms, and city edges thanks to sharp hearing and adaptable diets.",
                folklore = "Folklore celebrates foxes as clever woodland spirits able to outwit larger rivals.",
                poetic = "A flicker of amber flame drifting silently across the twilight meadow."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:arctic_fox",
            commonName = "Arctic Fox",
            scientificName = "Vulpes lagopus",
            group = WildlifeGroup.CANID,
            rarity = Rarity.RARE,
            habitat = "Arctic Tundra & Snowy Plains",
            diet = "Omnivore",
            shortDescription = "A snow-coated tundra scout whose dense winter fur shields it against freezing winds.",
            abilities = listOf(Ability("Frost Coat", 0.95f), Ability("Snow Sense", 0.89f), Ability("Swift Paw", 0.84f)),
            moves = listOf(Move("Snow Dive", "Stealth"), Move("Frost Dash", "Agile"), Move("Burrow Guard", "Power")),
            lore = Lore(
                scientific = "Arctic foxes shift coat color seasonally—pure white in winter snow and earthy brown in summer.",
                folklore = "Northern tales tell of Arctic foxes sweeping snowstorms into the night sky with their fluffy tails.",
                poetic = "A whisper of snowfall darting beneath aurora-lit skies."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:timber_wolf",
            commonName = "Grey Wolf",
            scientificName = "Canis lupus",
            group = WildlifeGroup.CANID,
            rarity = Rarity.RARE,
            habitat = "Northern Forests, Mountains & Tundra",
            diet = "Carnivore",
            shortDescription = "A tireless pack strategist built for long-distance travel and coordinated hunts.",
            abilities = listOf(Ability("Pack Tactics", 0.95f), Ability("Endurance", 0.94f), Ability("Howl Relay", 0.88f)),
            moves = listOf(Move("Moon Howl", "Sound"), Move("Pack Blitz", "Agile"), Move("Fang Crunch", "Power")),
            lore = Lore(
                scientific = "Grey wolves communicate across kilometers through layered howls, scent trails, and subtle ear signals.",
                folklore = "Legends cast the wolf as a loyal guardian of wild mountain passes and ancient woods.",
                poetic = "A silver shadow running free along the moonlit ridge."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:dog",
            commonName = "Domestic Dog",
            scientificName = "Canis lupus familiaris",
            group = WildlifeGroup.CANID,
            rarity = Rarity.COMMON,
            habitat = "Homes, Parks & Trails",
            diet = "Omnivore",
            shortDescription = "A loyal, keen-nosed companion famed for boundless energy and instant teamwork.",
            abilities = listOf(Ability("Loyal Heart", 0.96f), Ability("Super Sniff", 0.90f), Ability("Trail Sprint", 0.84f)),
            moves = listOf(Move("Happy Fetch", "Agile"), Move("Alert Bark", "Sound"), Move("Tail Tornado", "Power")),
            lore = Lore(
                scientific = "Dogs read human gestures and vocal tones better than almost any other mammal on Earth.",
                folklore = "Across cultures, dogs stand as steadfast partners watching over camps and travelers.",
                poetic = "A joyful streak of paws racing ahead on every sunlit trail."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:domestic_cat",
            commonName = "Domestic Cat",
            scientificName = "Felis catus",
            group = WildlifeGroup.FELID,
            rarity = Rarity.COMMON,
            habitat = "Gardens, Rooftops & Sunlit Homes",
            diet = "Carnivore",
            shortDescription = "A nimble, silent acrobat with retractable claws and sharp twilight vision.",
            abilities = listOf(Ability("Acrobatics", 0.93f), Ability("Silent Step", 0.91f), Ability("Night Eyes", 0.88f)),
            moves = listOf(Move("Velvet Pounce", "Stealth"), Move("High Vault", "Agile"), Move("Purr Calm", "Sound")),
            lore = Lore(
                scientific = "Cats use sensitive whiskers and flexible spines to land upright from surprising leaps.",
                folklore = "Old harbor and temple tales honor cats as watchful keepers of peace and luck.",
                poetic = "Liquid grace curled neatly in a square of afternoon gold."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:tiger",
            commonName = "Bengal Tiger",
            scientificName = "Panthera tigris",
            group = WildlifeGroup.FELID,
            rarity = Rarity.LEGENDARY,
            habitat = "Tropical Forests & Mangroves",
            diet = "Carnivore",
            shortDescription = "A powerhouse wild cat whose bold dark stripes act like natural camouflage in tall sunlit grass.",
            abilities = listOf(Ability("Strength", 0.99f), Ability("Ambush", 0.93f), Ability("Swim Power", 0.88f)),
            moves = listOf(Move("Apex Leap", "Power"), Move("Thunder Roar", "Sound"), Move("Shadow Stalk", "Stealth")),
            lore = Lore(
                scientific = "Tigers are powerful swimmers capable of crossing wide rivers and cooling off in forest pools.",
                folklore = "Across Asia, the tiger stands as an enduring emblem of courage and guardianship.",
                poetic = "Striped thunder stepping softly through emerald ferns under shafts of gold."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:lion",
            commonName = "African Lion",
            scientificName = "Panthera leo",
            group = WildlifeGroup.FELID,
            rarity = Rarity.LEGENDARY,
            habitat = "Savannas & Open Grasslands",
            diet = "Carnivore",
            shortDescription = "The savanna's pride-living apex cat whose deep roar carries miles across open plains.",
            abilities = listOf(Ability("Pride Leader", 0.96f), Ability("Titan Force", 0.95f), Ability("Savanna Roar", 0.94f)),
            moves = listOf(Move("Savanna Roar", "Sound"), Move("Solar Charge", "Power"), Move("Pride Pounce", "Agile")),
            lore = Lore(
                scientific = "Lions are the only cats that live in structured social groups called prides.",
                folklore = "Stories worldwide hail the lion as a symbol of golden courage and nobility.",
                poetic = "A golden mane catching the breeze as dusk settles over the acacia plain."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:snow_leopard",
            commonName = "Snow Leopard",
            scientificName = "Panthera uncia",
            group = WildlifeGroup.FELID,
            rarity = Rarity.LEGENDARY,
            habitat = "High Alpine Cliffs & Snowy Ridges",
            diet = "Carnivore",
            shortDescription = "Known as the ghost of the mountains, built with a long balancing tail for cliffside leaps.",
            abilities = listOf(Ability("Cliff Ghost", 0.98f), Ability("Frost Endurance", 0.94f), Ability("Long Vault", 0.92f)),
            moves = listOf(Move("Ridge Leap", "Agile"), Move("Mist Stalk", "Stealth"), Move("Alpine Strike", "Power")),
            lore = Lore(
                scientific = "Snow leopards can leap horizontally up to 15 meters across rocky mountain ravines.",
                folklore = "Mountain villages call it the silent spirit of the highest snowy peaks.",
                poetic = "Silver-spotted mist vanishing effortlessly between cloud-kissed crags."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:cheetah",
            commonName = "Cheetah",
            scientificName = "Acinonyx jubatus",
            group = WildlifeGroup.FELID,
            rarity = Rarity.RARE,
            habitat = "Open Savannas & Dry Brush",
            diet = "Carnivore",
            shortDescription = "Earth's fastest land sprinter, accelerating from standstill to highway speed in seconds.",
            abilities = listOf(Ability("Hyper Sprint", 0.99f), Ability("Tail Rudder", 0.92f), Ability("Daylight Focus", 0.87f)),
            moves = listOf(Move("Mach Dash", "Agile"), Move("Dust Turn", "Agile"), Move("Precision Trip", "Power")),
            lore = Lore(
                scientific = "Semi-retractable claws act like running cleats, giving cheetahs unmatched sprint traction.",
                folklore = "Ancient trainers revered cheetahs as swift winds shaped into spotted fur.",
                poetic = "A blur of gold and ink outracing its own shadow across the grass."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = null, // No Common Raven node in Classification Index v0.1.0; retained for online Gemini / starter compatibility.
            commonName = "Common Raven",
            scientificName = "Corvus corax",
            group = WildlifeGroup.SONGBIRD,
            rarity = Rarity.RARE,
            habitat = "Mountains, Pine Woods & Cliffs",
            diet = "Omnivore",
            shortDescription = "A large, glossy-black bird famous for solving puzzles, soaring in wind, and mimicking sounds.",
            abilities = listOf(Ability("Brainpower", 0.98f), Ability("Soaring", 0.85f), Ability("Voice Mimic", 0.94f)),
            moves = listOf(Move("Sky Dive", "Flying"), Move("Echo Call", "Sound"), Move("Tool Trick", "Stealth")),
            lore = Lore(
                scientific = "Ravens use tools, remember faces for years, and play acrobatic games in mountain updrafts.",
                folklore = "Legends often portray ravens as keen-eyed messengers watching over high passes.",
                poetic = "An obsidian wing against the bright morning sky, carrying secrets in a resonant call."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:bald_eagle",
            commonName = "Bald Eagle",
            scientificName = "Haliaeetus leucocephalus",
            group = WildlifeGroup.RAPTOR,
            rarity = Rarity.RARE,
            habitat = "Lakes, Rivers & Coastal Pines",
            diet = "Carnivore",
            shortDescription = "A sharp-eyed fish eagle with massive wingspan and precision river-skimming talons.",
            abilities = listOf(Ability("Eagle Vision", 0.98f), Ability("River Swoop", 0.92f), Ability("Gale Wings", 0.90f)),
            moves = listOf(Move("Talon Plunge", "Flying"), Move("Gust Sweep", "Flying"), Move("Piercing Cry", "Sound")),
            lore = Lore(
                scientific = "Bald eagles can spot a fish from over a kilometer away and lock talons during steep dives.",
                folklore = "Revered as a skyward guardian symbolizing clear sight and fierce freedom.",
                poetic = "Snow-white crown wheeling high above mirrored mountain waters."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:king_penguin",
            commonName = "King Penguin",
            scientificName = "Aptenodytes patagonicus",
            group = WildlifeGroup.SEABIRD,
            rarity = Rarity.RARE,
            habitat = "Sub-Antarctic Islands & Southern Oceans",
            diet = "Carnivore",
            shortDescription = "A regal ocean diver sporting golden ear patches and torpedo-like underwater speed.",
            abilities = listOf(Ability("Deep Torpedo", 0.94f), Ability("Cold Armor", 0.93f), Ability("Colony Sync", 0.86f)),
            moves = listOf(Move("Ice Slide", "Agile"), Move("Abyss Dive", "Water"), Move("Trumpet Call", "Sound")),
            lore = Lore(
                scientific = "King penguins routinely dive over 300 meters deep into icy seas in search of lanternfish.",
                folklore = "Sailors marveled at their upright posture, calling them royal sentinels of the southern foam.",
                poetic = "A crest of sunrise gold standing tall amid the silver mist of polar waves."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:hummingbird",
            commonName = "Hummingbird",
            scientificName = "Trochilidae",
            group = WildlifeGroup.SONGBIRD,
            rarity = Rarity.RARE,
            habitat = "Flower Gardens & Cloud Forests",
            diet = "Herbivore",
            shortDescription = "An iridescent aerial jewel capable of hovering still and even flying backward.",
            abilities = listOf(Ability("Hover Engine", 0.98f), Ability("Jewel Flash", 0.90f), Ability("Hyper Reflex", 0.95f)),
            moves = listOf(Move("Nectar Dart", "Flying"), Move("Wing Hum", "Sound"), Move("Reverse Zip", "Agile")),
            lore = Lore(
                scientific = "Hummingbirds beat their wings 50+ times a second, tracing figure-eight loops in midair.",
                folklore = "Stories describe them as sunlit sparks carrying joy between blossoms.",
                poetic = "A flying emerald suspended in a beam of morning light."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:flamingo",
            commonName = "Flamingo",
            scientificName = "Phoenicopterus",
            group = WildlifeGroup.WATERFOWL,
            rarity = Rarity.UNCOMMON,
            habitat = "Shallow Lagoons & Salt Lakes",
            diet = "Omnivore",
            shortDescription = "A tall coral-pink wader known for balancing effortlessly on one slender leg.",
            abilities = listOf(Ability("One-Leg Zen", 0.92f), Ability("Filter Feast", 0.85f), Ability("Flock Harmony", 0.88f)),
            moves = listOf(Move("Lagoon Waltz", "Water"), Move("Rose Wing", "Flying"), Move("Chorus Honk", "Sound")),
            lore = Lore(
                scientific = "Flamingos gain their vivid pink hue from natural carotenoid pigments in lagoon algae and shrimp.",
                folklore = "Travelers likened flocks taking flight at sunset to living ribbons of flame.",
                poetic = "A brushstroke of rose balanced calmly upon glassy salt water."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:peacock",
            commonName = "Peacock",
            scientificName = "Pavo cristatus",
            group = WildlifeGroup.EXOTIC_BIRD,
            rarity = Rarity.RARE,
            habitat = "Forest Clearings & Shaded Groves",
            diet = "Omnivore",
            shortDescription = "Dazzles rivals and spectators alike by fanning out a shimmering crown of emerald eyespots.",
            abilities = listOf(Ability("Dazzle Fan", 0.96f), Ability("Keen Watch", 0.86f), Ability("Echo Cry", 0.85f)),
            moves = listOf(Move("Prism Display", "Power"), Move("Feather Gust", "Flying"), Move("Forest Call", "Sound")),
            lore = Lore(
                scientific = "Microscopic feather ridges bend light like tiny prisms to create metallic blues and greens.",
                folklore = "Celebrated in art and myth as a herald of rainstorms and royal grace.",
                poetic = "A living constellation of sapphire eyes unfurling beneath the banyan shade."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:monarch_butterfly",
            commonName = "Monarch Butterfly",
            scientificName = "Danaus plexippus",
            group = WildlifeGroup.BUTTERFLY_MOTH,
            rarity = Rarity.UNCOMMON,
            habitat = "Sunny Meadows & Migration Flyways",
            diet = "Herbivore",
            shortDescription = "An orange-and-black glider famous for navigating continent-spanning seasonal migrations.",
            abilities = listOf(Ability("Sky Compass", 0.96f), Ability("Thermal Glide", 0.88f), Ability("Warning Wing", 0.84f)),
            moves = listOf(Move("Solar Glide", "Flying"), Move("Pollen Drift", "Agile"), Move("Bright Mirage", "Stealth")),
            lore = Lore(
                scientific = "Monarchs use a built-in sun compass and magnetic sense to travel thousands of kilometers.",
                folklore = "Autumn skies filled with monarchs are greeted as warm messengers of returning seasons.",
                poetic = "Stained-glass wings riding golden currents above autumn fields."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = null, // Generic `wdx:node:bee` exists in index, not Apis mellifera specifically.
            commonName = "Honeybee",
            scientificName = "Apis mellifera",
            group = WildlifeGroup.POLLINATOR,
            rarity = Rarity.COMMON,
            habitat = "Wildflower Fields, Orchards & Hives",
            diet = "Herbivore",
            shortDescription = "A tireless pollinator that shares flower coordinates using rhythmic waggle dances.",
            abilities = listOf(Ability("Waggle Map", 0.94f), Ability("Pollination Boost", 0.95f), Ability("Hive Unity", 0.90f)),
            moves = listOf(Move("Pollen Whirl", "Flying"), Move("Waggle Signal", "Sound"), Move("Guard Sting", "Agile")),
            lore = Lore(
                scientific = "Honeybees see ultraviolet flower patterns invisible to humans and communicate direction via dance.",
                folklore = "Keepers of orchards have long honored bees as tiny architects of sweetness and bloom.",
                poetic = "A golden hum stitching meadow blossoms together under summer sun."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = null, // Generic `wdx:node:tree_frog` exists in index, not Hyla cinerea specifically.
            commonName = "Green Tree Frog",
            scientificName = "Hyla cinerea",
            group = WildlifeGroup.AMPHIBIAN,
            rarity = Rarity.UNCOMMON,
            habitat = "Reeds, Rainy Leaves & Garden Ponds",
            diet = "Insectivore",
            shortDescription = "A bright emerald climber with sticky toe pads that let it perch on smooth vertical leaves.",
            abilities = listOf(Ability("Suction Pads", 0.92f), Ability("Leaf Blend", 0.90f), Ability("Rain Chorus", 0.86f)),
            moves = listOf(Move("Canopy Hop", "Agile"), Move("Rain Croak", "Sound"), Move("Tongue Zap", "Water")),
            lore = Lore(
                scientific = "Tree frogs sense tiny vibrations through plant stems and sing loudest right before warm rain.",
                folklore = "Garden legends treat singing green frogs as cheerful heralds of fresh rain.",
                poetic = "A drop of living jade clinging quietly beneath a rain-beaded leaf."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:komodo_dragon",
            commonName = "Komodo Dragon",
            scientificName = "Varanus komodoensis",
            group = WildlifeGroup.LIZARD,
            rarity = Rarity.LEGENDARY,
            habitat = "Dry Volcanic Islands & Savanna Scrub",
            diet = "Carnivore",
            shortDescription = "Earth's largest living lizard—armored with bone-studded scales and keen scent tracking.",
            abilities = listOf(Ability("Dragon Armor", 0.96f), Ability("Forked Radar", 0.92f), Ability("Island Apex", 0.95f)),
            moves = listOf(Move("Tail Sweep", "Power"), Move("Dragon Charge", "Power"), Move("Scent Track", "Stealth")),
            lore = Lore(
                scientific = "Komodo dragons can taste airborne scents from kilometers away using their forked tongue.",
                folklore = "Sailors' tales of giant island dragons turned out to be real on rugged Indonesian shores.",
                poetic = "Ancient bronze scales patrolling sun-baked ridges beside turquoise coves."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:sea_turtle",
            commonName = "Sea Turtle",
            scientificName = "Chelonioidea",
            group = WildlifeGroup.TURTLE,
            rarity = Rarity.RARE,
            habitat = "Coral Reefs & Open Ocean Currents",
            diet = "Omnivore",
            shortDescription = "A graceful ocean voyager using wing-like flippers to cross entire seas.",
            abilities = listOf(Ability("Magnetic Compass", 0.95f), Ability("Streamlined Shell", 0.92f), Ability("Deep Breath", 0.90f)),
            moves = listOf(Move("Current Glide", "Water"), Move("Shell Guard", "Power"), Move("Reef Dive", "Agile")),
            lore = Lore(
                scientific = "Sea turtles sense Earth's magnetic field to return to the exact beach where they hatched.",
                folklore = "Oceanic legends revere turtles as steady navigators guiding travelers safely across deep water.",
                poetic = "Sunbeams rippling over an ancient shell soaring through silent blue."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:great_white_shark",
            commonName = "Great White Shark",
            scientificName = "Carcharodon carcharias",
            group = WildlifeGroup.SHARK_RAY,
            rarity = Rarity.LEGENDARY,
            habitat = "Temperate Coastal Seas & Open Ocean",
            diet = "Carnivore",
            shortDescription = "A sleek oceanic voyager guided by sensitive electroreceptors along its snout.",
            abilities = listOf(Ability("Electro Sense", 0.97f), Ability("Torpedo Surge", 0.95f), Ability("Deep Endurance", 0.92f)),
            moves = listOf(Move("Tidal Breach", "Water"), Move("Jet Fin", "Agile"), Move("Abyss Bite", "Power")),
            lore = Lore(
                scientific = "Tiny pores called ampullae of Lorenzini detect faint electrical pulses from moving prey.",
                folklore = "Mariners view great whites with awe as untamed rulers of cold blue currents.",
                poetic = "A crescent fin slicing smoothly through pewter waves."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:goldfish",
            commonName = "Goldfish",
            scientificName = "Carassius auratus",
            group = WildlifeGroup.FISH,
            rarity = Rarity.COMMON,
            habitat = "Calm Ponds & Freshwater Basins",
            diet = "Omnivore",
            shortDescription = "A shimmering orange swimmer with keen color vision and surprisingly sharp memory.",
            abilities = listOf(Ability("Gold Shimmer", 0.84f), Ability("Calm Glide", 0.82f), Ability("Pattern Recall", 0.80f)),
            moves = listOf(Move("Ripple Loop", "Water"), Move("Bubble Pop", "Water"), Move("Sun Scale", "Agile")),
            lore = Lore(
                scientific = "Contrary to myth, goldfish can remember feeding routines and shapes for months.",
                folklore = "Courtyard ponds keep goldfish as bright emblems of calm and good fortune.",
                poetic = "A lantern of copper silk drifting slowly beneath lily pads."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:giant_panda",
            commonName = "Giant Panda",
            scientificName = "Ailuropoda melanoleuca",
            group = WildlifeGroup.URSINE,
            rarity = Rarity.LEGENDARY,
            habitat = "Misty Bamboo Mountain Forests",
            diet = "Herbivore",
            shortDescription = "An unmistakable black-and-white bamboo specialist with an extra thumb-like wrist bone.",
            abilities = listOf(Ability("Bamboo Grip", 0.93f), Ability("Zen Chill", 0.95f), Ability("Cloud Climb", 0.86f)),
            moves = listOf(Move("Bamboo Crunch", "Power"), Move("Somersault Roll", "Agile"), Move("Mist Rest", "Stealth")),
            lore = Lore(
                scientific = "An enlarged wrist bone acts like an opposable thumb so pandas can peel bamboo stalks deftly.",
                folklore = "Honored as a gentle ambassador of misty mountain valleys.",
                poetic = "Ink and snow resting peacefully amid emerald bamboo stalks."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:african_elephant",
            commonName = "African Elephant",
            scientificName = "Loxodonta africana",
            group = WildlifeGroup.PACHYDERM,
            rarity = Rarity.LEGENDARY,
            habitat = "Savannas, Woodlands & Riverbeds",
            diet = "Herbivore",
            shortDescription = "Earth's largest land creature, communicating through deep ground-rumbling calls.",
            abilities = listOf(Ability("Titan Trunk", 0.99f), Ability("Seismic Ear", 0.96f), Ability("Herd Wisdom", 0.97f)),
            moves = listOf(Move("Earth Stomp", "Power"), Move("Trumpet Blast", "Sound"), Move("River Spray", "Water")),
            lore = Lore(
                scientific = "Elephants detect low-frequency rumbles through sensitive pads in their feet kilometers away.",
                folklore = "Celebrated across generations as keepers of memory, rain trails, and family loyalty.",
                poetic = "Living monoliths marching across dusty gold toward distant water."
            )
        ),
        ExactSpeciesProfile(
            canonicalNodeId = "wdx:node:koala",
            commonName = "Koala",
            scientificName = "Phascolarctos cinereus",
            group = WildlifeGroup.MARSUPIAL,
            rarity = Rarity.RARE,
            habitat = "Australian Eucalyptus Forests",
            diet = "Herbivore",
            shortDescription = "A tree-top eucalyptus specialist with double-thumbed paws for effortless high-branch naps.",
            abilities = listOf(Ability("Double Thumb", 0.90f), Ability("Eucalyptus Calm", 0.94f), Ability("Canopy Hug", 0.89f)),
            moves = listOf(Move("Branch Anchor", "Power"), Move("Leaf Doze", "Stealth"), Move("Bellow Call", "Sound")),
            lore = Lore(
                scientific = "Koalas sleep up to 18 hours a day to conserve energy while digesting tough eucalyptus leaves.",
                folklore = "Gentle tree-dwellers famed as icons of calm in sunlit gum forests.",
                poetic = "Soft silver ears perched high in a fragrant sea of green."
            )
        )
    )
}
