// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package app.maket.platform

import kotlinx.cinterop.useContents
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageGetAlphaInfo
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.Photos.PHAccessLevelAddOnly
import platform.Photos.PHAssetCreationRequest
import platform.Photos.PHAssetResourceTypePhoto
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusDenied
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHAuthorizationStatusRestricted
import platform.Photos.PHPhotoLibrary
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIAdaptivePresentationControllerDelegateProtocol
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePNGRepresentation
import platform.UIKit.UIPresentationController
import platform.UIKit.presentationController
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.darwin.NSObject
import kotlin.coroutines.resume

/** UIKit keeps its delegates weakly: the open picker's one is held here. */
internal var held: Any? = null

internal class PictureChoice(private val done: CompletableDeferred<List<PHPickerResult>>) : NSObject(), PHPickerViewControllerDelegateProtocol, UIAdaptivePresentationControllerDelegateProtocol {
    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        done.complete(didFinishPicking.mapNotNull { it as? PHPickerResult })
    }

    override fun presentationControllerDidDismiss(presentationController: UIPresentationController) { done.complete(emptyList()) }
}

/** The system photo picker: the app sees only what was picked, so there is no permission to ask for. */
private suspend fun pickPhotos(most: Int): List<ByteArray> {
    val done = CompletableDeferred<List<PHPickerResult>>()
    onMain {
        val top = topController()
        if (top == null) done.complete(emptyList())
        else {
            val config = PHPickerConfiguration().apply { filter = PHPickerFilter.imagesFilter; selectionLimit = most.toLong() }
            val choice = PictureChoice(done)
            held = choice
            val picker = PHPickerViewController(configuration = config)
            picker.delegate = choice
            top.presentViewController(picker, animated = true, completion = null)
            picker.presentationController?.delegate = choice
        }
    }
    val picked = done.await()
    held = null
    return withContext(ioDispatcher) {
        picked.mapNotNull { r ->
            val data: NSData? = suspendCancellableCoroutine { co ->
                r.itemProvider.loadDataRepresentationForTypeIdentifier("public.image") { d, _ -> if (co.isActive) co.resume(d) }
            }
            data?.let { shrinkPicked(it) }
        }
    }
}

actual suspend fun pickImageBytes(): ByteArray? = pickPhotos(1).firstOrNull()

actual suspend fun pickImagesBytes(): List<ByteArray> = pickPhotos(30)

/** A picked picture, no bigger than 2048 px on its long side; iPhone's own HEIC becomes JPEG, which every device opens. */
internal fun shrinkPicked(raw: NSData): ByteArray? {
    val bytes = raw.toBytes()
    fun head(vararg b: Int) = bytes.size > b.size && b.indices.all { b[it] < 0 || (bytes[it].toInt() and 0xFF) == b[it] }
    val known = head(0x89, 0x50, 0x4E, 0x47) || head(0xFF, 0xD8, 0xFF) || head(0x47, 0x49, 0x46) || head(0x52, 0x49, 0x46, 0x46, -1, -1, -1, -1, 0x57, 0x45, 0x42, 0x50) || head(0x42, 0x4D)
    val image = UIImage.imageWithData(raw) ?: return if (known) bytes else null
    val (w, h) = image.size.useContents { width * image.scale to height * image.scale }
    if (w < 1.0 || h < 1.0) return null
    if (known && maxOf(w, h) <= 2048.0 && bytes.size < 3_000_000) return bytes
    val k = minOf(1.0, 2048.0 / maxOf(w, h))
    val alpha = when (CGImageGetAlphaInfo(image.CGImage)) {
        CGImageAlphaInfo.kCGImageAlphaNone, CGImageAlphaInfo.kCGImageAlphaNoneSkipFirst, CGImageAlphaInfo.kCGImageAlphaNoneSkipLast -> false
        else -> true
    }
    // (drawing it also turns a photo the way its camera was held)
    UIGraphicsBeginImageContextWithOptions(CGSizeMake(w * k, h * k), !alpha, 1.0)
    image.drawInRect(CGRectMake(0.0, 0.0, w * k, h * k))
    val out = UIGraphicsGetImageFromCurrentImageContext()
    UIGraphicsEndImageContext()
    return out?.let { if (alpha) UIImagePNGRepresentation(it) else UIImageJPEGRepresentation(it, 0.9) }?.toBytes()
}

private class FileChoice(private val done: CompletableDeferred<List<NSURL>>) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) { done.complete(didPickDocumentsAtURLs.mapNotNull { it as? NSURL }) }
    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) { done.complete(emptyList()) }
}

private suspend fun pickFiles(many: Boolean): List<Pair<String, ByteArray>> {
    val done = CompletableDeferred<List<NSURL>>()
    onMain {
        val top = topController()
        if (top == null) done.complete(emptyList())
        else {
            val choice = FileChoice(done)
            held = choice
            // (any type: .noderaft and font files have none that every iPhone knows)
            val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeItem), asCopy = true)
            picker.allowsMultipleSelection = many
            picker.delegate = choice
            top.presentViewController(picker, animated = true, completion = null)
        }
    }
    val urls = done.await()
    held = null
    return withContext(ioDispatcher) { urls.mapNotNull { u -> readPicked(u)?.let { (u.lastPathComponent ?: "file") to it } } }
}

/** The bytes of a file from another app (which may have to be asked for access first). */
internal fun readPicked(url: NSURL): ByteArray? {
    val opened = url.startAccessingSecurityScopedResource()
    return try { NSData.dataWithContentsOfURL(url)?.toBytes() } finally { if (opened) url.stopAccessingSecurityScopedResource() }
}

actual suspend fun pickAnyFile(mimeTypes: List<String>): Pair<String, ByteArray>? = pickFiles(false).firstOrNull()

actual suspend fun pickAnyFiles(mimeTypes: List<String>): List<Pair<String, ByteArray>> = pickFiles(true)

/** Adds a picture to Photos as it is; asks for the permission the first time. Returns whether it is allowed already. */
internal fun saveToPhotos(data: NSData): Boolean {
    fun add() = PHPhotoLibrary.sharedPhotoLibrary().performChanges(
        { PHAssetCreationRequest.creationRequestForAsset().addResourceWithType(PHAssetResourceTypePhoto, data = data, options = null) },
        completionHandler = null,
    )
    return when (PHPhotoLibrary.authorizationStatusForAccessLevel(PHAccessLevelAddOnly)) {
        PHAuthorizationStatusAuthorized, PHAuthorizationStatusLimited -> { add(); true }
        PHAuthorizationStatusDenied, PHAuthorizationStatusRestricted -> false
        else -> {
            PHPhotoLibrary.requestAuthorizationForAccessLevel(PHAccessLevelAddOnly) { s -> if (s == PHAuthorizationStatusAuthorized || s == PHAuthorizationStatusLimited) add() }
            false
        }
    }
}
