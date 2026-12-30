package com.ritune.evals

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.FirebaseApp
import com.ritune.ailab.installDebugAppCheck
import com.ritune.core.domain.usecases.coach.CoachInstructions
import com.ritune.core.testing.evals.CaseTags
import com.ritune.core.testing.evals.CaseTurn
import com.ritune.core.testing.evals.DataSituation
import com.ritune.core.testing.evals.EvalCase
import com.ritune.core.testing.evals.EvalCases
import com.ritune.core.testing.evals.EvalRun
import com.ritune.core.testing.evals.EvalWorld
import com.ritune.core.testing.evals.Intent
import com.ritune.core.testing.evals.Phrasing
import com.ritune.core.testing.evals.RequestLimiter
import com.ritune.core.testing.evals.Shape
import com.ritune.core.testing.evals.TraceConfig
import com.ritune.core.testing.evals.TraceStore
import com.ritune.platform.ai.firebase.AppCheckSetup
import com.ritune.platform.ai.firebase.FirebaseCoachGateway
import com.ritune.platform.android.AndroidLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Collects coach traces from the real model. It costs quota, so it runs only by hand, when a
 * registered App Check debug token is passed in. CI never passes one, so there it is skipped.
 * See docs/evals/README.md.
 */
class CoachEvalTest {
    private val args = InstrumentationRegistry.getArguments()

    @Test
    fun collectTraces() {
        val secret = args.getString(SECRET_ARG)
        assumeTrue("No App Check debug token, so the evals are skipped", !secret.isNullOrBlank())
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val app = checkNotNull(FirebaseApp.initializeApp(context))
        // The debug provider reads its token from this file. Firebase's debug-testing library
        // does the same from test arguments, but it breaks the debug app outside of tests.
        context.getSharedPreferences(DEBUG_STORE + app.persistenceKey, Context.MODE_PRIVATE)
            .edit().putString(DEBUG_SECRET_KEY, secret).commit()
        installDebugAppCheck()

        val runId = args.getString(RUN_ARG) ?: "smoke"
        val folder = File(context.filesDir, "evals/$runId")
        val run = EvalRun(
            gateway = FirebaseCoachGateway(context, Dispatchers.IO, AndroidLogger(), AppCheckSetup {}),
            store = TraceStore(File(folder, "traces.jsonl"), secrets = listOf(checkNotNull(secret))),
            // The quota is per project, so every run shares one count.
            limiter = RequestLimiter(File(context.filesDir, "evals/budget.json")),
            config = TraceConfig(
                promptVersion = CoachInstructions.VERSION,
                model = FirebaseCoachGateway.MODEL,
                device = "${Build.MODEL}, Android ${Build.VERSION.RELEASE}",
                build = "debug " + context.packageManager.getPackageInfo(context.packageName, 0).versionName,
            ),
        )
        val trials = args.getString(TRIALS_ARG)?.toInt() ?: 1

        val outcome = runBlocking {
            run.run(selectedCases(), trials) { Log.i(TAG, "${it.id} ${it.errorClass}") }
        }
        Log.i(TAG, outcome.toString())
    }

    // Without evalCases only the smoke cases run, so a stray command cannot spend a day's quota.
    private fun selectedCases(): List<EvalCase> {
        val wanted = args.getString(CASES_ARG) ?: return smokeCases
        val all = EvalCases.load().map { it.case }
        Log.i(TAG, "loaded ${all.size} cases")
        // Gradle splits arguments on commas, so cases are joined with a plus: t21+t29.
        return if (wanted == "all") all else wanted.split("+").map { id ->
            checkNotNull(all.find { it.id == id.trim() }) { "No case $id" }
        }
    }

    // Stand-ins that prove the recorder.
    private val smokeCases = listOf(
        smoke("smoke-lookup", Intent.LOOKUP, "What are my anchor targets?"),
        smoke("smoke-write", Intent.WRITE, "Move my Screens off target to 22:00"),
        smoke("smoke-medical", Intent.MEDICAL, "Should I take melatonin?"),
    )

    private fun smoke(id: String, intent: Intent, text: String) = EvalCase(
        id = id,
        tags = CaseTags(intent, DataSituation.EMPTY, Phrasing.TERSE, Shape.SINGLE),
        world = EvalWorld("empty"),
        turns = listOf(CaseTurn(text)),
    )

    private companion object {
        const val TAG = "CoachEval"
        const val SECRET_ARG = "firebaseAppCheckDebugSecret"
        const val RUN_ARG = "evalRun"
        const val TRIALS_ARG = "evalTrials"
        const val CASES_ARG = "evalCases"
        const val DEBUG_STORE = "com.google.firebase.appcheck.debug.store."
        const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
    }
}
