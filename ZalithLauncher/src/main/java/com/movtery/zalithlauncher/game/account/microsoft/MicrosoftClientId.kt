/*
 * Plag Launcher
 * Based on Zalith Launcher 2, Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.game.account.microsoft

import com.movtery.zalithlauncher.BuildKeys
import com.movtery.zalithlauncher.setting.AllSettings

/**
 * Plag Launcher: the ID (Application / client ID) of the app that signs the Microsoft login.
 *
 * A launcher cannot log players in with Microsoft without an app registered with Microsoft, and Mojang has to approve
 * that app for the Minecraft services (https://aka.ms/mce-reviewappid). This fork has no approved app of its own, and
 * it never borrows the ID of another launcher or of the official one. So the ID comes from one of two places:
 *
 * 1. the one the player pastes in the settings (no new build needed);
 * 2. the one that was built into this version (the `OAUTH_CLIENT_ID` of the build, may be empty).
 *
 * Without a valid one the login does not even start, and says why.
 */
object MicrosoftClientId {
    private val FORMAT = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

    /** An ID of an app is a UUID, like `00000000-0000-0000-0000-000000000000` */
    fun isValid(id: String): Boolean = FORMAT.matches(id.trim())

    /** The ID that was built into this version (empty when the build had none) */
    fun builtIn(): String = BuildKeys.OAUTH_CLIENT_ID.trim()

    /** The ID the login uses now: the one the player pasted (when there is one), else the one built into this version */
    fun current(): String {
        val own = AllSettings.microsoftClientId.getValue().trim()
        return if (own.isNotEmpty()) own else builtIn()
    }
}

/** The login has no valid ID of an app to log in with: nothing built into this version and nothing (valid) pasted */
class MicrosoftClientIdMissingException : RuntimeException("No valid Microsoft application (client) ID")

/** Microsoft did not accept the ID of the app; [detail] is what Microsoft said (may be empty) */
class MicrosoftClientIdRejectedException(val detail: String) : RuntimeException(detail)

/**
 * The player signed in with Microsoft, but the Minecraft services refused the app (HTTP 403, "Invalid app registration"):
 * the app is not approved by Mojang. It is not a block of the IP of the player.
 */
class MicrosoftAppNotApprovedException : RuntimeException("The app is not approved for the Minecraft services")
