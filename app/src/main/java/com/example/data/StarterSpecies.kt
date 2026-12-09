package com.example.data

import com.example.AppConfig
import com.example.data.models.Ability
import com.example.data.models.AiEngineSource
import com.example.data.models.Lore
import com.example.data.models.Move
import com.example.data.models.Rarity
import com.example.data.models.SpeciesEntry

data class HelpTopic(
    val id: String,
    val category: String,
    val title: String,
    val summary: String,
    val steps: List<String>
)

object StarterSpecies {
    val samples: List<SpeciesEntry> = listOf(
        SpeciesEntry(
            speciesKey = "vulpes_vulpes",
            commonName = "Red Fox",
            scientificName = "Vulpes vulpes",
            rarity = Rarity.UNCOMMON.name,
            habitat = "Forests, Meadows & Parks",
            diet = "Omnivore",
            shortDescription = "A quick, clever woodland runner with a bright russet coat and white-tipped tail.",
            abilities = listOf(
                Ability("Agility", 0.85f),
                Ability("Night Vision", 0.75f),
                Ability("Stealth", 0.90f)
            ),
            moves = listOf(
                Move("Pounce", "Agile"),
                Move("Quick Dash", "Speed"),
                Move("Forest Blend", "Stealth")
            ),
            lore = Lore(
                scientific = "Red foxes thrive across forests, farms, and even city parks thanks to sharp hearing and adaptable diets.",
                folklore = "In stories around the world, foxes are celebrated as clever spirits who outsmart much larger rivals.",
                poetic = "A flicker of amber flame drifting silently across the twilight meadow."
            ),
            sourceType = "sample",
            aiSource = AiEngineSource.SAMPLE.storageKey,
            drawableKey = "img_red_fox"
        ),
        SpeciesEntry(
            speciesKey = "corvus_corax",
            commonName = "Common Raven",
            scientificName = "Corvus corax",
            rarity = Rarity.RARE.name,
            habitat = "Mountains, Pine Woods & Cliffs",
            diet = "Omnivore",
            shortDescription = "A large, glossy-black bird famous for solving puzzles, playing in the wind, and mimicking sounds.",
            abilities = listOf(
                Ability("Brainpower", 0.98f),
                Ability("Soaring", 0.82f),
                Ability("Voice Mimic", 0.94f)
            ),
            moves = listOf(
                Move("Sky Dive", "Flying"),
                Move("Echo Call", "Sound"),
                Move("Tool Trick", "Clever")
            ),
            lore = Lore(
                scientific = "Ravens use tools, remember faces for years, and team up with other wildlife to find food.",
                folklore = "Legends often portray ravens as keen-eyed messengers watching over mountain passes.",
                poetic = "An obsidian wing against the bright morning sky, carrying secrets in a deep resonant call."
            ),
            sourceType = "sample",
            aiSource = AiEngineSource.SAMPLE.storageKey,
            drawableKey = "img_common_raven"
        ),
        SpeciesEntry(
            speciesKey = "panthera_tigris",
            commonName = "Bengal Tiger",
            scientificName = "Panthera tigris tigris",
            rarity = Rarity.LEGENDARY.name,
            habitat = "Tropical Forests & Mangroves",
            diet = "Carnivore",
            shortDescription = "A powerhouse wild cat whose bold dark stripes act like natural camouflage in tall sunlit grass.",
            abilities = listOf(
                Ability("Strength", 0.99f),
                Ability("Ambush", 0.92f),
                Ability("Swim Power", 0.88f)
            ),
            moves = listOf(
                Move("Apex Leap", "Power"),
                Move("Thunder Roar", "Sound"),
                Move("Shadow Stalk", "Stealth")
            ),
            lore = Lore(
                scientific = "Unlike most cats, Bengal tigers love water and are strong swimmers capable of crossing wide rivers.",
                folklore = "Across Asia, the tiger stands as a timeless emblem of courage, guardianship, and wild majesty.",
                poetic = "Striped thunder stepping softly through emerald ferns under shafts of gold."
            ),
            sourceType = "sample",
            aiSource = AiEngineSource.SAMPLE.storageKey,
            drawableKey = "img_bengal_tiger"
        )
    )

    val helpTopics: List<HelpTopic> = listOf(
        HelpTopic(
            id = "scan_photo",
            category = "Scanner",
            title = "How to Scan an Animal Photo",
            summary = "Identify pets, backyard birds, bugs, or zoo wildlife from any photo on your phone.",
            steps = listOf(
                "Tap Choose Photo to Scan on the Scanner screen.",
                "Pick a clear photo where the animal is easy to see.",
                "Wait a few seconds while ${AppConfig.APP_NAME} identifies it—or tap Cancel Scan anytime to stop safely.",
                "Review the Creature Card and tap Catch to ${AppConfig.APP_NAME} to save it to your collection."
            )
        ),
        HelpTopic(
            id = "catch_release",
            category = AppConfig.APP_NAME,
            title = "Catching, Favoriting, and Releasing",
            summary = "Build your personal ${AppConfig.APP_NAME} safely with confirmation dialogs and instant Undo.",
            steps = listOf(
                "Tap Catch to ${AppConfig.APP_NAME} on any discovered animal to save it on this device and sync when signed in with Google.",
                "Tap the Star icon on any card or detail header to mark your favorites.",
                "Tap Release when viewing a caught animal if you want to remove it. We will always ask you to confirm first.",
                "Changed your mind right after releasing? Tap Undo on the confirmation banner to bring it right back."
            )
        ),
        HelpTopic(
            id = "rarity_stats",
            category = "Basics",
            title = "Understanding Rarity, Strengths, and Moves",
            summary = "${AppConfig.APP_NAME} uses familiar adventure tiers to make nature fun to explore.",
            steps = listOf(
                "Common (Green), Uncommon (Blue), Rare (Purple), and Legendary (Gold) show how unusual a wild sighting is.",
                "Strengths show standout natural abilities like Agility, Stealth, or Brainpower.",
                "Moves highlight signature real-world behaviors such as Pounce, Sky Dive, or Echo Call."
            )
        ),
        HelpTopic(
            id = "shortcuts",
            category = "Shortcuts",
            title = "Personalizing Quick Shortcuts",
            summary = "Pin your favorite actions to the Scanner for one-tap access.",
            steps = listOf(
                "Tap Customize next to Quick Shortcuts on the Scanner screen (or tap the Settings gear icon in the top bar).",
                "Toggle which shortcuts appear, such as Quick Scan, Favorites, or Rare & Legends.",
                "Enable Auto-Save Scans if you want every new AI scan added straight to your ${AppConfig.APP_NAME}."
            )
        ),
        HelpTopic(
            id = "voice_notes",
            category = "Details",
            title = "Listening to Field Notes Out Loud",
            summary = "Switch between Science, Legend, and Story tones and listen hands-free.",
            steps = listOf(
                "Open any creature and tap the Field Notes tab.",
                "Choose Science, Legend, or Story to change the writing style.",
                "Tap Listen Aloud to hear the note spoken using your phone's voice reader, or tap Stop Reading anytime."
            )
        ),
        HelpTopic(
            id = "hybrid_on_device_ai",
            category = "Scanner",
            title = "How Offline & Cloud Scanning Work",
            summary = "Identify wildlife in a snap even without cell service.",
            steps = listOf(
                "${AppConfig.APP_NAME} scans photos right on your phone using the built-in Observer vision pack or optional Scout Vision Pack and Ranger Vision Pack (available in Settings).",
                "When an animal is spotted locally, its full Creature Card—strengths, moves, rarity, and field notes—appears right away.",
                "If an offline scan has low confidence, ${AppConfig.APP_NAME} tells you which vision pack ran and only asks the Online Expert if you give permission."
            )
        )
    )
}
