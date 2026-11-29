@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.davidlg.iptvplayer.player

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/**
 * Nitidez en la GPU (máscara de enfoque 3x3) aplicada a cada fotograma del vídeo.
 * amount: 0.3 suave · 0.6 media · 1.0 fuerte. No es "IA": realza bordes y detalle al reescalar 720p/1080p.
 */
class SharpenEffect(private val amount: Float) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = SharpenProgram(useHdr, amount)
}

private const val VERT = """
attribute vec4 aFramePosition;
varying vec2 vTexSamplingCoord;
void main() {
  gl_Position = aFramePosition;
  vTexSamplingCoord = aFramePosition.xy * 0.5 + 0.5;
}
"""

private const val FRAG = """
precision mediump float;
uniform sampler2D uTexSampler;
uniform vec2 uTexel;
uniform float uAmount;
varying vec2 vTexSamplingCoord;
void main() {
  vec3 c = texture2D(uTexSampler, vTexSamplingCoord).rgb;
  vec3 n = texture2D(uTexSampler, vTexSamplingCoord + vec2(0.0, -uTexel.y)).rgb;
  vec3 s = texture2D(uTexSampler, vTexSamplingCoord + vec2(0.0, uTexel.y)).rgb;
  vec3 w = texture2D(uTexSampler, vTexSamplingCoord + vec2(-uTexel.x, 0.0)).rgb;
  vec3 e = texture2D(uTexSampler, vTexSamplingCoord + vec2(uTexel.x, 0.0)).rgb;
  vec3 blur = (n + s + w + e) * 0.25;
  vec3 o = c + (c - blur) * uAmount;
  gl_FragColor = vec4(clamp(o, 0.0, 1.0), 1.0);
}
"""

private class SharpenProgram(useHdr: Boolean, private val amount: Float) : BaseGlShaderProgram(useHdr, 1) {
    private val program: GlProgram = try { GlProgram(VERT, FRAG) } catch (e: Exception) { throw VideoFrameProcessingException(e) }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        try {
            program.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
            program.setFloatsUniform("uTexel", floatArrayOf(1f / inputWidth, 1f / inputHeight))
            program.setFloatUniform("uAmount", amount)
        } catch (e: Exception) { throw VideoFrameProcessingException(e) }
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: Exception) { throw VideoFrameProcessingException(e, presentationTimeUs) }
    }

    override fun release() {
        super.release()
        try { program.delete() } catch (_: Exception) {}
    }
}
