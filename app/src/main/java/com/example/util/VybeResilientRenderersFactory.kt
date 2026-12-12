package com.example.util

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer

/**
 * Custom Media3 [DefaultRenderersFactory] whose [AudioSink] gracefully resynchronizes on
 * [AudioSink.UnexpectedDiscontinuityException] (common with variable-FPS camera MP4s, edit lists,
 * muxed streams, and Android emulator audio jitter) instead of emitting fatal `Audio sink error`
 * reports or halting video playback.
 */
@OptIn(UnstableApi::class)
class VybeResilientRenderersFactory(context: Context) : DefaultRenderersFactory(context) {

  override fun buildAudioSink(
    context: Context,
    enableFloatOutput: Boolean,
    enableAudioTrackPlaybackParams: Boolean
  ): AudioSink {
    val delegate = DefaultAudioSink.Builder(context)
      .setEnableFloatOutput(enableFloatOutput)
      .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
      .build()
    return DiscontinuityTolerantAudioSink(delegate)
  }
}

@OptIn(UnstableApi::class)
internal class DiscontinuityTolerantAudioSink(
  delegate: AudioSink
) : ForwardingAudioSink(delegate) {

  companion object {
    private const val TAG = "VybeAudioSink"

    fun isAudioDiscontinuity(throwable: Throwable?): Boolean {
      var cur = throwable
      var depth = 0
      while (cur != null && depth < 8) {
        if (cur is AudioSink.UnexpectedDiscontinuityException) return true
        cur = cur.cause
        depth++
      }
      return false
    }

    fun isRecoverableAudioPlaybackError(error: PlaybackException): Boolean {
      return isAudioDiscontinuity(error) ||
        error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
        error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED
    }
  }

  override fun setListener(listener: AudioSink.Listener) {
    super.setListener(object : AudioSink.Listener {
      override fun onPositionDiscontinuity() {
        listener.onPositionDiscontinuity()
      }

      override fun onPositionAdvancing(playoutStartSystemTimeMs: Long) {
        listener.onPositionAdvancing(playoutStartSystemTimeMs)
      }

      override fun onUnderrun(bufferSize: Int, bufferSizeMs: Long, elapsedSinceLastFeedMs: Long) {
        listener.onUnderrun(bufferSize, bufferSizeMs, elapsedSinceLastFeedMs)
      }

      override fun onSkipSilenceEnabledChanged(skipSilenceEnabled: Boolean) {
        listener.onSkipSilenceEnabledChanged(skipSilenceEnabled)
      }

      override fun onOffloadBufferEmptying() {
        listener.onOffloadBufferEmptying()
      }

      override fun onOffloadBufferFull() {
        listener.onOffloadBufferFull()
      }

      override fun onAudioSinkError(audioSinkError: Exception) {
        if (isAudioDiscontinuity(audioSinkError)) {
          // DefaultAudioSink automatically sets startMediaTimeUsNeedsSync = true right when
          // reporting UnexpectedDiscontinuityException, so avoid surfacing a fatal sink error.
          Log.w(TAG, "Resynced audio clock after timestamp discontinuity: ${audioSinkError.message}")
          return
        }
        listener.onAudioSinkError(audioSinkError)
      }

      override fun onAudioCapabilitiesChanged() {
        listener.onAudioCapabilitiesChanged()
      }

      override fun onAudioTrackInitialized(audioTrackConfig: AudioSink.AudioTrackConfig) {
        listener.onAudioTrackInitialized(audioTrackConfig)
      }

      override fun onAudioTrackReleased(audioTrackConfig: AudioSink.AudioTrackConfig) {
        listener.onAudioTrackReleased(audioTrackConfig)
      }

      override fun onSilenceSkipped() {
        listener.onSilenceSkipped()
      }
    })
  }

  override fun handleBuffer(
    buffer: ByteBuffer,
    presentationTimeUs: Long,
    encodedAccessUnitCount: Int
  ): Boolean {
    return try {
      super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    } catch (e: AudioSink.UnexpectedDiscontinuityException) {
      Log.w(TAG, "Recovering audio buffer discontinuity at ${presentationTimeUs}us")
      handleDiscontinuity()
      try {
        super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
      } catch (_: AudioSink.UnexpectedDiscontinuityException) {
        false
      }
    }
  }
}
