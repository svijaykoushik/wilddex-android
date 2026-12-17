package com.example.data.ai

import com.example.AppConfig
import com.example.data.classification.ClassificationIndex
import com.example.data.classification.ClassificationNode
import com.example.data.classification.TaxonomicResolutionResult
import com.example.data.dex.DexProfile
import com.example.data.dex.DexProfiles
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
    val rarity: Rarity,
    val habitat: String,
    val diet: String,
    val shortDescription: String,
    val abilities: List<Ability>,
    val moves: List<Move>,
    val lore: Lore
)

/** Stored ability levels are no longer shown for profiled creatures; the database rules still require one. */
private const val UNUSED_ABILITY_LEVEL = 0.5f

private fun DexProfile.toExactProfile() = ExactSpeciesProfile(
    canonicalNodeId = nodeId,
    commonName = commonName,
    scientificName = scientificName,
    rarity = rarity,
    habitat = habitat,
    diet = diet,
    shortDescription = entry,
    abilities = abilities.map { Ability(it.name, UNUSED_ABILITY_LEVEL) },
    moves = moves.map { Move(it.name, it.type) },
    // blanks would be replaced by generic filler on save, so every field carries sourced text
    lore = Lore(scientific = entry, folklore = lore.ifBlank { entry }, poetic = entry)
)

object OfflineWildlifeKnowledgeBase {

    private val curatedProfiles: List<ExactSpeciesProfile> = DexProfiles.all.map { it.toExactProfile() }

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

        // 1. Prefer the reviewed Pokédex profile keyed to the canonical classification node ID.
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
}
