package com.fred.nfctags

import android.nfc.cardemulation.HostApduService
import android.os.Bundle

/**
 * Faz o celular responder a um leitor NFC como uma tag NDEF do tipo 4
 * (NFC Forum Type 4 Tag), via Host Card Emulation (HCE).
 *
 * O leitor seleciona a aplicação NDEF (AID D2760000850101), lê o arquivo de
 * capacidade (CC) e depois o arquivo NDEF. Este serviço entrega os bytes da
 * tag que o usuário escolheu emular em [EmulationState].
 *
 * Limites da plataforma: o Android gera um UID aleatório para a emulação; não
 * é possível emular o UID de uma tag nem cartões protegidos/criptografados.
 * Só o conteúdo NDEF (texto, URL, etc.) é servido.
 */
class NdefHostApduService : HostApduService() {

    // 0 = nenhum, 1 = arquivo CC, 2 = arquivo NDEF
    private var selectedFile = 0

    override fun processCommandApdu(commandApdu: ByteArray?, extras: Bundle?): ByteArray {
        if (commandApdu == null || commandApdu.size < 4) return SW_UNKNOWN

        val ndef = EmulationState.activeNdef(this)
        if (!EmulationState.isEnabled(this) || ndef == null) {
            return SW_FILE_NOT_FOUND
        }

        val ins = commandApdu[1]
        val p1 = commandApdu[2].toInt() and 0xFF
        val p2 = commandApdu[3].toInt() and 0xFF

        // SELECT
        if (ins == INS_SELECT) {
            if (p1 == 0x04) { // selecionar por AID (nome)
                return if (matchesAid(commandApdu, NDEF_AID)) {
                    selectedFile = 0
                    SW_OK
                } else SW_FILE_NOT_FOUND
            }
            if (p1 == 0x00 && p2 == 0x0C) { // selecionar por ID de arquivo
                return when (fileId(commandApdu)) {
                    0xE103 -> { selectedFile = 1; SW_OK }
                    0xE104 -> { selectedFile = 2; SW_OK }
                    else -> SW_FILE_NOT_FOUND
                }
            }
            return SW_FILE_NOT_FOUND
        }

        // READ BINARY
        if (ins == INS_READ_BINARY) {
            val offset = (p1 shl 8) or p2
            val le = if (commandApdu.size >= 5) commandApdu[commandApdu.size - 1].toInt() and 0xFF else 0
            val file = when (selectedFile) {
                1 -> ccFile(ndef.size)
                2 -> ndefFile(ndef)
                else -> return SW_FILE_NOT_FOUND
            }
            if (offset > file.size) return SW_FILE_NOT_FOUND
            val len = if (le == 0) file.size - offset else minOf(le, file.size - offset)
            val resp = ByteArray(len + 2)
            System.arraycopy(file, offset, resp, 0, len)
            resp[len] = 0x90.toByte()
            resp[len + 1] = 0x00
            return resp
        }

        return SW_UNKNOWN
    }

    override fun onDeactivated(reason: Int) {
        selectedFile = 0
    }

    private fun matchesAid(apdu: ByteArray, aid: ByteArray): Boolean {
        if (apdu.size < 5) return false
        val lc = apdu[4].toInt() and 0xFF
        if (lc != aid.size || apdu.size < 5 + lc) return false
        for (i in aid.indices) if (apdu[5 + i] != aid[i]) return false
        return true
    }

    private fun fileId(apdu: ByteArray): Int {
        if (apdu.size < 7) return -1
        val lc = apdu[4].toInt() and 0xFF
        if (lc != 2 || apdu.size < 5 + lc) return -1
        return ((apdu[5].toInt() and 0xFF) shl 8) or (apdu[6].toInt() and 0xFF)
    }

    /** Arquivo de capacidade (CC), somente leitura. */
    private fun ccFile(ndefSize: Int): ByteArray {
        val maxNdef = 0x8000
        return byteArrayOf(
            0x00, 0x0F,                 // CCLEN = 15
            0x20,                       // versão do mapeamento 2.0
            0x00, 0xFB.toByte(),        // MLe (máx. resposta)
            0x00, 0xF9.toByte(),        // MLc (máx. comando)
            0x04, 0x06,                 // TLV de controle do arquivo NDEF
            0xE1.toByte(), 0x04,        // ID do arquivo NDEF
            (maxNdef shr 8).toByte(), (maxNdef and 0xFF).toByte(), // tamanho máx.
            0x00,                       // leitura liberada
            0xFF.toByte()               // escrita bloqueada (somente leitura)
        )
    }

    /** Arquivo NDEF: 2 bytes de tamanho (NLEN) + mensagem. */
    private fun ndefFile(message: ByteArray): ByteArray {
        val out = ByteArray(message.size + 2)
        out[0] = (message.size shr 8).toByte()
        out[1] = (message.size and 0xFF).toByte()
        System.arraycopy(message, 0, out, 2, message.size)
        return out
    }

    companion object {
        private const val INS_SELECT = 0xA4.toByte()
        private const val INS_READ_BINARY = 0xB0.toByte()

        // AID da aplicação NDEF do NFC Forum (Type 4 Tag)
        private val NDEF_AID = byteArrayOf(
            0xD2.toByte(), 0x76, 0x00, 0x00, 0x85.toByte(), 0x01, 0x01
        )
        private val SW_OK = byteArrayOf(0x90.toByte(), 0x00)
        private val SW_FILE_NOT_FOUND = byteArrayOf(0x6A, 0x82.toByte())
        private val SW_UNKNOWN = byteArrayOf(0x6D, 0x00)
    }
}
