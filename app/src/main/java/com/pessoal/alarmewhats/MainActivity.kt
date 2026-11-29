package com.pessoal.alarmewhats

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var statusBox: LinearLayout
    private lateinit var contactsBox: LinearLayout
    private lateinit var recentBox: LinearLayout
    private lateinit var input: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(32))
        }

        // Permissões
        root.addView(header("Permissões"))
        statusBox = vbox()
        root.addView(statusBox)

        // Configuração
        root.addView(header("Configuração"))
        root.addView(Switch(this).apply {
            text = "Alarme ativado"
            isChecked = Prefs.isEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, on -> Prefs.setEnabled(this@MainActivity, on) }
            setPadding(0, dp(8), 0, dp(8))
        })
        root.addView(Switch(this).apply {
            text = "Ignorar mensagens em grupos"
            isChecked = Prefs.ignoreGroups(this@MainActivity)
            setOnCheckedChangeListener { _, on -> Prefs.setIgnoreGroups(this@MainActivity, on) }
            setPadding(0, dp(8), 0, dp(8))
        })

        // Contatos
        root.addView(header("Contatos que disparam o alarme"))
        root.addView(note("Use o nome exatamente como aparece no WhatsApp ou o número (para quem não está salvo na agenda)."))
        val addRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        input = EditText(this).apply {
            hint = "Nome ou número"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            imeOptions = EditorInfo.IME_ACTION_DONE
            isSingleLine = true
            setOnEditorActionListener { _, _, _ -> addFromInput(); true }
        }
        addRow.addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addRow.addView(Button(this).apply {
            text = "Adicionar"
            setOnClickListener { addFromInput() }
        })
        root.addView(addRow)
        contactsBox = vbox()
        root.addView(contactsBox)

        // Remetentes recentes
        root.addView(header("Mensagens recentes no WhatsApp"))
        root.addView(note("Quem mandou mensagem desde que o app tem acesso. Toque em + para cadastrar com o nome exato."))
        recentBox = vbox()
        root.addView(recentBox)
        root.addView(Button(this).apply {
            text = "Limpar lista"
            setOnClickListener { Prefs.clearRecent(this@MainActivity); refresh() }
        })

        // Teste
        root.addView(header("Teste"))
        root.addView(Button(this).apply {
            text = "Testar alarme agora"
            setOnClickListener { AlarmPlayer.start(this@MainActivity, "Teste") }
        })
        root.addView(note("Para testar de verdade, peça para um contato da lista mandar uma mensagem com o celular bloqueado."))

        setContentView(ScrollView(this).apply { addView(root) })

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refresh()
    }

    private fun addFromInput() {
        val name = input.text.toString()
        if (name.isBlank()) return
        Prefs.addContact(this, name)
        input.setText("")
        refresh()
    }

    private fun refresh() {
        // Permissões
        statusBox.removeAllViews()
        val nm = getSystemService(NotificationManager::class.java)
        val pm = getSystemService(PowerManager::class.java)

        statusBox.addView(statusRow(
            "Acesso às notificações",
            nm.isNotificationListenerAccessGranted(ComponentName(this, WaListener::class.java))
        ) { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) })

        if (Build.VERSION.SDK_INT >= 33) {
            statusBox.addView(statusRow(
                "Mostrar notificações",
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            ) { openAppSettings() })
        }

        statusBox.addView(statusRow(
            "Sem restrição de bateria",
            pm.isIgnoringBatteryOptimizations(packageName)
        ) {
            try {
                startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
                )
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        })

        if (Build.VERSION.SDK_INT >= 34) {
            statusBox.addView(statusRow("Tela cheia sobre o bloqueio", nm.canUseFullScreenIntent()) {
                try {
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:$packageName"))
                    )
                } catch (_: Exception) {
                    openAppSettings()
                }
            })
        }

        // Contatos
        contactsBox.removeAllViews()
        val contacts = Prefs.contacts(this)
        if (contacts.isEmpty()) contactsBox.addView(note("Nenhum contato cadastrado."))
        contacts.forEach { c ->
            contactsBox.addView(itemRow(c, "Remover") {
                Prefs.removeContact(this, c)
                refresh()
            })
        }

        // Recentes
        recentBox.removeAllViews()
        val recents = Prefs.recentSenders(this)
        if (recents.isEmpty()) recentBox.addView(note("Nada ainda."))
        recents.forEach { r ->
            val already = contacts.any { Matcher.matches(it, r) }
            recentBox.addView(itemRow(r, if (already) null else "+") {
                Prefs.addContact(this, r)
                Toast.makeText(this, "$r adicionado", Toast.LENGTH_SHORT).show()
                refresh()
            })
        }
    }

    private fun openAppSettings() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }

    // ---- Helpers de layout ----

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun vbox() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun header(t: String) = TextView(this).apply {
        text = t
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        setTextColor(Color.parseColor("#0B5D33"))
        setPadding(0, dp(20), 0, dp(4))
    }

    private fun note(t: String) = TextView(this).apply {
        text = t
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTextColor(Color.GRAY)
        setPadding(0, dp(2), 0, dp(6))
    }

    private fun statusRow(label: String, ok: Boolean, onFix: () -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(4))
        }
        row.addView(TextView(this).apply {
            text = (if (ok) "✅  " else "❌  ") + label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (!ok) row.addView(Button(this).apply {
            text = "Liberar"
            setOnClickListener { onFix() }
        })
        return row
    }

    private fun itemRow(label: String, action: String?, onClick: () -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, dp(2))
        }
        row.addView(TextView(this).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (action != null) row.addView(Button(this).apply {
            text = action
            setOnClickListener { onClick() }
        }) else row.addView(TextView(this).apply {
            text = "na lista"
            setTextColor(Color.GRAY)
            setPadding(dp(8), 0, dp(8), 0)
        })
        return row
    }
}
