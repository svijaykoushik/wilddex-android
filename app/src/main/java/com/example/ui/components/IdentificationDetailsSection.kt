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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.models.IdentificationCandidate
import com.example.data.models.IdentificationDetails

@Composable
internal fun IdentificationDetailsSection(
    details: IdentificationDetails,
    recordKey: String,
    modifier: Modifier = Modifier
) {
    var expanded by remember(recordKey) { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "identificationDetailsChevron"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("identification_details_section")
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
                .testTag("identification_details_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.identification_details_title),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = if (expanded) {
                    stringResource(R.string.identification_details_collapse_cd)
                } else {
                    stringResource(R.string.identification_details_expand_cd)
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
                    .testTag("identification_details_content"),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.identification_section_model_heading),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    IdentificationDetailRow(
                        label = stringResource(R.string.identification_label_model),
                        value = details.modelName
                    )

                    if (!details.topLabel.isNullOrBlank() && details.topScore != null) {
                        IdentificationDetailRow(
                            label = stringResource(R.string.identification_label_top_prediction),
                            value = "${details.topLabel} (${IdentificationDetails.formatRawScorePercent(details.topScore)})"
                        )
                    }

                    if (details.candidates.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.identification_label_candidates),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            details.candidates.forEach { candidate ->
                                CandidateScoreRow(candidate = candidate)
                            }
                        }
                    }

                    details.executionNote?.takeIf { it.isNotBlank() }?.let { note ->
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    details.mapping?.let { mapping ->
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        )

                        Text(
                            text = stringResource(R.string.identification_section_mapping_heading),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        mapping.sourceIndexName?.takeIf { it.isNotBlank() }?.let { sourceName ->
                            IdentificationDetailRow(
                                label = stringResource(R.string.identification_label_source_index),
                                value = sourceName
                            )
                        }

                        IdentificationDetailRow(
                            label = stringResource(R.string.identification_label_original_classification),
                            value = mapping.originalClassification
                        )

                        val indexEntryDisplay = if (!mapping.taxonomicRank.isNullOrBlank()) {
                            "${mapping.indexEntryName} (${mapping.taxonomicRank})"
                        } else {
                            mapping.indexEntryName
                        }
                        IdentificationDetailRow(
                            label = stringResource(R.string.identification_label_index_entry),
                            value = indexEntryDisplay
                        )

                        IdentificationDetailRow(
                            label = stringResource(R.string.identification_label_resolved_name),
                            value = "${mapping.resolvedCommonName} (${mapping.resolvedScientificName})"
                        )

                        IdentificationDetailRow(
                            label = stringResource(R.string.identification_label_relationship),
                            value = mapping.mappingRelation,
                            supportingNote = mapping.resolutionSummary
                        )

                        if (mapping.rolledUpCandidates.isNotEmpty()) {
                            IdentificationDetailRow(
                                label = stringResource(R.string.identification_label_combined_candidates),
                                value = mapping.rolledUpCandidates.joinToString(", ")
                            )
                        }

                        mapping.ancestorRolledUpConfidence?.let { combined ->
                            IdentificationDetailRow(
                                label = stringResource(R.string.identification_label_group_confidence),
                                value = IdentificationDetails.formatRawScorePercent(combined)
                            )
                        }

                        if (mapping.supportingAttributes.isNotEmpty()) {
                            IdentificationDetailRow(
                                label = stringResource(R.string.identification_label_attributes),
                                value = mapping.supportingAttributes.joinToString(", ")
                            )
                        }

                        mapping.indexDefinition?.takeIf { it.isNotBlank() }?.let { def ->
                            IdentificationDetailRow(
                                label = stringResource(R.string.identification_label_index_definition),
                                value = def
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CandidateScoreRow(candidate: IdentificationCandidate) {
    val roleLabel = when (candidate.role) {
        IdentificationCandidate.ROLE_SELECTED -> stringResource(R.string.identification_role_selected)
        IdentificationCandidate.ROLE_ROLLED_UP -> stringResource(R.string.identification_role_rolled_up)
        IdentificationCandidate.ROLE_ATTRIBUTE -> stringResource(R.string.identification_role_attribute)
        IdentificationCandidate.ROLE_EXCLUDED -> stringResource(R.string.identification_role_excluded)
        IdentificationCandidate.ROLE_UNMAPPED -> stringResource(R.string.identification_role_unmapped)
        else -> null
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (roleLabel != null) {
                "${candidate.rawLabel} ($roleLabel)"
            } else {
                candidate.rawLabel
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        Text(
            text = IdentificationDetails.formatRawScorePercent(candidate.score),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun IdentificationDetailRow(
    label: String,
    value: String,
    supportingNote: String? = null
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
        supportingNote?.takeIf { it.isNotBlank() }?.let { note ->
            Text(
                text = note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
