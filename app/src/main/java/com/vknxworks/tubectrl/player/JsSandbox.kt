package com.vknxworks.tubectrl.player

import android.content.Context
import androidx.javascriptengine.IsolateStartupParameters
import androidx.javascriptengine.JavaScriptSandbox
import com.vknxworks.tubectrl.data.yt.JsRunner
import com.vknxworks.tubectrl.data.yt.YtException
import java.util.concurrent.TimeUnit

/**
 * Where YouTube's player code runs for "Fetch videos with my account": Android's JavaScript sandbox, a bare engine
 * in an isolated process of the system WebView. It has no network, no files, no page and no cookies, and can't reach
 * TubeCtrl or the rest of the phone; what goes in is the script (the solver, the player code and the scrambled
 * values) and what comes out is one text. Memory and time are limited, and the process ends after every run.
 */
class JsSandbox(private val app: Context) : JsRunner {
    override fun run(script: String): String {
        val sandbox = try {
            JavaScriptSandbox.createConnectedInstanceAsync(app).get(CONNECT_S, TimeUnit.SECONDS)
        } catch (e: Exception) {
            throw YtException("The JavaScript sandbox didn't start")
        }
        try {
            // Scripts and answers of several megabytes need this; so does a memory limit.
            if (!sandbox.isFeatureSupported(JavaScriptSandbox.JS_FEATURE_EVALUATE_WITHOUT_TRANSACTION_LIMIT) ||
                !sandbox.isFeatureSupported(JavaScriptSandbox.JS_FEATURE_ISOLATE_MAX_HEAP_SIZE)
            ) throw YtException("The system WebView is too old for the JavaScript sandbox")
            val params = IsolateStartupParameters().apply {
                maxHeapSizeBytes = MAX_HEAP
                maxEvaluationReturnSizeBytes = MAX_RETURN
            }
            val isolate = sandbox.createIsolate(params)
            try {
                return isolate.evaluateJavaScriptAsync(script).get(RUN_S, TimeUnit.SECONDS)
            } catch (e: java.util.concurrent.TimeoutException) {
                throw YtException("The player code took too long")
            } catch (e: java.util.concurrent.ExecutionException) {
                throw YtException("The player code failed: ${e.cause?.javaClass?.simpleName ?: "error"}")
            } finally {
                runCatching { isolate.close() }
            }
        } finally {
            // Ends the sandbox process (and with it anything still running).
            runCatching { sandbox.close() }
        }
    }

    companion object {
        fun supported(): Boolean = runCatching { JavaScriptSandbox.isSupported() }.getOrDefault(false)

        private const val CONNECT_S = 10L
        private const val RUN_S = 45L
        // Preparing a new player version (once per version) takes about 190 MB; a prepared one under 50 MB.
        private const val MAX_HEAP = 384L * 1024 * 1024
        private const val MAX_RETURN = 24 * 1024 * 1024
    }
}
