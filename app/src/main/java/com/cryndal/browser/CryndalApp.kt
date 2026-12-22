/*
 * Copyright © 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * The MPL-2.0 also grants the rights of the GNU GPL, LGPL and AGPL
 * licences under its Secondary Licences terms. Distributed as is,
 * without warranty of any kind. Cryndal Software, the Cryndal name and
 * the Cryndal logo are trademarks of Cryndal Software.
 */

package com.cryndal.browser

import android.app.Application
import com.cryndal.browser.core.AdBlock
import com.cryndal.browser.core.CrashLog
import com.cryndal.browser.core.Lang
import com.cryndal.browser.core.PrefsStore
import com.cryndal.browser.core.Trace
import com.cryndal.browser.security.Backup

class HyperApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        PrefsStore.migrateLegacyData(this)
        Backup.applyPendingWebViewRestore(this)
        Trace.init(this)
        Lang.init(this, PrefsStore.prefs(this))
        Thread { AdBlock.init(this) }.start()
    }
}
