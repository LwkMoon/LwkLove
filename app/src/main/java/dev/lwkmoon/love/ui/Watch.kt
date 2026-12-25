package dev.lwkmoon.love.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.lwkmoon.love.core.*
import dev.lwkmoon.love.net.Link
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlin.math.abs

object YouTube {
    /** The video id from any kind of YouTube link. */
    fun id(text: String): String? =
        Regex("(?:youtu\\.be/|youtube(?:-nocookie)?\\.com/(?:watch\\?(?:[^\\s#]*&)?v=|shorts/|live/|embed/)|music\\.youtube\\.com/watch\\?(?:[^\\s#]*&)?v=)([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])").find(text)?.groupValues?.get(1)

    fun page(id: String) = """<!doctype html><meta name="viewport" content="width=device-width"><meta name="referrer" content="strict-origin-when-cross-origin">
<style>html,body,#p{margin:0;width:100%;height:100%;background:#000;border:0}</style><div id="p"></div><script>
var p,ready=false,quiet=0;function onYouTubeIframeAPIReady(){p=new YT.Player('p',{videoId:'$id',width:'100%',height:'100%',playerVars:{playsinline:1,rel:0,origin:'https://dev.lwkmoon.love'},
events:{onReady:function(){ready=true;App.ready()},onError:function(e){App.error(e.data)},onStateChange:function(e){if(Date.now()<quiet)return;if(e.data==1||e.data==2)App.state(e.data==1,Math.round(p.getCurrentTime()*1000))}}})}
function follow(play,ms){if(!ready)return;quiet=Date.now()+1200;if(Math.abs(p.getCurrentTime()*1000-ms)>1500)p.seekTo(ms/1000,true);if(play)p.playVideo();else p.pauseVideo()}
function tell(){if(ready)App.state(p.getPlayerState()==1,Math.round(p.getCurrentTime()*1000))}
</script><script src="https://www.youtube.com/iframe_api"></script>"""
}

@SuppressLint("SetJavaScriptEnabled")
@Composable fun WatchScreen(s: LoveState, link: Link, lead: Boolean, live: Flow<Live>, shared: String?, say: (Live) -> Unit, post: (Event) -> Unit, onBack: () -> Unit) = Page("Watch together", onBack) {
    val name = s.partner?.name.orEmpty(); val video = s.watch?.value
    var text by remember { mutableStateOf(shared.orEmpty()) }; var problem by remember { mutableStateOf<String?>(null) }
    var web by remember { mutableStateOf<WebView?>(null) }; var ready by remember { mutableStateOf(false) }
    if (video != null) {
        key(video) {
            DisposableEffect(Unit) { ready = false; problem = null; onDispose { web?.destroy(); web = null } }
            AndroidView({ c -> WebView(c).apply {
                // Without this the page has no height, and the video is there but invisible
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                settings.javaScriptEnabled = true; settings.mediaPlaybackRequiresUserGesture = false; webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                        if (!r.isForMainFrame) return false
                        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, r.url)) }; return true
                    }
                }
                addJavascriptInterface(object {
                    @JavascriptInterface fun ready() { ready = true; say(Where("watch-ready")) }
                    @JavascriptInterface fun state(playing: Boolean, ms: Int) = say(Play(video, playing, ms.toLong()))
                    @JavascriptInterface fun error(code: Int) { problem = if (code == 101 || code == 150) "The owner doesn't allow this video outside YouTube. Try another one." else "This video didn't load. Try another one." }
                }, "App")
                loadDataWithBaseURL("https://dev.lwkmoon.love", YouTube.page(video), "text/html", "utf-8", null); web = this
            } }, Modifier.fillMaxWidth().aspectRatio(16f / 9f).card(20.dp, androidx.compose.ui.graphics.Color.Black))
            LaunchedEffect(Unit) { live.collect { m ->
                if (m is Play && m.video == video) web?.evaluateJavascript("follow(${m.playing},${m.ms})", null)
                // They just opened the player, so tell them where we are
                if (m is Where && m.screen == "watch-ready" && ready) web?.evaluateJavascript("tell()", null)
            } }
            // One phone keeps the time and the other follows
            LaunchedEffect(lead, link.here) { while (lead && link.here) { delay(5000); if (ready) web?.evaluateJavascript("if(p.getPlayerState()==1)tell()", null) } }
        }
        Words(problem ?: if (link.here) "$name is here. Play, pause and skip work for both of you." else "$name isn't here yet. They'll join where you are.", Type.body, Modifier.padding(vertical = 14.dp), color = if (problem != null) Hue.gold else Hue.soft)
    } else Words("Pick a video or a song. You both see the same second of it.", Type.body, Modifier.padding(bottom = 16.dp))
    Field(text, "Paste a YouTube link", max = 400) { text = it }
    val id = YouTube.id(text)
    if (text.length > 8 && id == null) Words("That isn't a YouTube video link.", Type.small, Modifier.padding(top = 8.dp), color = Hue.gold)
    Spacer(Modifier.height(14.dp))
    BigButton(if (video == null) "Watch with $name" else "Change the video", enabled = id != null && id != video) { post(Watch(id!!)); text = "" }
}
