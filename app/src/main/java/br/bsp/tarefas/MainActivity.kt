package br.bsp.tarefas

import android.Manifest
import android.content.pm.PackageManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts

class MainActivity : ComponentActivity() {
    private val pedirNotificacao =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Store.init(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pedirNotificacao.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (intent?.getBooleanExtra("porque", false) == true) Nav.abrirPorque = true
        if (intent?.getBooleanExtra("planejar", false) == true) Nav.abrirNova = true
        if (intent?.getBooleanExtra("listas", false) == true) Nav.abrirListas = true
        ViagemAviso.agendar(this)
        intent?.getStringExtra("localBruto")?.let { Nav.localBruto = it }
        Porque.agendar(this)
        Planejar.agendar(this)
        RotinaAgenda.todas(this)
        setContent {
            BspTheme { App() }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("porque", false)) Nav.abrirPorque = true
        if (intent.getBooleanExtra("planejar", false)) Nav.abrirNova = true
        if (intent.getBooleanExtra("listas", false)) Nav.abrirListas = true
        intent.getStringExtra("localBruto")?.let { Nav.localBruto = it }
    }
}
