package com.trabakutik.navegacion

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

// Pantalla única de la app de prueba: Empezar/Parar GuiaService. Sin mapa,
// sin estética — solo para comprobar que el motor habla y pita con la
// pantalla apagada.
class MainActivity : Activity() {

    private lateinit var estado: TextView
    private lateinit var boton: Button
    private var enMarcha = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        estado = TextView(this).apply {
            text = "Parado"
            textSize = 20f
            gravity = Gravity.CENTER
        }
        boton = Button(this).apply {
            text = "Empezar"
            setOnClickListener { alPulsar() }
        }
        val raiz = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            addView(estado)
            addView(boton)
        }
        setContentView(raiz)
    }

    private fun alPulsar() {
        if (enMarcha) detener() else pedirPermisosYEmpezar()
    }

    private val permisosNecesarios: Array<String>
        get() {
            val base = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                base.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            return base.toTypedArray()
        }

    private fun pedirPermisosYEmpezar() {
        val faltan = permisosNecesarios.filter {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }
        if (faltan.isEmpty()) {
            empezar()
        } else {
            requestPermissions(faltan.toTypedArray(), CODIGO_PERMISOS)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CODIGO_PERMISOS &&
            grantResults.isNotEmpty() &&
            grantResults.all { it == PackageManager.PERMISSION_GRANTED }
        ) {
            empezar()
        } else {
            estado.text = "Faltan permisos de ubicación"
        }
    }

    private fun empezar() {
        val intent = Intent(this, GuiaService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        enMarcha = true
        estado.text = "Guiando"
        boton.text = "Parar"
    }

    private fun detener() {
        stopService(Intent(this, GuiaService::class.java))
        enMarcha = false
        estado.text = "Parado"
        boton.text = "Empezar"
    }

    companion object {
        private const val CODIGO_PERMISOS = 1
    }
}
