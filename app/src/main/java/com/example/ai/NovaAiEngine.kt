package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "NovaAiEngine"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val SAFE_FALLBACK_MODEL = "gemini-2.5-flash"

private val IMAGE_MODELS = listOf(
    "gemini-nano-banana-2.1",
    "gemini-3.1-flash-image",
    "gemini-2.5-flash-image"
)

private val TEXT_MODEL_CHAIN = listOf(
    ModelAttempt(PRIMARY_MODEL, thinkingLevel = "LOW", timeoutMs = 30_000L),
    ModelAttempt(FALLBACK_MODEL, thinkingLevel = "MINIMAL", timeoutMs = 40_000L),
    ModelAttempt(SAFE_FALLBACK_MODEL, thinkingLevel = null, timeoutMs = 45_000L)
)

private const val IMAGE_TIMEOUT_MS = 60_000L
private const val MAX_FIX_ROUNDS = 2

data class DepartmentJobResult(
    val answer: String,
    val trace: List<String>,
    val litStations: Set<Int>,
    val fixStationIndex: Int = -1,
    val issues: List<String> = emptyList(),
    val bitmap: Bitmap? = null,
    val artifactTitle: String? = null,
    val artifactHtml: String? = null,
    val artifactExtra: String? = null
)

data class VerdictResult(
    val ok: Boolean,
    val issues: List<String>
)

data class VideoPlanResult(
    val title: String,
    val storyboard: String,
    val videoPrompt: String
)

class NovaAiEngine(
    private val client: GeminiDirectClient = GeminiDirectClient()
) {

    private val verdictSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject()
                .put(
                    "ok",
                    JSONObject()
                        .put("type", "BOOLEAN")
                        .put("description", "True if no problems or missing parts were found")
                )
                .put(
                    "issues",
                    JSONObject()
                        .put("type", "ARRAY")
                        .put("items", JSONObject().put("type", "STRING"))
                        .put("description", "Concise list of concrete issues to fix, empty when ok is true")
                )
        )
        .put("required", JSONArray().put("ok").put("issues"))

    private val videoPlanSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject()
                .put(
                    "title",
                    JSONObject()
                        .put("type", "STRING")
                        .put("description", "Short title of the video")
                )
                .put(
                    "storyboard",
                    JSONObject()
                        .put("type", "STRING")
                        .put("description", "Scene-by-scene storyboard combining environment, objects, and characters")
                )
                .put(
                    "video_prompt",
                    JSONObject()
                        .put("type", "STRING")
                        .put("description", "One cohesive production prompt for rendering the video")
                )
        )
        .put("required", JSONArray().put("title").put("storyboard").put("video_prompt"))

    private suspend fun askText(
        systemPrompt: String,
        parts: List<GeminiPart>,
        maxTokens: Int = 4096,
        onPartialText: ((String) -> Unit)? = null
    ): String = client.streamTextWithFallback(
        models = TEXT_MODEL_CHAIN,
        systemPrompt = systemPrompt,
        parts = parts,
        maxOutputTokens = maxTokens,
        onPartialText = onPartialText
    )

    private suspend fun askText(
        systemPrompt: String,
        promptText: String,
        images: List<Bitmap> = emptyList(),
        maxTokens: Int = 4096,
        onPartialText: ((String) -> Unit)? = null
    ): String {
        val parts = buildList {
            images.forEach { add(GeminiDirectClient.bitmapToInlinePart(it)) }
            add(GeminiPart.Text(promptText))
        }
        return askText(systemPrompt, parts, maxTokens, onPartialText)
    }

    private suspend fun askVerdict(
        systemPrompt: String,
        promptText: String,
        images: List<Bitmap> = emptyList()
    ): VerdictResult {
        val parts = buildList {
            images.forEach { add(GeminiDirectClient.bitmapToInlinePart(it)) }
            add(GeminiPart.Text(promptText))
        }
        val rawJson = client.generateJsonWithFallback(
            models = TEXT_MODEL_CHAIN,
            systemPrompt = systemPrompt,
            parts = parts,
            responseSchema = verdictSchema
        )
        if (rawJson.isBlank()) {
            return VerdictResult(ok = true, issues = emptyList())
        }
        return try {
            val obj = JSONObject(rawJson)
            val ok = obj.optBoolean("ok", true)
            val arr = obj.optJSONArray("issues")
            val issues = if (arr != null) {
                (0 until arr.length()).mapNotNull { i ->
                    arr.optString(i)?.takeIf { it.isNotBlank() }
                }
            } else {
                emptyList()
            }
            if (ok) VerdictResult(true, emptyList())
            else VerdictResult(false, issues.ifEmpty { listOf("Unspecified quality issue") })
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse structured verdict JSON", e)
            VerdictResult(ok = true, issues = emptyList())
        }
    }

    private suspend fun askVideoPlan(promptText: String): VideoPlanResult {
        val rawJson = client.generateJsonWithFallback(
            models = TEXT_MODEL_CHAIN,
            systemPrompt = NovaPrompts.V5,
            parts = listOf(GeminiPart.Text(promptText)),
            responseSchema = videoPlanSchema,
            maxOutputTokens = 6144
        )
        if (rawJson.isBlank()) {
            throw IllegalStateException("Video production assistant returned an empty plan.")
        }
        val obj = JSONObject(rawJson)
        return VideoPlanResult(
            title = obj.optString("title", "Nova Storyboard").ifBlank { "Nova Storyboard" },
            storyboard = obj.optString("storyboard", rawJson),
            videoPrompt = obj.optString("video_prompt", rawJson.take(1500))
        )
    }

    suspend fun runChatPipeline(
        message: String,
        history: List<Pair<String, String>>,
        onProgress: (stationIdx: Int, label: String, partialAnswer: String?) -> Unit
    ): DepartmentJobResult {
        client.requireApiKey()
        val convo = buildString {
            history.takeLast(6).forEach { (u, a) ->
                append("User: ").append(u).append('\n')
                append("NOVA: ").append(a).append('\n')
            }
            append("User: ").append(message)
        }
        val trace = mutableListOf<String>()
        val lit = mutableSetOf(0)

        onProgress(0, "Assistant 1 is thinking", null)
        var draft = askText(NovaPrompts.P1, convo) { partial ->
            if (!partial.startsWith("NEED_SUPPORT")) {
                onProgress(0, "Assistant 1 is writing", partial)
            }
        }
        trace.add("A1:draft")

        if (draft.startsWith("NEED_SUPPORT") || message.length > 600) {
            lit.add(1)
            onProgress(1, "Assistant 2 is gathering support material", null)
            val help = askText(NovaPrompts.P2, "$convo\n\nAssistant 1 says: $draft")
            onProgress(0, "Assistant 1 is refining with support", null)
            draft = askText(
                NovaPrompts.P1,
                "$convo\n\nHelper material:\n$help\n\nNow write the final answer."
            ) { partial ->
                onProgress(0, "Assistant 1 is writing", partial)
            }
            trace.add("A2:support")
        }

        lit.add(2)
        var issues = emptyList<String>()
        var fixed = false
        for (round in 0 until MAX_FIX_ROUNDS) {
            onProgress(2, "Assistant 3 is checking accuracy", draft)
            val verdict = askVerdict(NovaPrompts.P3, "Question:\n$convo\n\nAnswer:\n$draft")
            issues = verdict.issues
            trace.add(if (issues.isEmpty()) "A3:ok" else "A3:issues")
            if (issues.isEmpty()) break

            fixed = true
            onProgress(0, "Assistant 1 is fixing issues", null)
            draft = askText(
                NovaPrompts.P1,
                "$convo\n\nYour earlier answer:\n$draft\n\nFix these problems:\n- ${issues.joinToString("\n- ")}"
            ) { partial ->
                onProgress(0, "Assistant 1 is fixing issues", partial)
            }
            trace.add("A1:fix")
        }

        lit.add(3)
        lit.add(4)
        return DepartmentJobResult(
            answer = draft,
            trace = trace,
            litStations = lit,
            fixStationIndex = if (fixed) 2 else -1,
            issues = issues
        )
    }

    suspend fun runImagePipeline(
        requestText: String,
        originalBitmap: Bitmap?,
        onProgress: (stationIdx: Int, label: String) -> Unit
    ): DepartmentJobResult {
        client.requireApiKey()
        val trace = mutableListOf<String>()
        val lit = mutableSetOf(0)

        onProgress(0, "Assistant 1 is crafting your image instruction")
        val modeDesc = if (originalBitmap != null) "enhance or edit the attached image" else "create a new image"
        val instruction = askText(
            NovaPrompts.I1,
            "User request: $requestText\nMode: $modeDesc"
        )
        trace.add("I1:prompt")

        var currentBitmap: Bitmap? = null
        var issues = emptyList<String>()
        var fixed = false

        for (round in 0..MAX_FIX_ROUNDS) {
            val promptWithFixes = if (issues.isEmpty()) {
                instruction
            } else {
                "$instruction\n\nFix these problems from the last attempt:\n- ${issues.joinToString("\n- ")}"
            }

            onProgress(0, if (round == 0) "Assistant 1 is generating the image" else "Assistant 1 is refining the image")
            val imageParts = buildList {
                if (originalBitmap != null) {
                    add(GeminiDirectClient.bitmapToInlinePart(originalBitmap))
                }
                add(GeminiPart.Text(promptWithFixes))
            }
            currentBitmap = client.generateImageWithFallback(
                models = IMAGE_MODELS,
                parts = imageParts,
                timeoutMs = IMAGE_TIMEOUT_MS
            )

            val inspectList = listOfNotNull(originalBitmap, currentBitmap)
            val ctx = "User request: $requestText"

            lit.add(1)
            onProgress(1, "Assistant 2 is checking realism and quality")
            val v2 = askVerdict(NovaPrompts.I2, ctx, inspectList)

            lit.add(2)
            onProgress(2, "Assistant 3 is checking identity and details")
            val v3 = askVerdict(NovaPrompts.I3, ctx, inspectList)

            issues = v2.issues + v3.issues
            if (issues.isEmpty()) {
                trace.add("I2_I3:ok")
                break
            } else {
                trace.add("I2_I3:issues")
                if (round < MAX_FIX_ROUNDS) {
                    fixed = true
                }
            }
        }

        val finalBitmap = currentBitmap ?: throw IllegalStateException("Image generation produced no output.")
        val summary = if (issues.isEmpty()) {
            "Your image is ready."
        } else {
            "Your image is ready, though the checkers noted: ${issues.joinToString("; ")}"
        }
        return DepartmentJobResult(
            answer = summary,
            trace = trace,
            litStations = lit,
            fixStationIndex = if (fixed) 2 else -1,
            issues = issues,
            bitmap = finalBitmap
        )
    }

    suspend fun runVideoPipeline(
        requestText: String,
        onProgress: (stationIdx: Int, label: String) -> Unit
    ): DepartmentJobResult {
        client.requireApiKey()
        val trace = mutableListOf<String>()
        val lit = mutableSetOf<Int>()

        lit.add(0)
        onProgress(0, "Assistant 1 is understanding your video")
        val brief = askText(NovaPrompts.V1, requestText)
        trace.add("V1:brief")

        lit.add(1)
        onProgress(1, "Assistant 2 is designing the environment")
        val env = askText(NovaPrompts.V2, "Request: $requestText\n\nBrief:\n$brief")
        trace.add("V2:env")

        lit.add(2)
        onProgress(2, "Assistant 3 is designing objects and props")
        val objs = askText(NovaPrompts.V3, "Request: $requestText\n\nBrief:\n$brief\n\nEnvironment:\n$env")
        trace.add("V3:objects")

        lit.add(3)
        onProgress(3, "Assistant 4 is designing the characters")
        val chars = askText(
            NovaPrompts.V4,
            "Request: $requestText\n\nBrief:\n$brief\n\nEnvironment:\n$env\n\nObjects:\n$objs"
        )
        trace.add("V4:characters")

        lit.add(4)
        onProgress(4, "Assistant 5 is creating the storyboard")
        val plan = askVideoPlan(
            "Request: $requestText\n\nBrief:\n$brief\n\nEnvironment:\n$env\n\nObjects:\n$objs\n\nCharacters:\n$chars"
        )
        trace.add("V5:storyboard")

        val animCtx = "Original request: $requestText\n\nStoryboard:\n${plan.storyboard}\n\nEnvironment:\n$env\n\nObjects:\n$objs\n\nCharacters:\n$chars"
        val buildResult = buildAndTestHtml(
            context = animCtx,
            coderSystem = NovaPrompts.VF,
            testerSystem = NovaPrompts.VT,
            coderStation = 4,
            testerStation = 4,
            initialCoderLabel = "Assistant 5 is building the playable animated video",
            trace = trace,
            lit = lit,
            onProgress = onProgress
        )

        val extra = "Production Prompt:\n${plan.videoPrompt}\n\nStoryboard:\n${plan.storyboard}"
        val answerText = "${plan.title}\n\n${plan.storyboard}\n\nTap \"Play the video\" below to watch the animated film."
        return DepartmentJobResult(
            answer = answerText,
            trace = trace,
            litStations = lit,
            fixStationIndex = if (buildResult.fixed) 4 else -1,
            issues = buildResult.issues,
            artifactTitle = plan.title,
            artifactHtml = buildResult.code,
            artifactExtra = extra
        )
    }

    suspend fun runAppPipeline(
        requestText: String,
        onProgress: (stationIdx: Int, label: String) -> Unit
    ): DepartmentJobResult {
        client.requireApiKey()
        val trace = mutableListOf<String>()
        val lit = mutableSetOf<Int>()

        lit.add(0)
        onProgress(0, "Assistant 1 is understanding your app")
        val reqs = askText(NovaPrompts.A1, requestText)
        trace.add("A1:reqs")

        lit.add(1)
        onProgress(1, "Assistant 2 is designing the interface")
        val ui = askText(NovaPrompts.A2, "Request: $requestText\n\nRequirements:\n$reqs")
        trace.add("A2:ui")

        lit.add(2)
        onProgress(2, "Assistant 3 is designing the logo and components")
        val art = askText(NovaPrompts.A3, "Request: $requestText\n\nRequirements:\n$reqs\n\nUI design:\n$ui")
        val logoSvg = extractSvg(art)
        trace.add("A3:art")

        val ctx = "Request: $requestText\n\nRequirements:\n$reqs\n\nUI design:\n$ui\n\nLogo and chat design:\n$art\n\nLogo SVG to embed:\n${logoSvg.ifEmpty { "(none)" }}"
        val buildResult = buildAndTestHtml(
            context = ctx,
            coderSystem = NovaPrompts.A4,
            testerSystem = NovaPrompts.A5,
            coderStation = 3,
            testerStation = 4,
            initialCoderLabel = "Assistant 4 is writing the app code",
            trace = trace,
            lit = lit,
            onProgress = onProgress
        )

        val title = extractHtmlTitle(buildResult.code) ?: requestText.take(48)
        val answer = if (buildResult.issues.isEmpty()) {
            "Your app \"$title\" is ready. Tap \"Open the app\" to launch it."
        } else {
            "Your app \"$title\" is ready, though the tester flagged some issues. Tap \"Open the app\" to try it."
        }
        return DepartmentJobResult(
            answer = answer,
            trace = trace,
            litStations = lit,
            fixStationIndex = if (buildResult.fixed) 4 else -1,
            issues = buildResult.issues,
            artifactTitle = title,
            artifactHtml = buildResult.code,
            artifactExtra = logoSvg.ifEmpty { null }
        )
    }

    suspend fun runGamePipeline(
        requestText: String,
        onProgress: (stationIdx: Int, label: String) -> Unit
    ): DepartmentJobResult {
        client.requireApiKey()
        val trace = mutableListOf<String>()
        val lit = mutableSetOf<Int>()

        lit.add(0)
        onProgress(0, "Assistant 1 is designing the game rules")
        val feats = askText(NovaPrompts.G1, requestText)
        trace.add("G1:rules")

        lit.add(1)
        onProgress(1, "Assistant 2 is designing the game screens")
        val ui = askText(NovaPrompts.G2, "Request: $requestText\n\nGame brief:\n$feats")
        trace.add("G2:ui")

        lit.add(2)
        onProgress(2, "Assistant 3 is designing touch and keyboard controls")
        val ctl = askText(NovaPrompts.G3, "Request: $requestText\n\nGame brief:\n$feats\n\nUI:\n$ui")
        trace.add("G3:controls")

        lit.add(3)
        onProgress(3, "Assistant 4 is designing the characters")
        val chars = askText(NovaPrompts.G4, "Request: $requestText\n\nGame brief:\n$feats\n\nUI:\n$ui")
        trace.add("G4:characters")

        val ctx = "Request: $requestText\n\nGame brief:\n$feats\n\nUI design:\n$ui\n\nControls:\n$ctl\n\nCharacters:\n$chars"
        val buildResult = buildAndTestHtml(
            context = ctx,
            coderSystem = NovaPrompts.GB,
            testerSystem = NovaPrompts.G5,
            coderStation = 2,
            testerStation = 4,
            initialCoderLabel = "Assistant 3 is coding the playable game",
            trace = trace,
            lit = lit,
            onProgress = onProgress
        )

        val title = extractHtmlTitle(buildResult.code) ?: requestText.take(48)
        val answer = if (buildResult.issues.isEmpty()) {
            "Your game \"$title\" is ready. Tap \"Play the game\" to start playing."
        } else {
            "Your game \"$title\" is ready, though the tester noted a few items. Tap \"Play the game\" to try it."
        }
        return DepartmentJobResult(
            answer = answer,
            trace = trace,
            litStations = lit,
            fixStationIndex = if (buildResult.fixed) 4 else -1,
            issues = buildResult.issues,
            artifactTitle = title,
            artifactHtml = buildResult.code
        )
    }

    suspend fun transcribeAudio(wavBytes: ByteArray): String {
        client.requireApiKey()
        val parts = listOf(
            GeminiDirectClient.wavToInlinePart(wavBytes),
            GeminiPart.Text("Transcribe this audio.")
        )
        val transcript = askText(NovaPrompts.TRANSCRIBE, parts, maxTokens = 1024)
        return if (transcript.startsWith("NO_SPEECH", ignoreCase = true)) "" else transcript.trim()
    }

    suspend fun runVoiceAnswer(
        message: String,
        history: List<Pair<String, String>>
    ): String {
        client.requireApiKey()
        val convo = buildString {
            history.takeLast(4).forEach { (u, a) ->
                append("User: ").append(u).append('\n')
                append("NOVA: ").append(a).append('\n')
            }
            append("User: ").append(message)
        }
        return askText(NovaPrompts.VOICE, convo, maxTokens = 1024)
    }

    private data class HtmlBuildResult(
        val code: String,
        val issues: List<String>,
        val fixed: Boolean
    )

    private suspend fun buildAndTestHtml(
        context: String,
        coderSystem: String,
        testerSystem: String,
        coderStation: Int,
        testerStation: Int,
        initialCoderLabel: String,
        trace: MutableList<String>,
        lit: MutableSet<Int>,
        onProgress: (stationIdx: Int, label: String) -> Unit
    ): HtmlBuildResult {
        lit.add(coderStation)
        onProgress(coderStation, initialCoderLabel)
        var code = extractHtml(askText(coderSystem, context, maxTokens = 8192))
        trace.add("build:init")

        var issues = emptyList<String>()
        var fixed = false
        for (round in 0..MAX_FIX_ROUNDS) {
            lit.add(testerStation)
            onProgress(testerStation, "Testing assistant is checking code quality")
            val staticProblems = htmlProblems(code)
            val verdict = askVerdict(
                testerSystem,
                "Request and design:\n${context.take(6000)}\n\nCode:\n$code"
            )
            issues = staticProblems + verdict.issues
            if (issues.isEmpty()) {
                trace.add("test:ok")
                break
            }
            trace.add("test:issues")
            if (round < MAX_FIX_ROUNDS) {
                fixed = true
                onProgress(coderStation, "Fixing issues found by tester")
                code = extractHtml(
                    askText(
                        coderSystem,
                        "$context\n\nYour previous code:\n$code\n\nFix these problems and return the COMPLETE self-contained HTML file:\n- ${issues.joinToString("\n- ")}",
                        maxTokens = 8192
                    )
                )
                trace.add("build:fix")
            }
        }
        return HtmlBuildResult(code = code, issues = issues, fixed = fixed)
    }

    private fun htmlProblems(code: String): List<String> {
        val low = code.lowercase()
        val problems = mutableListOf<String>()
        if (!low.contains("<html") || !low.contains("</html>")) {
            problems.add("file is missing <html> ... </html>")
        }
        val scriptOpens = Regex("<script", RegexOption.IGNORE_CASE).findAll(low).count()
        val scriptCloses = Regex("</script>", RegexOption.IGNORE_CASE).findAll(low).count()
        if (scriptOpens != scriptCloses) {
            problems.add("unbalanced <script> tags")
        }
        if (Regex("<(script|link|img)[^>]+(src|href)=[\"']https?://", RegexOption.IGNORE_CASE).containsMatchIn(low)) {
            problems.add("uses an external URL; everything must be self-contained inside one HTML file")
        }
        if (code.length < 400) {
            problems.add("code is too short to be a complete app")
        }
        return problems
    }

    private fun extractHtml(raw: String): String {
        val fenced = Regex("```(?:html)?\\s*\\n([\\s\\S]*?)```", RegexOption.IGNORE_CASE).find(raw)
        if (fenced != null) return fenced.groupValues[1].trim()
        val htmlStart = raw.indexOf("<!DOCTYPE", ignoreCase = true).takeIf { it >= 0 }
            ?: raw.indexOf("<html", ignoreCase = true)
        val htmlEnd = raw.lastIndexOf("</html>", ignoreCase = true)
        if (htmlStart >= 0 && htmlEnd > htmlStart) {
            return raw.substring(htmlStart, htmlEnd + 7).trim()
        }
        return raw.trim()
    }

    private fun extractSvg(raw: String): String {
        val match = Regex("<svg[\\s\\S]*?</svg>", RegexOption.IGNORE_CASE).find(raw)
        return match?.value?.trim().orEmpty()
    }

    private fun extractHtmlTitle(html: String): String? {
        val match = Regex("<title>([\\s\\S]*?)</title>", RegexOption.IGNORE_CASE).find(html)
        return match?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.take(80)
    }
}
