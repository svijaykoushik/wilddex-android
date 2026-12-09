package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CatchingPokemon
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.models.AiEngineSource
import com.example.data.models.Rarity
import com.example.data.models.SpeciesEntry
import com.example.ui.theme.*
import com.example.util.CapturedPhotoStore

@Composable
fun rarityColors(rarity: Rarity): Pair<Color, Color> = when (rarity) {
    Rarity.COMMON -> CommonGreen to CommonGreenSoft
    Rarity.UNCOMMON -> UncommonBlue to UncommonBlueSoft
    Rarity.RARE -> RarePurple to RarePurpleSoft
    Rarity.LEGENDARY -> LegendaryGold to LegendaryGoldSoft
}

@Composable
fun WildDexTopBar(
    title: String,
    subtitle: String,
    onSettingsClick: () -> Unit,
    onBackClick: (() -> Unit)? = null,
    backLabel: String = "Back",
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBackClick != null) {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("top_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = backLabel,
                            tint = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                } else {
                    // WildDex signature glowing lens indicator + status dots
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(CobaltBlue)
                                .border(3.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .offset(x = (-4).dp, y = (-4).dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.7f))
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(ElectricGold)
                                .border(1.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                        )
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(CommonGreen)
                                .border(1.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.9f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FilledTonalIconButton(
                    onClick = onSettingsClick,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color.White.copy(alpha = 0.2f),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "Open Settings"
                    )
                }
            }
        }
    }
}

@Composable
fun RarityBadge(rarity: Rarity, modifier: Modifier = Modifier) {
    val (fg, bg) = rarityColors(rarity)
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.45f))
    ) {
        Text(
            text = rarity.displayLabel,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun AiEngineBadge(source: AiEngineSource, modifier: Modifier = Modifier) {
    val (fg, bg, icon) = when (source) {
        AiEngineSource.OBSERVER -> Triple(CobaltBlue, CobaltBlueSoft, Icons.Filled.Smartphone)
        AiEngineSource.SCOUT -> Triple(SuccessEmerald, SuccessEmeraldSoft, Icons.Filled.Memory)
        AiEngineSource.RANGER -> Triple(WildDexCrimson, WildDexCrimsonSoft, Icons.Filled.Memory)
        AiEngineSource.GEMMA_LOCAL -> Triple(SuccessEmerald, SuccessEmeraldSoft, Icons.Filled.Memory)
        AiEngineSource.GEMINI_NANO -> Triple(RarePurple, RarePurpleSoft, Icons.Filled.AutoAwesome)
        AiEngineSource.GEMINI_CLOUD -> Triple(RarePurple, RarePurpleSoft, Icons.Filled.AutoAwesome)
        AiEngineSource.SAMPLE -> Triple(ElectricGoldDark, ElectricGoldSoft, Icons.Filled.Pets)
    }
    Surface(
        modifier = modifier.testTag("ai_engine_badge_${source.storageKey.lowercase()}"),
        color = bg,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = source.badgeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun CreatureThumbnail(
    species: SpeciesEntry,
    modifier: Modifier = Modifier,
    contentDescription: String = "${species.commonName} illustration",
    shape: Shape = RoundedCornerShape(16.dp),
    showBorder: Boolean = true,
    fallbackIconSize: Dp = 32.dp
) {
    val drawableRes = when (species.drawableKey) {
        "img_red_fox" -> R.drawable.img_red_fox
        "img_common_raven" -> R.drawable.img_common_raven
        "img_bengal_tiger" -> R.drawable.img_bengal_tiger
        else -> null
    }
    val (rarityFg, rarityBg) = rarityColors(species.rarityTier)

    val localFile = remember(species.id, species.photoUri) {
        CapturedPhotoStore.resolveLocalPhotoFile(species.photoUri)
    }
    val cloudBytes = remember(species.id, species.photoData) {
        CapturedPhotoStore.decodePhotoData(species.photoData)
    }
    val imageModel: Any? = when {
        localFile != null -> localFile
        cloudBytes != null -> cloudBytes
        !species.photoUri.isNullOrBlank() -> species.photoUri
        else -> null
    }
    var loadFailed by remember(species.id, species.photoUri, species.photoData) {
        mutableStateOf(false)
    }

    val borderModifier = if (showBorder) {
        Modifier.border(1.5.dp, rarityFg.copy(alpha = 0.35f), shape)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(rarityBg)
            .then(borderModifier),
        contentAlignment = Alignment.Center
    ) {
        when {
            imageModel != null && !loadFailed -> {
                AsyncImage(
                    model = imageModel,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    onError = { loadFailed = true },
                    modifier = Modifier.fillMaxSize()
                )
            }
            drawableRes != null -> {
                Image(
                    painter = painterResource(id = drawableRes),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CatchingPokemon,
                        contentDescription = contentDescription,
                        tint = rarityFg,
                        modifier = Modifier.size(fallbackIconSize)
                    )
                }
            }
        }
    }
}
