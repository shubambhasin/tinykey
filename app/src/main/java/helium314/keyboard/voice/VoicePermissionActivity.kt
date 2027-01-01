// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.voice

import android.Manifest
import android.app.Activity
import android.os.Build
import android.os.Bundle

/**
 * Shows the system's microphone permission dialog and closes. A keyboard is a service and cannot show that dialog
 * itself, so the mic key opens this invisible activity the first time it is used.
 */
class VoicePermissionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Before Android 6 the permission is granted when the app is installed.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 0)
        else finish()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        finish()
    }
}
