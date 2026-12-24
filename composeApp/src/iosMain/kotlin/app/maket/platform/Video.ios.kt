// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package app.maket.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.plus
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.readValue
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFoundation.AVAssetImageGenerator
import platform.AVFoundation.AVMediaTypeAudio
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVMutableVideoComposition
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerActionAtItemEndPause
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerItemVideoOutput
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.actionAtItemEnd
import platform.AVFoundation.addOutput
import platform.AVFoundation.currentTime
import platform.AVFoundation.duration
import platform.AVFoundation.naturalSize
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVFoundation.preferredTransform
import platform.AVFoundation.rate
import platform.AVFoundation.replaceCurrentItemWithPlayerItem
import platform.AVFoundation.seekToTime
import platform.AVFoundation.videoComposition
import platform.AVFoundation.tracksWithMediaType
import platform.AVFoundation.volume
import platform.CoreGraphics.CGRectApplyAffineTransform
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMakeWithSeconds
import platform.CoreMedia.kCMTimeZero
import platform.CoreVideo.CVPixelBufferGetBaseAddress
import platform.CoreVideo.CVPixelBufferGetBytesPerRow
import platform.CoreVideo.CVPixelBufferGetHeight
import platform.CoreVideo.CVPixelBufferGetWidth
import platform.CoreVideo.CVPixelBufferLockBaseAddress
import platform.CoreVideo.CVPixelBufferRelease
import platform.CoreVideo.CVPixelBufferUnlockBaseAddress
import platform.CoreVideo.kCVPixelBufferLock_ReadOnly
import platform.CoreVideo.kCVPixelFormatType_32BGRA
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.presentationController
import platform.posix.memcpy
import kotlin.coroutines.resume

actual fun fileSize(path: String): Long =
    (NSFileManager.defaultManager.attributesOfItemAtPath(path, null)?.get(NSFileSize) as? NSNumber)?.longLongValue ?: 0L

actual suspend fun pickVideo(to: (extension: String) -> String): PickedVideo? {
    val done = CompletableDeferred<List<PHPickerResult>>()
    onMain {
        val top = topController()
        if (top == null) done.complete(emptyList())
        else {
            val config = PHPickerConfiguration().apply { filter = PHPickerFilter.videosFilter; selectionLimit = 1 }
            val choice = PictureChoice(done)
            held = choice
            val picker = PHPickerViewController(configuration = config)
            picker.delegate = choice
            top.presentViewController(picker, animated = true, completion = null)
            picker.presentationController?.delegate = choice
        }
    }
    val picked = done.await().firstOrNull()
    held = null
    if (picked == null) return null
    return withContext(ioDispatcher) {
        suspendCancellableCoroutine { co ->
            picked.itemProvider.loadFileRepresentationForTypeIdentifier("public.movie") { url, _ ->
                // (the file is gone when this block returns)
                val r = url?.let { u ->
                    val out = to(u.pathExtension ?: "mov")
                    val fm = NSFileManager.defaultManager
                    fm.createDirectoryAtPath(out.substringBeforeLast('/'), true, null, null)
                    if (fm.copyItemAtURL(u, NSURL.fileURLWithPath(out), null)) PickedVideo(out, picked.itemProvider.suggestedName ?: "Video") else null
                }
                if (co.isActive) co.resume(r)
            }
        }
    }
}

/** The size of the picture as it is seen (a phone held upright films lying down), and the asset. */
private fun AVURLAsset.seen(): Pair<Double, Double>? {
    val t = tracksWithMediaType(AVMediaTypeVideo).firstOrNull() as? platform.AVFoundation.AVAssetTrack ?: return null
    val (w, h) = t.naturalSize.useContents { width to height }
    return CGRectApplyAffineTransform(CGRectMake(0.0, 0.0, w, h), t.preferredTransform).useContents { size.width to size.height }
}

actual suspend fun videoInfo(path: String): VideoInfo? = withContext(ioDispatcher) {
    val asset = AVURLAsset(uRL = NSURL.fileURLWithPath(path), options = null)
    val (w, h) = asset.seen() ?: return@withContext null
    val g = AVAssetImageGenerator(asset = asset).apply {
        appliesPreferredTrackTransform = true
        maximumSize = CGSizeMake(1600.0, 1600.0)
    }
    val image = g.copyCGImageAtTime(kCMTimeZero.readValue(), null, null) ?: return@withContext null
    val jpeg = UIImageJPEGRepresentation(UIImage.imageWithCGImage(image), 0.9)?.toBytes() ?: return@withContext null
    VideoInfo(CMTimeGetSeconds(asset.duration).toFloat(), w.toInt(), h.toInt(), asset.tracksWithMediaType(AVMediaTypeAudio).isNotEmpty(), jpeg)
}

actual fun openVideo(path: String, width: Int, height: Int): VideoPlayer? = runCatching { IosVideo(path, width, height) }.getOrNull()

/** The system's player; its decoder gives pictures of just the size they are shown at, asked for once per screen frame. */
private class IosVideo(path: String, private val width: Int, private val height: Int) : VideoPlayer {
    private val asset = AVURLAsset(uRL = NSURL.fileURLWithPath(path), options = null)
    private val item = AVPlayerItem(asset = asset)
    private val output = AVPlayerItemVideoOutput(
        pixelBufferAttributes = mapOf<Any?, Any?>("PixelFormatType" to kCVPixelFormatType_32BGRA.toLong(), "Width" to width.toLong(), "Height" to height.toLong()),
    )
    private val player = AVPlayer(playerItem = item)
    private val given = ArrayDeque<org.jetbrains.skia.Bitmap>()
    private var speed = 1f
    private var looping = false
    private var going = false
    private var closed = false
    override var ended = false
        private set
    private val watch: Any

    init {
        // (turns pictures the way the camera was held: the raw output doesn't)
        val c = AVMutableVideoComposition.videoCompositionWithPropertiesOfAsset(asset)
        item.videoComposition = c
        item.addOutput(output)
        player.actionAtItemEnd = AVPlayerActionAtItemEndPause
        player.volume = 0f
        watch = NSNotificationCenter.defaultCenter.addObserverForName(AVPlayerItemDidPlayToEndTimeNotification, item, NSOperationQueue.mainQueue) { _ ->
            if (closed) return@addObserverForName
            if (looping) player.seekToTime(kCMTimeZero.readValue(), kCMTimeZero.readValue(), kCMTimeZero.readValue()) { _ ->
                // (told on a thread of the player's own)
                NSOperationQueue.mainQueue.addOperationWithBlock { if (going && !closed) go() }
            }
            else { going = false; ended = true }
        }
    }

    private fun go() { player.play(); if (speed != 1f) player.rate = speed }

    override fun frame(): ImageBitmap? {
        if (closed) return null
        val t = item.currentTime()
        if (!output.hasNewPixelBufferForItemTime(t)) return null
        val buffer = output.copyPixelBufferForItemTime(t, null) ?: return null
        try {
            CVPixelBufferLockBaseAddress(buffer, kCVPixelBufferLock_ReadOnly)
            val w = CVPixelBufferGetWidth(buffer).toInt(); val h = CVPixelBufferGetHeight(buffer).toInt(); val row = CVPixelBufferGetBytesPerRow(buffer).toInt()
            val from = CVPixelBufferGetBaseAddress(buffer) ?: return null
            // (straight into the picture's own memory: one copy, nothing for the garbage collector)
            val b = org.jetbrains.skia.Bitmap()
            b.allocPixels(org.jetbrains.skia.ImageInfo(w, h, org.jetbrains.skia.ColorType.BGRA_8888, org.jetbrains.skia.ColorAlphaType.OPAQUE))
            val to = b.peekPixels()!!
            val into = kotlinx.cinterop.interpretCPointer<kotlinx.cinterop.ByteVar>(to.addr)!!
            val src = from.reinterpret<kotlinx.cinterop.ByteVar>()
            if (to.rowBytes == row) memcpy(into, src, (row * h).toULong())
            else for (y in 0 until h) memcpy(into + y.toLong() * to.rowBytes, src + y.toLong() * row, (w * 4).toULong())
            to.close()
            CVPixelBufferUnlockBaseAddress(buffer, kCVPixelBufferLock_ReadOnly)
            b.setImmutable()
            given.addLast(b)
            while (given.size > 4) given.removeFirst().close()
            return b.asComposeImageBitmap()
        } finally { CVPixelBufferRelease(buffer) }
    }

    override val position: Float get() = CMTimeGetSeconds(item.currentTime()).toFloat().let { if (it.isFinite()) it else 0f }
    override fun play() { ended = false; going = true; go() }
    override fun pause() { going = false; player.pause() }
    override fun seek(seconds: Float) { ended = false; player.seekToTime(CMTimeMakeWithSeconds(seconds.toDouble(), 600), kCMTimeZero.readValue(), kCMTimeZero.readValue()) }
    override fun loop(on: Boolean) { looping = on }
    override fun volume(v: Float) {
        player.volume = v
        // Heard even with the ring switch off, as videos are; silent ones don't stop the user's music
        AVAudioSession.sharedInstance().setCategory(if (v > 0f) AVAudioSessionCategoryPlayback else AVAudioSessionCategoryAmbient, null)
    }
    override fun speed(v: Float) { speed = v; if (going) player.rate = v }
    override fun close() {
        if (closed) return
        closed = true; going = false
        player.pause()
        NSNotificationCenter.defaultCenter.removeObserver(watch)
        player.replaceCurrentItemWithPlayerItem(null)
    }
}
