package com.adshield.app.youtube

/**
 * CSS and JavaScript injected into the built-in YouTube tab.
 *
 * The script is deliberately conservative: it only hides promoted shelves and
 * overlay ads, clicks genuine skip buttons and fast-forwards the ad video while
 * YouTube reports an ad is showing. It never touches the main video element when
 * no ad is active, so normal playback is unaffected.
 */
object YouTubeWebScripts {

    const val HIDE_ADS_CSS = """
ytm-promoted-sparkles-web-renderer,
ytm-companion-ad-renderer,
ytm-promoted-video-renderer,
ytd-promoted-sparkles-web-renderer,
ytd-companion-slot-renderer,
.ytp-ad-overlay-container,
.ytp-ad-image-overlay,
.ytp-ad-text-overlay,
#player-ads,
#masthead-ad,
#companion-ad { display: none !important; }
"""

    /** Hides ad shelves/overlays through an idempotent stylesheet injection. */
    val CSS_INJECTION_JS: String = """
(function() {
  if (document.getElementById('adshield-style')) return;
  var style = document.createElement('style');
  style.id = 'adshield-style';
  style.textContent = ${HIDE_ADS_CSS.asJavaScriptString()};
  (document.head || document.documentElement).appendChild(style);
})();
""".trimIndent()

    /**
     * MutationObserver that re-runs after DOM changes, throttled to 250ms so a
     * busy player cannot spin the main thread.
     */
    val OBSERVER_JS = """
(function() {
  if (window.__adshieldObserver) return;
  window.__adshieldObserver = true;
  var SKIP_LABELS = ['skip', 'skip ad', 'skip ads'];
  var AD_SELECTORS = 'ytm-promoted-sparkles-web-renderer, ytm-companion-ad-renderer, ytm-promoted-video-renderer, .ytp-ad-overlay-container, #player-ads';
  function findSkipButton() {
    var nodes = document.querySelectorAll('button, .ytp-ad-skip-button, .ytp-skip-ad-button, .ytm-ad-skip-button, [class*="skip-button"]');
    for (var i = 0; i < nodes.length; i++) {
      var label = (nodes[i].textContent || '').trim().toLowerCase();
      if (SKIP_LABELS.indexOf(label) >= 0) return nodes[i];
    }
    return null;
  }
  function fastForwardAd() {
    if (!document.querySelector('.ad-showing, .ad-interrupting')) return;
    var video = document.querySelector('video');
    if (video && isFinite(video.duration) && video.duration > 0) {
      video.muted = true;
      if (video.currentTime < video.duration - 0.5) video.currentTime = video.duration;
    }
  }
  function clean() {
    var ads = document.querySelectorAll(AD_SELECTORS);
    for (var i = 0; i < ads.length; i++) ads[i].style.display = 'none';
    var skip = findSkipButton();
    if (skip) skip.click();
    fastForwardAd();
  }
  var pending = false;
  var observer = new MutationObserver(function() {
    if (pending) return;
    pending = true;
    setTimeout(function() { pending = false; clean(); }, 250);
  });
  observer.observe(document.documentElement, { childList: true, subtree: true });
  clean();
})();
""".trimIndent()
}

/** Escapes [this] as a single-quoted JavaScript string literal. */
internal fun String.asJavaScriptString(): String {
    val escaped = buildString(length + 8) {
        for (character in this@asJavaScriptString) {
            when (character) {
                '\\' -> append("\\\\")
                '\'' -> append("\\'")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(character)
            }
        }
    }
    return "'$escaped'"
}
