package com.fred.nfctags

import android.content.Context
import android.util.Base64

/**
 * Estado da emulação (HCE): qual conteúdo NDEF o celular serve como se fosse
 * uma tag, e se a emulação está ligada. Guardado em SharedPreferences para que
 * o serviço [NdefHostApduService] e a interface compartilhem o mesmo estado.
 */
object EmulationState {
    private const val PREFS = "nfc_emulation"
    private const val KEY_NDEF = "ndef"
    private const val KEY_NAME = "name"
    private const val KEY_ENABLED = "enabled"

    private fun prefs(ctx: Context) =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Define a tag ativa para emulação e já liga a emulação. */
    fun setActive(ctx: Context, name: String, ndefBase64: String) {
        prefs(ctx).edit()
            .putString(KEY_NDEF, ndefBase64)
            .putString(KEY_NAME, name)
            .putBoolean(KEY_ENABLED, true)
            .apply()
    }

    fun setEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun isEnabled(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_ENABLED, false)

    fun activeName(ctx: Context): String? {
        val n = prefs(ctx).getString(KEY_NAME, "") ?: ""
        return n.ifEmpty { null }
    }

    /** Bytes da mensagem NDEF ativa, ou null se não houver. */
    fun activeNdef(ctx: Context): ByteArray? {
        val b64 = prefs(ctx).getString(KEY_NDEF, "") ?: ""
        return if (b64.isEmpty()) null else Base64.decode(b64, Base64.NO_WRAP)
    }
}
