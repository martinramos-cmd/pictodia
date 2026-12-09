package org.pictodia.mobile

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.pictodia.shared.Arasaac
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Resultado mínimo de la API de ARASAAC (el JSON trae muchos más campos). */
@Serializable
data class PictoArasaac(val _id: Int, val keywords: List<Palabra> = emptyList()) {
    @Serializable data class Palabra(val keyword: String = "")
    val nombre get() = keywords.firstOrNull()?.keyword ?: "#$_id"
}

object ClienteArasaac {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun buscar(texto: String): List<PictoArasaac> = withContext(Dispatchers.IO) {
        val url = Arasaac.buscar(URLEncoder.encode(texto, "UTF-8").replace("+", "%20"))
        val con = URL(url).openConnection() as HttpURLConnection
        try {
            if (con.responseCode != 200) return@withContext emptyList() // 404 = sin resultados
            json.decodeFromString<List<PictoArasaac>>(con.inputStream.bufferedReader().readText())
        } finally { con.disconnect() }
    }

    /** PNG de 300 px: suficiente para un reloj y ligero para Bluetooth. */
    suspend fun descargar(id: Int): ByteArray = withContext(Dispatchers.IO) {
        URL(Arasaac.imagen(id, 300)).readBytes()
    }
}
