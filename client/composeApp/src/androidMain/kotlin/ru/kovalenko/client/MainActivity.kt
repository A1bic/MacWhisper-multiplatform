package ru.kovalenko.client

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import ru.kovalenko.client.data.AppContext
import ru.kovalenko.client.data.ExportDelegate
import ru.kovalenko.client.data.FilePickerDelegate
import ru.kovalenko.client.data.PermissionDelegate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppContext.init(this)
        val launcher =
            registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                FilePickerDelegate.handleResult(uri)
            }
        FilePickerDelegate.register(launcher)
        val exportLauncher =
            registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
                ExportDelegate.handleResult(uri)
            }
        ExportDelegate.register(exportLauncher)
        val permissionLauncher =
            registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                PermissionDelegate.handleResult(granted)
            }
        PermissionDelegate.register(permissionLauncher)
        requestLocalNetworkPermission()
        setContent { App() }
    }

    private fun requestLocalNetworkPermission() {
        if (Build.VERSION.SDK_INT >= 36) {
            val permission = Manifest.permission.ACCESS_LOCAL_NETWORK
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(permission), 100)
            }
        }
    }
}
