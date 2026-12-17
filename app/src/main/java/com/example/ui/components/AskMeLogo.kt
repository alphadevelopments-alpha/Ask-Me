package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.example.ui.theme.LocalAskMeColors

@Composable
fun AskMeLogo(
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    val askMeColors = LocalAskMeColors.current
    val primaryTint = askMeColors.accent
    val secondaryTint = if (askMeColors.isDark) {
        Color(0xFF7DD3FC)
    } else {
        MaterialTheme.colorScheme.primary
    }

    val leftPath = remember { Path() }
    val rightPath = remember { Path() }

    val semanticsModifier = if (contentDescription != null) {
        modifier.semantics {
            this.contentDescription = contentDescription
            this.role = Role.Image
        }
    } else {
        modifier
    }

    Canvas(modifier = semanticsModifier) {
        val w = size.width
        val h = size.height

        // Normalized from 24x24 coordinates:
        // Left chevron:  (8.88,5.77) -> (16.18,18.23) -> (14.38,18.23) -> (8.88,8.64) -> (3.39,18.23) -> (1.5,18.23)
        // Right chevron: (15.16,5.77) -> (22.5,18.23) -> (20.65,18.23) -> (15.16,8.64) -> (9.66,18.23) -> (7.82,18.23)
        fun nx(v: Float) = (v / 24f) * w
        fun ny(v: Float) = (v / 24f) * h

        leftPath.reset()
        leftPath.moveTo(nx(8.88f), ny(5.77f))
        leftPath.lineTo(nx(16.18f), ny(18.23f))
        leftPath.lineTo(nx(14.38f), ny(18.23f))
        leftPath.lineTo(nx(8.88f), ny(8.64f))
        leftPath.lineTo(nx(3.39f), ny(18.23f))
        leftPath.lineTo(nx(1.5f), ny(18.23f))
        leftPath.close()

        rightPath.reset()
        rightPath.moveTo(nx(15.16f), ny(5.77f))
        rightPath.lineTo(nx(22.5f), ny(18.23f))
        rightPath.lineTo(nx(20.65f), ny(18.23f))
        rightPath.lineTo(nx(15.16f), ny(8.64f))
        rightPath.lineTo(nx(9.66f), ny(18.23f))
        rightPath.lineTo(nx(7.82f), ny(18.23f))
        rightPath.close()

        val logoBrush = Brush.linearGradient(
            colors = listOf(secondaryTint, primaryTint),
            start = Offset(0f, 0f),
            end = Offset(w, h)
        )

        drawPath(path = leftPath, brush = logoBrush)
        drawPath(path = rightPath, brush = logoBrush)
    }
}
