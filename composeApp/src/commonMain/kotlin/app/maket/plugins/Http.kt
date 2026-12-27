// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 qwukato and the Noderaft contributors. See LICENSE and NOTICE.md.
package app.maket.plugins

class HttpAnswer(val code: Int, val say: String, val headers: Map<String, String>, val body: ByteArray)

/** Any request a plugin may make: `fetch`. Null when nobody answers. */
expect suspend fun httpSend(method: String, url: String, headers: Map<String, String>, body: ByteArray?): HttpAnswer?
