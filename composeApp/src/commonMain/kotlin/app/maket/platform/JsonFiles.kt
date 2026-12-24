// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.platform

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json

/** [value] as the bytes of a file. Written straight into bytes where that is possible: a design with photos is many megabytes. */
expect fun <T> Json.toBytes(serializer: SerializationStrategy<T>, value: T): ByteArray

/** Reads a file's [bytes]; throws when they are something else. */
expect fun <T> Json.fromBytes(serializer: DeserializationStrategy<T>, bytes: ByteArray): T

/** The new file takes the old one's place only once it is whole. */
expect fun writeWhole(path: String, bytes: ByteArray)
