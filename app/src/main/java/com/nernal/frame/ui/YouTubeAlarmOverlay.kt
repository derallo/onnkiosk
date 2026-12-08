package com.nernal.frame.ui

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.nernal.frame.data.NernalRepository
import com.nernal.frame.data.YouTubeVideoItem

/**
 * Fullscreen in-app browser player for morning YouTube videos.
 * Loads m.youtube.com/watch directly (avoiding embed-disabled Error 150/153) and blocks
 * intent:// / vnd.youtube:// redirects so playback never switches out of the kiosk app.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeAlarmOverlay(
    video: YouTubeVideoItem?,
    isLoading: Boolean,
    onNextVideo: () -> Unit,
    onClose: () -> Unit,
) {
    val latestOnClose by rememberUpdatedState(onClose)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val webViewRef = remember { arrayOfNulls<WebView>(1) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef[0]?.let { wv ->
                runCatching {
                    wv.stopLoading()
                    wv.loadUrl("about:blank")
                    wv.onPause()
                    wv.removeAllViews()
                    wv.destroy()
                }
            }
            webViewRef[0] = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (video != null) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val root = FrameLayout(ctx).apply {
                        setBackgroundColor(AndroidColor.BLACK)
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                    }
                    val customViewHolder = FrameLayout(ctx).apply {
                        setBackgroundColor(AndroidColor.BLACK)
                        visibility = View.GONE
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                    }
                    var activeCustomView: View? = null
                    var activeCustomCallback: WebChromeClient.CustomViewCallback? = null

                    val webView = WebView(ctx).apply {
                        setBackgroundColor(AndroidColor.BLACK)
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            mediaPlaybackRequiresUserGesture = false
                            loadWithOverviewMode = true
                            useWideViewPort = true
                            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            userAgentString = NernalRepository.YOUTUBE_BROWSER_UA
                        }
                        val wv = this
                        CookieManager.getInstance().apply {
                            setAcceptCookie(true)
                            setAcceptThirdPartyCookies(wv, true)
                        }
                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onVideoEnded() {
                                    mainHandler.post { latestOnClose() }
                                }
                            },
                            "NernalYouTube",
                        )
                        webChromeClient = object : WebChromeClient() {
                            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                if (view == null) return
                                activeCustomView?.let { customViewHolder.removeView(it) }
                                activeCustomView = view
                                activeCustomCallback = callback
                                customViewHolder.addView(
                                    view,
                                    FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    ),
                                )
                                customViewHolder.visibility = View.VISIBLE
                            }

                            override fun onHideCustomView() {
                                activeCustomView?.let { customViewHolder.removeView(it) }
                                activeCustomView = null
                                activeCustomCallback?.onCustomViewHidden()
                                activeCustomCallback = null
                                customViewHolder.visibility = View.GONE
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val scheme = request?.url?.scheme?.lowercase().orEmpty()
                                // Keep http/https inside WebView; block intent:// / vnd.youtube:// app-switching.
                                return scheme != "http" && scheme != "https"
                            }

                            override fun onPageCommitVisible(view: WebView?, url: String?) {
                                super.onPageCommitVisible(view, url)
                                view?.evaluateJavascript(YOUTUBE_AUTOPLAY_FULLSCREEN_JS, null)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                view?.evaluateJavascript(YOUTUBE_AUTOPLAY_FULLSCREEN_JS, null)
                            }
                        }
                        tag = video.videoId
                        loadUrl(video.watchUrl)
                    }
                    webViewRef[0] = webView
                    root.addView(webView)
                    root.addView(customViewHolder)
                    root
                },
                update = {
                    val wv = webViewRef[0]
                    if (wv != null && wv.tag != video.videoId) {
                        wv.tag = video.videoId
                        wv.loadUrl(video.watchUrl)
                    }
                },
            )
        }

        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (video == null) 1f else 0.65f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CircularProgressIndicator(
                        color = NernalColors.Gold,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(44.dp),
                    )
                    Text(
                        text = "Picking a morning video…",
                        color = NernalColors.Ink,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // Compact translucent overlay bar for skipping or exiting without touching YouTube chrome.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (video != null) {
                Surface(
                    color = Color.Black.copy(alpha = 0.58f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.widthIn(max = 520.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        if (video.channelTitle.isNotBlank()) {
                            Text(
                                text = video.channelTitle,
                                color = NernalColors.Gold,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = video.title,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                Box(modifier = Modifier.size(1.dp))
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (video != null) {
                    Surface(
                        onClick = onNextVideo,
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, NernalColors.Gold.copy(alpha = 0.7f)),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Next",
                                color = NernalColors.Gold,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Next random video",
                                tint = NernalColors.Gold,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Surface(
                    onClick = onClose,
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                    modifier = Modifier.height(48.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close video",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Close",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

// ponytail: CSS fullscreen takeover avoids Chromium's user-gesture requirement on requestFullscreen();
// if YouTube restructures mobile DOM containers, update the selectors below.
private const val YOUTUBE_AUTOPLAY_FULLSCREEN_JS = """
(function() {
  try {
    function ensureFullscreenStyle() {
      var style = document.getElementById('nernal-yt-fs');
      if (!style) {
        style = document.createElement('style');
        style.id = 'nernal-yt-fs';
        (document.head || document.documentElement).appendChild(style);
      }
      style.textContent =
        'html, body, ytm-app { background: #000 !important; overflow: hidden !important; margin: 0 !important; padding: 0 !important; width: 100vw !important; height: 100vh !important; transform: none !important; contain: none !important; }' +
        '#player-container-id, #player, .player-container, ytm-player, .html5-video-player, .html5-video-container {' +
        '  position: fixed !important; inset: 0 !important; top: 0 !important; left: 0 !important;' +
        '  width: 100vw !important; height: 100vh !important; max-width: 100vw !important; max-height: 100vh !important;' +
        '  z-index: 2147483647 !important; background: #000 !important; margin: 0 !important; padding: 0 !important;' +
        '  transform: none !important; contain: none !important; filter: none !important;' +
        '}' +
        'video.video-stream, video {' +
        '  position: fixed !important; inset: 0 !important; top: 0 !important; left: 0 !important;' +
        '  width: 100vw !important; height: 100vh !important; max-width: 100vw !important; max-height: 100vh !important;' +
        '  object-fit: contain !important; background: #000 !important; transform: none !important;' +
        '}' +
        'ytm-mobile-topbar-renderer, .mobile-topbar-header, .watch-below-the-player, ytm-item-section-renderer,' +
        'ytm-single-column-watch-next-results-renderer, .related-chips-slot-wrapper, ytm-engagement-panel-section-list-renderer, .ytm-autonav-bar {' +
        '  display: none !important;' +
        '}';
    }
    ensureFullscreenStyle();

    function snapVideoFullscreen(video) {
      if (!video) return;
      video.style.setProperty('position', 'fixed', 'important');
      video.style.setProperty('top', '0px', 'important');
      video.style.setProperty('left', '0px', 'important');
      video.style.setProperty('width', '100vw', 'important');
      video.style.setProperty('height', '100vh', 'important');
      video.style.setProperty('object-fit', 'contain', 'important');
      video.style.setProperty('transform', 'none', 'important');
      video.style.setProperty('z-index', '2147483647', 'important');
    }

    var attempts = 0;
    var boundVideo = null;
    var endedSent = false;

    function tick() {
      attempts++;
      ensureFullscreenStyle();
      var video = document.querySelector('video');
      if (video) {
        snapVideoFullscreen(video);
        if (boundVideo !== video) {
          boundVideo = video;
          endedSent = false;
          video.addEventListener('loadedmetadata', function() { ensureFullscreenStyle(); snapVideoFullscreen(video); });
          video.addEventListener('playing', function() { ensureFullscreenStyle(); snapVideoFullscreen(video); });
          video.addEventListener('ended', function() {
            var player = document.querySelector('.html5-video-player');
            var isAd = player && player.classList.contains('ad-showing');
            if (!isAd && !endedSent && video.currentTime > 3) {
              endedSent = true;
              if (window.NernalYouTube && window.NernalYouTube.onVideoEnded) {
                window.NernalYouTube.onVideoEnded();
              }
            }
          });
        }
        try {
          if (video.muted) { video.muted = false; }
          if (video.volume < 0.9) { video.volume = 1.0; }
          if (video.paused) {
            var p = video.play();
            if (p && p.catch) { p.catch(function(){}); }
          }
        } catch (e) {}

        var unmute = document.querySelector('.ytp-unmute, button[aria-label*="Unmute"], button[aria-label*="unmute"]');
        if (unmute && unmute.offsetParent !== null) {
          try { unmute.click(); } catch (e) {}
        }
        var bigPlay = document.querySelector('.ytp-large-play-button, button[aria-label="Play"]');
        if (video.paused && bigPlay && bigPlay.offsetParent !== null) {
          try { bigPlay.click(); } catch (e) {}
        }
      }
      if (attempts < 40) {
        setTimeout(tick, attempts < 15 ? 400 : 1000);
      }
    }
    tick();
  } catch (e) {}
})();
"""
