package com.example.data.ai

import com.example.AppConfig
import com.google.firebase.ai.annotations.Generable
import com.google.firebase.ai.annotations.Guide
import kotlinx.serialization.Serializable

@Serializable
enum class GeneratedRarity {
    COMMON,
    UNCOMMON,
    RARE,
    LEGENDARY
}

@Serializable
@Generable(description = "A single natural strength of the identified animal.")
data class GeneratedAbility(
    @Guide(description = "Everyday strength name such as Agility, Night Vision, or Camouflage.")
    val name: String,
    @Guide(description = "Strength score from 0.2 to 1.0.", minimum = 0.1, maximum = 1.0)
    val level: Double
) {
    companion object
}

@Serializable
@Generable(description = "A ${AppConfig.APP_NAME}-style move describing a real behavior of the animal.")
data class GeneratedMove(
    @Guide(description = "${AppConfig.APP_NAME}-style move name describing a real behavior.")
    val name: String,
    @Guide(description = "1-word category like Agile, Power, Stealth, Flying, Water, or Sound.")
    val type: String
) {
    companion object
}

@Serializable
@Generable(description = "Short field notes across science, legend, and poetic tones.")
data class GeneratedLore(
    @Guide(description = "1 clear sentence of real nature facts.")
    val scientific: String,
    @Guide(description = "1 sentence of cultural stories or fun lore.")
    val folklore: String,
    @Guide(description = "1 vivid poetic sentence capturing the animal.")
    val poetic: String
) {
    companion object
}

@Serializable
@Generable(description = "${AppConfig.APP_NAME}-style wildlife identification result.")
data class GeneratedSpecies(
    @Guide(description = "True if a real-world animal, bird, insect, reptile, amphibian, or sea creature is visible; false otherwise.")
    val isAnimalPresent: Boolean,
    @Guide(description = "If isAnimalPresent is false, a brief friendly explanation of why.")
    val errorReason: String? = null,
    @Guide(description = "Everyday common name of the animal, 1-3 words.")
    val commonName: String,
    @Guide(description = "Scientific species or genus name.")
    val scientificName: String,
    @Guide(description = "Adventure rarity tier based on how unusual the sighting is.")
    val rarity: GeneratedRarity,
    @Guide(description = "Short friendly habitat description.")
    val habitat: String,
    @Guide(description = "Short diet label such as Herbivore, Omnivore, Carnivore, or Insectivore.")
    val diet: String,
    @Guide(description = "One approachable sentence describing the animal.")
    val shortDescription: String,
    @Guide(description = "Exactly 3 natural strengths.", minItems = 1, maxItems = 3)
    val abilities: List<GeneratedAbility>,
    @Guide(description = "2 or 3 signature real-world moves.", minItems = 1, maxItems = 3)
    val moves: List<GeneratedMove>,
    @Guide(description = "Field notes across three tones.")
    val lore: GeneratedLore
) {
    companion object
}
