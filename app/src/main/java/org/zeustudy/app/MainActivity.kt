package org.zeustudy.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import org.zeustudy.app.ui.Body
import org.zeustudy.app.ui.H2
import org.zeustudy.app.ui.LearnScreen
import org.zeustudy.app.ui.LessonScreen
import org.zeustudy.app.ui.LocalZeu
import org.zeustudy.app.ui.MeScreen
import org.zeustudy.app.ui.MessagesScreen
import org.zeustudy.app.ui.MilestonesScreen
import org.zeustudy.app.ui.PrivacyAboutScreen
import org.zeustudy.app.ui.MockIntro
import org.zeustudy.app.ui.MockRun
import org.zeustudy.app.ui.NavBar
import org.zeustudy.app.ui.Onboarding
import org.zeustudy.app.ui.PackScreen
import org.zeustudy.app.ui.PkgLessonScreen
import org.zeustudy.app.ui.WatchScreen
import org.zeustudy.app.ui.ProgressScreen
import org.zeustudy.app.ui.SessionScreen
import org.zeustudy.app.ui.SubjectScreen
import org.zeustudy.app.ui.TodayScreen
import org.zeustudy.app.ui.ZeuTheme
import org.zeustudy.app.ui.ConfettiBurst
import org.zeustudy.app.ui.LocalReduceMotion
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import org.zeustudy.app.ui.startSession
import org.zeustudy.app.ui.tr

class MainActivity : ComponentActivity() {
    private val model get() = (application as App).model

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { !model.ready && model.failure == null }
        enableEdgeToEdge(SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        model.start()
        handleIntent(intent)
        setContent {
            ZeuTheme(model.theme, model.hindi) {
                Box(Modifier.fillMaxSize().background(LocalZeu.current.bg)
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent(); model.touch() } } }) {
                    Root(model)
                    ConfettiBurst(model.celebrations)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handleIntent(intent) }

    private fun handleIntent(intent: Intent?) {
        val link = intent?.getStringExtra("link") ?: return
        intent.getStringExtra("message")?.let { model.store.markSeen(it) }
        model.pendingRoute = when (link) { "review" -> "recall/path"; "learn", "progress", "mock" -> link; else -> "today" }
    }

    override fun onResume() {
        super.onResume()
        model.foreground = true
        model.onResumed()
        val last = model.store.meta("sync")?.toLongOrNull() ?: 0
        if (model.ready && model.signedIn && System.currentTimeMillis() - last > 5 * 60_000) model.syncNow()
    }

    override fun onPause() { model.foreground = false; super.onPause() }
}

private val TABS = setOf("today", "learn", "progress", "me")

@Composable
private fun Root(model: AppModel) {
    val z = LocalZeu.current
    if (!model.ready) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), contentAlignment = Alignment.Center) {
            model.failure?.let { Column { H2(tr("सामग्री नहीं खुली", "Content could not open")); Body(it) } }
        }
        return
    }
    val profile = model.profile
    if (!model.signedIn || profile == null || !profile.complete || model.learning == null) {
        Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) { Onboarding(model) }
        return
    }
    val stack = rememberSaveable(saver = listSaver(save = { it.toList() }, restore = { mutableStateListOf(*it.toTypedArray()) })) {
        mutableStateListOf("today")
    }
    fun go(route: String) {
        val r = if (route == "review") "recall/path" else route
        model.markSeenForRoute(r)  // opening a lesson clears its NEW badge
        if (r in TABS) { stack.clear(); stack.add(r) } else stack.add(r)
    }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) else if (stack.last() != "today") { stack.clear(); stack.add("today") } }
    LaunchedEffect(model.pendingRoute) { model.pendingRoute?.let { go(it); model.pendingRoute = null } }
    val route = stack.last()
    val parts = route.split('/')
    BackHandler(enabled = stack.size > 1 || route != "today") { back() }

    // Routes that only create a session and then replace themselves.
    if (parts[0] == "recall") {
        LaunchedEffect(route) {
            val id = startSession(model, "recall", parts.getOrElse(1) { "path" }, limit = parts.getOrNull(2)?.toIntOrNull() ?: 8)
            stack.removeAt(stack.lastIndex)
            if (id != null) stack.add("session/$id")
        }
        return
    }
    val tab = route in TABS
    val reduce = LocalReduceMotion.current
    // Forward pushes zoom in, Back zooms out, tabs cross-fade: the motion tells students where they are.
    val prevDepth = remember { mutableIntStateOf(stack.size) }
    val forward = stack.size >= prevDepth.intValue
    SideEffect { prevDepth.intValue = stack.size }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        AnimatedContent(route, Modifier.weight(1f), transitionSpec = {
            when {
                reduce -> EnterTransition.None togetherWith ExitTransition.None
                initialState in TABS && targetState in TABS -> fadeIn(tween(200)) togetherWith fadeOut(tween(120))
                forward -> (fadeIn(tween(220)) + scaleIn(tween(280), initialScale = 0.94f)) togetherWith
                    (fadeOut(tween(160)) + scaleOut(tween(280), targetScale = 1.03f))
                else -> (fadeIn(tween(220)) + scaleIn(tween(280), initialScale = 1.04f)) togetherWith
                    (fadeOut(tween(160)) + scaleOut(tween(280), targetScale = 0.96f))
            }
        }, label = "route") { shown ->
            val parts = shown.split('/')
            when (parts[0]) {
                "today" -> TodayScreen(model, ::go)
                "learn" -> LearnScreen(model, ::go)
                "progress" -> ProgressScreen(model, ::go)
                "me" -> MeScreen(model, ::go)
                "subject" -> SubjectScreen(model, parts[1], ::back, ::go)
                "lesson" -> LessonScreen(model, parts[1], parts.getOrElse(2) { "own" }, ::back) { r -> stack.removeAt(stack.lastIndex); go(r) }
                "session" -> SessionScreen(model, parts[1], ::back)
                "pack" -> PackScreen(model, parts[1], ::back, ::go)
                "pkg" -> PkgLessonScreen(model, parts.drop(1).joinToString("/"), ::back)
                "watch" -> WatchScreen(model, ::back, ::go)
                "mock" -> MockIntro(model, ::back) { r -> stack.removeAt(stack.lastIndex); go(r) }
                "mockrun" -> MockRun(model, parts[1], ::back)
                "messages" -> MessagesScreen(model, ::back, ::go)
                "milestones" -> MilestonesScreen(model, ::back)
                "privacy" -> PrivacyAboutScreen(model, ::back)
                else -> Text(shown)
            }
        }
        if (tab) {
            val learnNew = remember(model.newFlags, model.learning, model.packages) {
                org.zeustudy.app.domain.NewContent.visible(model.newFlags, model.contentItems()).isNotEmpty()
            }
            Box(Modifier.navigationBarsPadding()) { NavBar(route, if (learnNew) setOf("learn") else emptySet()) { go(it) } }
        }
    }
}
