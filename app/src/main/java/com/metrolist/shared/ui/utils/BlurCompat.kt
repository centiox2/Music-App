package com.metrolist.shared.ui.utils

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Metrolist's progressive blur for the lines away from the one being sung (Android 13+, its
 * AGSL path). Older versions draw the lines sharp, as Sonder's RenderEffect support starts there.
 */
@Composable
fun Modifier.artworkVerticalProgressiveBlur(
    topStartFraction: Float = 0f,
    topEndFraction: Float = 0f,
    bottomStartFraction: Float = 0.55f,
    bottomEndFraction: Float = 0.70f,
    maxRadius: Dp = 56.dp,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        return artworkVerticalProgressiveBlurTiramisu(topStartFraction, topEndFraction, bottomStartFraction, bottomEndFraction, maxRadius)
    }
    return this
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun Modifier.artworkVerticalProgressiveBlurTiramisu(
    topStartFraction: Float,
    topEndFraction: Float,
    bottomStartFraction: Float,
    bottomEndFraction: Float,
    maxRadius: Dp,
): Modifier {
    val density = LocalDensity.current
    val shaderH = remember { runCatching { RuntimeShader(PROGRESSIVE_BLUR_VERTICAL_H_SKSL) }.getOrNull() }
    val shaderV = remember { runCatching { RuntimeShader(PROGRESSIVE_BLUR_VERTICAL_V_SKSL) }.getOrNull() }

    if (shaderH == null || shaderV == null) {
        return this
    }

    return this.graphicsLayer {
        val w = size.width
        val h = size.height
        if (w > 0f && h > 0f) {
            val maxRadiusPx = with(density) { maxRadius.toPx() }
            val topStartY = h * topStartFraction
            val topEndY = h * topEndFraction
            val bottomStartY = h * bottomStartFraction
            val bottomEndY = h * bottomEndFraction

            shaderH.setFloatUniform("blurRadius", maxRadiusPx)
            shaderH.setFloatUniform("crop", 0f, 0f, w, h)
            shaderH.setFloatUniform("topStartY", topStartY)
            shaderH.setFloatUniform("topEndY", topEndY)
            shaderH.setFloatUniform("bottomStartY", bottomStartY)
            shaderH.setFloatUniform("bottomEndY", bottomEndY)

            val effectH = RenderEffect.createRuntimeShaderEffect(shaderH, "content")

            shaderV.setFloatUniform("blurRadius", maxRadiusPx)
            shaderV.setFloatUniform("crop", 0f, 0f, w, h)
            shaderV.setFloatUniform("topStartY", topStartY)
            shaderV.setFloatUniform("topEndY", topEndY)
            shaderV.setFloatUniform("bottomStartY", bottomStartY)
            shaderV.setFloatUniform("bottomEndY", bottomEndY)

            val effectV = RenderEffect.createRuntimeShaderEffect(shaderV, "content")
            val chained = RenderEffect.createChainEffect(effectV, effectH)

            renderEffect = chained.asComposeRenderEffect()
        }
    }
}

internal const val PROGRESSIVE_BLUR_VERTICAL_H_SKSL = """
uniform shader content;
uniform float blurRadius;
uniform float4 crop;
uniform float topStartY;
uniform float topEndY;
uniform float bottomStartY;
uniform float bottomEndY;

float getIntensity(float y) {
    float top = 0.0;
    if (topEndY > topStartY) {
        float f = clamp((topEndY - y) / max(topEndY - topStartY, 1.0), 0.0, 1.0);
        top = f * f * (3.0 - 2.0 * f);
    }
    float bottom = 0.0;
    if (bottomEndY > bottomStartY) {
        float f = clamp((y - bottomStartY) / max(bottomEndY - bottomStartY, 1.0), 0.0, 1.0);
        bottom = f * f * (3.0 - 2.0 * f);
    }
    return max(top, bottom);
}

float4 blurH(float2 coord, float radius) {
    if (radius <= 0.001) {
        return content.eval(coord);
    }

    float4 result = content.eval(coord);
    float stepDist = radius / 10.0;

    for (float k = 1.0; k <= 10.0; k += 1.0) {
        float weight = exp(-k * k * 0.03462604);
        float2 offset = float2(k * stepDist, 0.0);
        float2 coord1 = clamp(coord - offset, crop.xy, crop.zw);
        float2 coord2 = clamp(coord + offset, crop.xy, crop.zw);
        result += (content.eval(coord1) + content.eval(coord2)) * weight;
    }

    return result / 9.47198;
}

half4 main(float2 coord) {
    float radius = blurRadius * getIntensity(coord.y);
    return half4(blurH(coord, radius));
}
"""

internal const val PROGRESSIVE_BLUR_VERTICAL_V_SKSL = """
uniform shader content;
uniform float blurRadius;
uniform float4 crop;
uniform float topStartY;
uniform float topEndY;
uniform float bottomStartY;
uniform float bottomEndY;

float getIntensity(float y) {
    float top = 0.0;
    if (topEndY > topStartY) {
        float f = clamp((topEndY - y) / max(topEndY - topStartY, 1.0), 0.0, 1.0);
        top = f * f * (3.0 - 2.0 * f);
    }
    float bottom = 0.0;
    if (bottomEndY > bottomStartY) {
        float f = clamp((y - bottomStartY) / max(bottomEndY - bottomStartY, 1.0), 0.0, 1.0);
        bottom = f * f * (3.0 - 2.0 * f);
    }
    return max(top, bottom);
}

float4 blurV(float2 coord, float radius) {
    if (radius <= 0.001) {
        return content.eval(coord);
    }

    float4 result = content.eval(coord);
    float stepDist = radius / 10.0;

    for (float k = 1.0; k <= 10.0; k += 1.0) {
        float weight = exp(-k * k * 0.03462604);
        float2 offset = float2(0.0, k * stepDist);
        float2 coord1 = clamp(coord - offset, crop.xy, crop.zw);
        float2 coord2 = clamp(coord + offset, crop.xy, crop.zw);
        result += (content.eval(coord1) + content.eval(coord2)) * weight;
    }

    return result / 9.47198;
}

half4 main(float2 coord) {
    float radius = blurRadius * getIntensity(coord.y);
    return half4(blurV(coord, radius));
}
"""
