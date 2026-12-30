package dev.terra.code

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal data class GalleryModel(val title: String, val model: HubFile, val gated: Boolean = false) {
    val page get() = "https://huggingface.co/${model.repo}"
    val gpu get() = model.file.endsWith("-gpu.litertlm", true)
}

// Public catalog metadata is pinned independently of the changing default branch.
// Restricted entries only open the publisher's page or download in the browser.
internal val liteCatalog = listOf(
    GalleryModel("Gemma 4 E4B IT", HubFile(
        "litert-community/gemma-4-E4B-it-litert-lm", "b36a48015f01c40eb6f973fc4dd3b7e67d1f734e",
        "gemma-4-E4B-it.litertlm", 3486040064L,
        "5fe10535721076d52470ace26f54952b1648fbbaf5e56f707e5432a74dc5bd1d")),
    GalleryModel("Gemma 4 E2B IT", HubFile(
        "litert-community/gemma-4-E2B-it-litert-lm", "c6a1202a829ddd234650c1adaebfa7215c935c8b",
        "gemma-4-E2B-it.litertlm", 2481831936L,
        "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415")),
    GalleryModel("Gemma 4 E4B IT · GPU", HubFile(
        "litert-community/gemma-4-E4B-it-litert-lm", "b36a48015f01c40eb6f973fc4dd3b7e67d1f734e",
        "gemma-4-E4B-it-gpu.litertlm", 3357796980L,
        "06ae3ca30bb4d7f98b4a34444cf67d31ce822d71af91de7ad5b3f808d4508e2a")),
    GalleryModel("Gemma 4 E2B IT · GPU", HubFile(
        "litert-community/gemma-4-E2B-it-litert-lm", "c6a1202a829ddd234650c1adaebfa7215c935c8b",
        "gemma-4-E2B-it-gpu.litertlm", 2386877044L,
        "3128b3d7ac7f261fce24d69fb25f1c6138be9abda54f54d6693c759564121396")),
    GalleryModel("Qwen3 0.6B · 4-bit", HubFile(
        "litert-community/Qwen3-0.6B", "8d42ab5f1db14cad987fac57aeb17d070f9e180d",
        "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm", 343490560L,
        "bf1aba9ce8d963124407353c6aa4cbf72eba78db21ae133de983eac672ce83e0")),
    GalleryModel("SmolLM2 360M Instruct", HubFile(
        "litert-community/SmolLM2-360M-Instruct", "327625a06971d1333da38549f7680e30ced80a6e",
        "SmolLM2_360M_instruct.litertlm", 373719040L,
        "8e2834da211b439751af968ed650febdde5a8cb8d88bc6c1a3059f049caa5c2e")),
    GalleryModel("Granite 4.0 350M", HubFile(
        "litert-community/granite-4.0-350m-litert-lm", "6f1e9bce89b174930a79de82d0dcdede708f8c34",
        "granite-4.0-350m_q8_ekv1280.litertlm", 468209584L,
        "c8e9a29493f62b7c44461fb36980987c4c1454c75e95f57ba0539a8edc9dce76")),
    GalleryModel("Qwen3 0.6B", HubFile(
        "litert-community/Qwen3-0.6B", "8d42ab5f1db14cad987fac57aeb17d070f9e180d",
        "Qwen3-0.6B.litertlm", 613722264L,
        "c5f39b4191926786c3e6668b62af4d6eb15248dfc7a5348252a9b406f33f2108")),
    GalleryModel("Qwen3 1.7B · 4-bit", HubFile(
        "litert-community/Qwen3-1.7B", "3e71fdc616e563401dead2e0992fbf39c79390f6",
        "Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm", 977184032L,
        "2a72330b504a6596d53a2c00923c57173b10f1b83e6a541213ffec08d1fc5de8")),
    GalleryModel("Qwen2.5 1.5B Instruct", HubFile(
        "litert-community/Qwen2.5-1.5B-Instruct", "60257f9f1d00ca1f24cc5ce3b829b4139be1ca2b",
        "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm", 1597922856L,
        "c4a9b7289365ab80fe599b844b77ad253eb3c53fb0e5d963d699146a6f01255e")),
    GalleryModel("Qwen3 1.7B", HubFile(
        "litert-community/Qwen3-1.7B", "3e71fdc616e563401dead2e0992fbf39c79390f6",
        "Qwen3_1.7B.litertlm", 1754890240L,
        "e40599625f3e446d6522674586a40566d6a3a117af608f6e9ea46ac86d326461")),
    GalleryModel("DeepSeek R1 Distill Qwen 1.5B", HubFile(
        "litert-community/DeepSeek-R1-Distill-Qwen-1.5B", "1e4af2ff557cbb7b7ff12ff4b0a7a1fac1f126a5",
        "DeepSeek-R1-Distill-Qwen-1.5B_multi-prefill-seq_q8_ekv4096.litertlm", 1833451520L,
        "69b35f01759eed765641ab4af589bbe98131fd2825662a086d9037409b8c1295")),
    GalleryModel("Qwen2.5 Coder 3B Instruct", HubFile(
        "litert-community/Qwen2.5-Coder-3B-Instruct", "1a4016129cc70e5b4b4f1001f8d86d3895109f8a",
        "Qwen2.5_Coder_3B_It.litertlm", 3433083824L,
        "78d23da074383f52f852b945b8090870e6c9dded02a842f535ee3ccb9e2874f3")),
    GalleryModel("Phi-4 Mini Instruct", HubFile(
        "litert-community/Phi-4-mini-instruct", "56afc01737f19f1b3fc9713be1f9cc859e4684b6",
        "Phi-4-mini-instruct_multi-prefill-seq_q8_ekv4096.litertlm", 3910090752L,
        "7764d4deb53800578307be33039476b38a6c370fff71bedb3c0552563e23ab02")),
    GalleryModel("Gemma 3 270M IT", HubFile(
        "litert-community/gemma-3-270m-it", "9d2093270fb5aa49a986b49b5779d763dde7b630",
        "gemma3-270m-it-q8.litertlm", 304005120L,
        "757e9119fa5bd667a2774fb470ac4afcd3190a21c677f8e69a5d6bc908abdd63"), gated = true),
    GalleryModel("Gemma 3 1B IT", HubFile(
        "litert-community/Gemma3-1B-IT", "a9bd85643f05cdb1e5cd5af7ba4e74b0e8210ca0",
        "Gemma3-1B-IT_multi-prefill-seq_q4_ekv4096.litertlm", 584417280L,
        "1325ae366d31950f137c9c357b9fa89448b176d76998180c08ceaca78bba98be"), gated = true),
)

private val identifier = Regex("[A-Za-z0-9_][A-Za-z0-9_.-]{0,95}")
private val fileSegment = Regex("[A-Za-z0-9_][A-Za-z0-9_.() +\\-]{0,179}")
private val hash = Regex("[0-9a-f]{64}")
private val revision = Regex("[0-9a-f]{40}")

/** Only parse public model file links. Never forward a user-supplied query or token. */
internal fun parseLiteLink(value: String): HubRef? {
    val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return null
    if (uri.scheme != "https" || uri.rawAuthority != "huggingface.co" ||
        uri.rawQuery !in listOf(null, "download=true", "download=1") || uri.rawFragment != null) return null
    val pieces = uri.rawPath.removePrefix("/").split('/')
    if (pieces.size < 5 || pieces[2] !in listOf("resolve", "blob") ||
        !listOf(pieces[0], pieces[1], pieces[3]).all { identifier.matches(it) }) return null
    val file = pieces.drop(4).joinToString("/").replace("%20", " ")
    if (!file.endsWith(".litertlm", true) || file.length > 384 ||
        !file.split('/').all { fileSegment.matches(it) }) return null
    return HubRef(pieces.take(2).joinToString("/"), pieces[3], file)
}

internal fun liteMetadata(ref: HubRef, json: String): GalleryModel {
    val body = JSONObject(json)
    val commit = body.getString("sha")
    val file = requireNotNull(ref.file)
    require(body.getString("id") == ref.repo && !body.optBoolean("private") && !body.optBoolean("disabled"))
    require(revision.matches(commit) && (!revision.matches(ref.revision) || commit == ref.revision))
    val entries = body.getJSONArray("siblings")
    val item = (0 until entries.length()).asSequence().mapNotNull { entries.optJSONObject(it) }
        .first { it.optString("rfilename") == file }
    val lfs = item.getJSONObject("lfs")
    val digest = lfs.getString("sha256")
    val size = lfs.getLong("size")
    require(size in 64L..(64L shl 30) && size == item.optLong("size", size) && hash.matches(digest))
    val model = HubFile(ref.repo, commit, file, size, digest)
    require(parseLiteLink(model.url) == ref.copy(revision = commit))
    return GalleryModel(file.substringAfterLast('/'), model, body.optString("gated", "false") != "false")
}

internal suspend fun inspectLiteLink(url: String): GalleryModel = withContext(Dispatchers.IO) {
    val ref = requireNotNull(parseLiteLink(url))
    val path = "https://huggingface.co/api/models/${ref.repo}/revision/${ref.revision}?blobs=true"
    val connection = URL(path).openConnection() as HttpsURLConnection
    try {
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 12_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("Accept", "application/json")
        val max = 2 * 1024 * 1024
        require(connection.responseCode == 200 && connection.contentLengthLong <= max)
        val out = ByteArrayOutputStream()
        connection.inputStream.use { input ->
            val buffer = ByteArray(16384)
            while (true) {
                ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                require(out.size() + count <= max)
                out.write(buffer, 0, count)
            }
        }
        liteMetadata(ref, out.toString("UTF-8"))
    } finally { connection.disconnect() }
}

internal class LiteAccessRequired : IOException()
internal class LiteNoSpace : IOException()
internal class LiteSizeError : IOException()
internal class LiteDigestError : IOException()

/** Always start at the pinned public file and re-check each CDN redirect. No tokens or user headers. */
internal suspend fun fetchLite(
    file: HubFile, interrupt: ((() -> Unit)?) -> Unit,
    consume: suspend (InputStream) -> Unit
) {
    require(revision.matches(file.commit) && hash.matches(file.sha256))
    require(parseLiteLink(file.url) == HubRef(file.repo, file.commit, file.file))
    var url = URL(file.url)
    repeat(6) {
        currentCoroutineContext().ensureActive()
        require(hubDownloadAllowed(url))
        val connection = url.openConnection() as HttpsURLConnection
        interrupt { connection.disconnect() }
        try {
            currentCoroutineContext().ensureActive()
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 35_000
            connection.useCaches = false
            connection.setRequestProperty("Accept-Encoding", "identity")
            when (connection.responseCode) {
                301, 302, 303, 307, 308 ->
                    url = URL(url, connection.getHeaderField("Location") ?: throw IOException())
                401, 403 -> throw LiteAccessRequired()
                200 -> {
                    if (connection.contentLengthLong >= 0 && connection.contentLengthLong != file.size) throw LiteSizeError()
                    connection.inputStream.use { input ->
                        interrupt { connection.disconnect(); input.close() }
                        consume(input)
                    }
                    return
                }
                else -> throw IOException()
            }
        } finally {
            interrupt(null)
            connection.disconnect()
        }
    }
    throw IOException()
}
