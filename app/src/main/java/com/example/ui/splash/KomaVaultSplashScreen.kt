package com.example.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.Indigo400
import com.example.ui.theme.Indigo500
import com.example.ui.theme.Sky400
import com.example.ui.theme.Surface950
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc400
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val CrimsonGlow = Color(0xFFE11D48)
private val CrimsonDeep = Color(0xFF9F1239)

/**
 * Fluid ~1.15s obsidian splash overlay:
 * - Expanding radial crimson-indigo aura
 * - Spring scale bounce (0.55f -> 1.0f) + subtle 3D Y-axis rotation settle
 * - Glowing rounded border with diagonal shimmer sweep over R.drawable.komavault_logo
 * - Slide-up two-tone "Koma" (#F4F4F5) + "Vault" (#818CF8) wordmark + gradient line + subtitle
 * - Smooth zoom-fade exit into the main screen
 */
@Composable
fun KomaVaultSplashScreen(
  onFinished: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val density = LocalDensity.current.density

  val auraProgress = remember { Animatable(0f) }
  val logoScale = remember { Animatable(0.55f) }
  val logoRotationY = remember { Animatable(-24f) }
  val logoAlpha = remember { Animatable(0f) }
  val shimmerProgress = remember { Animatable(-0.6f) }
  val textProgress = remember { Animatable(0f) }
  val lineProgress = remember { Animatable(0f) }
  val exitProgress = remember { Animatable(0f) }

  LaunchedEffect(Unit) {
    // Phase 1: Expanding aura + 3D spring logo entrance
    launch {
      auraProgress.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing),
      )
    }
    launch {
      logoAlpha.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 240, easing = LinearEasing),
      )
    }
    launch {
      logoScale.animateTo(
        targetValue = 1f,
        animationSpec = spring(
          dampingRatio = Spring.DampingRatioMediumBouncy,
          stiffness = Spring.StiffnessMediumLow,
        ),
      )
    }
    launch {
      logoRotationY.animateTo(
        targetValue = 0f,
        animationSpec = tween(
          durationMillis = 560,
          easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f),
        ),
      )
    }

    // Phase 2: Diagonal shimmer sweep + wordmark slide-up + gradient rule
    launch {
      delay(160)
      shimmerProgress.animateTo(
        targetValue = 1.6f,
        animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing),
      )
    }
    launch {
      delay(190)
      textProgress.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
      )
    }
    launch {
      delay(300)
      lineProgress.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
      )
    }

    // Hold briefly so the settled emblem reads crisply, then smooth zoom-fade exit (~1.15s total)
    delay(870)
    exitProgress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
    )
    onFinished()
  }

  val overlayAlpha = (1f - exitProgress.value).coerceIn(0f, 1f)
  val overlayScale = 1f + (exitProgress.value * 0.12f)
  val logoShape = RoundedCornerShape(30.dp)
  val innerShape = RoundedCornerShape(28.dp)

  val colorScheme = MaterialTheme.colorScheme

  Box(
    modifier = modifier
      .fillMaxSize()
      .graphicsLayer {
        alpha = overlayAlpha
        scaleX = overlayScale
        scaleY = overlayScale
      }
      .background(colorScheme.background)
      .testTag("komavault_splash_overlay"),
    contentAlignment = Alignment.Center,
  ) {
    // Expanding radial themed aura
    Box(
      modifier = Modifier
        .size(380.dp)
        .graphicsLayer {
          val s = 0.45f + (auraProgress.value * 0.72f)
          scaleX = s
          scaleY = s
          alpha = (auraProgress.value * 0.92f).coerceIn(0f, 1f)
        }
        .background(
          brush = Brush.radialGradient(
            colors = listOf(
              colorScheme.primary.copy(alpha = 0.32f),
              colorScheme.secondary.copy(alpha = 0.18f),
              colorScheme.primary.copy(alpha = 0.08f),
              Color.Transparent,
            )
          )
        )
    )

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier.padding(horizontal = 32.dp),
    ) {
      // 3D Spring-Bouncing Emblem Card with Glowing Border & Diagonal Shimmer Sweep
      Box(
        modifier = Modifier
          .size(144.dp)
          .graphicsLayer {
            scaleX = logoScale.value
            scaleY = logoScale.value
            rotationY = logoRotationY.value
            alpha = logoAlpha.value
            cameraDistance = 14f * density
          }
          .clip(logoShape)
          .background(colorScheme.background)
          .border(
            width = 2.dp,
            brush = Brush.linearGradient(
              colors = listOf(
                colorScheme.primary.copy(alpha = 0.95f),
                colorScheme.secondary.copy(alpha = 0.90f),
                colorScheme.primary.copy(alpha = 0.65f),
                colorScheme.secondary.copy(alpha = 0.85f),
              )
            ),
            shape = logoShape,
          )
          .padding(3.dp)
          .clip(innerShape)
          .drawWithContent {
            drawContent()
            val sweep = shimmerProgress.value
            val startX = size.width * sweep - size.width * 0.45f
            val endX = startX + size.width * 0.65f
            drawRect(
              brush = Brush.linearGradient(
                colors = listOf(
                  Color.Transparent,
                  Color.White.copy(alpha = 0.30f),
                  colorScheme.primary.copy(alpha = 0.18f),
                  Color.Transparent,
                ),
                start = Offset(startX, 0f),
                end = Offset(endX, size.height),
              )
            )
          },
        contentAlignment = Alignment.Center,
      ) {
        Image(
          painter = painterResource(id = R.drawable.komavault_logo),
          contentDescription = "KomaVault Logo",
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .fillMaxSize()
            .clip(innerShape),
        )
      }

      Spacer(modifier = Modifier.height(24.dp))

      // Slide-up Two-Tone Wordmark: Koma (onBackground) + Vault (primary)
      Text(
        text = buildAnnotatedString {
          withStyle(SpanStyle(color = colorScheme.onBackground, fontWeight = FontWeight.ExtraBold)) {
            append("Koma")
          }
          withStyle(SpanStyle(color = colorScheme.primary, fontWeight = FontWeight.ExtraBold)) {
            append("Vault")
          }
        },
        style = MaterialTheme.typography.displaySmall,
        modifier = Modifier
          .graphicsLayer {
            alpha = textProgress.value
            translationY = (1f - textProgress.value) * 28f
          }
          .testTag("splash_wordmark"),
      )

      Spacer(modifier = Modifier.height(10.dp))

      // Expanding Themed Gradient Accent Line
      Box(
        modifier = Modifier
          .width(164.dp)
          .height(2.5.dp)
          .graphicsLayer {
            scaleX = lineProgress.value.coerceAtLeast(0.01f)
            alpha = lineProgress.value
          }
          .clip(RoundedCornerShape(50))
          .background(
            brush = Brush.horizontalGradient(
              colors = listOf(
                Color.Transparent,
                colorScheme.primary,
                colorScheme.secondary,
                colorScheme.primary,
                Color.Transparent,
              )
            )
          )
      )

      Spacer(modifier = Modifier.height(10.dp))

      // Tracked Subtitle
      Text(
        text = "MANGA · MANHWA · MANHUA · ANIME",
        style = MaterialTheme.typography.labelSmall.copy(
          letterSpacing = 2.sp,
          fontWeight = FontWeight.SemiBold,
        ),
        color = colorScheme.onSurfaceVariant,
        modifier = Modifier
          .graphicsLayer {
            alpha = lineProgress.value
            translationY = (1f - lineProgress.value) * 14f
          }
          .testTag("splash_subtitle"),
      )
    }
  }
}
