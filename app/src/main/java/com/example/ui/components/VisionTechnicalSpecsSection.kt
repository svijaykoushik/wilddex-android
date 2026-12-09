package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ai.VisionTechnicalSpecs

@Composable
internal fun VisionTechnicalSpecsSection(
    specs: VisionTechnicalSpecs,
    tagKey: String,
    modifier: Modifier = Modifier
) {
    var expanded by remember(tagKey) { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "techSpecsChevron"
    )
    val uriHandler = LocalUriHandler.current

    Column(
        modifier = modifier.fillMaxWidth()
    ) {
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { expanded = !expanded }
                .padding(horizontal = 4.dp, vertical = 10.dp)
                .testTag("technical_specs_toggle_$tagKey"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.vision_tech_specs_title),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = if (expanded) {
                    stringResource(R.string.vision_tech_specs_collapse_cd)
                } else {
                    stringResource(R.string.vision_tech_specs_expand_cd)
                },
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(18.dp)
                    .rotate(chevronRotation)
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(220)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(200)) + fadeOut(tween(150))
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
                    .testTag("technical_specs_content_$tagKey"),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    specs.architecture?.let { value ->
                        TechnicalSpecRow(
                            label = stringResource(R.string.vision_tech_spec_architecture),
                            value = value
                        )
                    }
                    specs.providerDeveloper?.let { value ->
                        TechnicalSpecRow(
                            label = stringResource(R.string.vision_tech_spec_provider),
                            value = value
                        )
                    }
                    specs.inferenceRuntime?.let { value ->
                        TechnicalSpecRow(
                            label = stringResource(R.string.vision_tech_spec_runtime),
                            value = value
                        )
                    }
                    specs.trainingDataset?.let { value ->
                        TechnicalSpecRow(
                            label = stringResource(R.string.vision_tech_spec_dataset),
                            value = value
                        )
                    }
                    specs.formatAndQuantization?.let { value ->
                        TechnicalSpecRow(
                            label = stringResource(R.string.vision_tech_spec_format),
                            value = value
                        )
                    }
                    specs.licenseName?.let { value ->
                        TechnicalSpecRow(
                            label = stringResource(R.string.vision_tech_spec_license),
                            value = value
                        )
                    }

                    val hasLinks = !specs.modelSourceUrl.isNullOrBlank() || !specs.licenseUrl.isNullOrBlank()
                    if (hasLinks) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (!specs.modelSourceUrl.isNullOrBlank() && !specs.modelSourceLabel.isNullOrBlank()) {
                                TechnicalSpecLinkRow(
                                    prefixLabel = stringResource(R.string.vision_tech_spec_source_link_prefix),
                                    linkText = specs.modelSourceLabel,
                                    testTag = "technical_specs_source_link_$tagKey",
                                    onClick = {
                                        if (specs.modelSourceUrl.startsWith("https://")) {
                                            runCatching { uriHandler.openUri(specs.modelSourceUrl) }
                                        }
                                    }
                                )
                            }
                            if (!specs.licenseUrl.isNullOrBlank() && !specs.licenseLinkLabel.isNullOrBlank()) {
                                TechnicalSpecLinkRow(
                                    prefixLabel = stringResource(R.string.vision_tech_spec_license_link_prefix),
                                    linkText = specs.licenseLinkLabel,
                                    testTag = "technical_specs_license_link_$tagKey",
                                    onClick = {
                                        if (specs.licenseUrl.startsWith("https://")) {
                                            runCatching { uriHandler.openUri(specs.licenseUrl) }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TechnicalSpecRow(
    label: String,
    value: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun TechnicalSpecLinkRow(
    prefixLabel: String,
    linkText: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = prefixLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = linkText,
                style = MaterialTheme.typography.bodySmall.copy(
                    textDecoration = TextDecoration.Underline
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = stringResource(R.string.vision_tech_spec_open_link_cd, linkText),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
    }
}
