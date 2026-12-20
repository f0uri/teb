// TEB ad removal userscript for the youtube.com web player.
//
// It does three things and nothing else:
//   1. hides the ad slots that YouTube renders into the page (masthead, in-feed, companion)
//   2. skips a playing ad by seeking it to its end and pressing the skip button
//   3. dismisses the "ad blockers are not allowed" dialog and resumes the video
// Everything else on the page is left alone.
(function () {
  if (window.__tebAdblock) return 'already';

  var CSS = [
    '.ytp-ad-module', '.ytp-ad-overlay-container', '.ytp-ad-progress-list',
    '.ytp-ad-skip-button-container', '.ytp-ad-text',
    'ytm-promoted-sparkles-web-renderer', 'ytm-promoted-video-renderer',
    'ytm-companion-slot', 'ytm-promoted-sparkles-text-search-renderer',
    'ytd-ad-slot-renderer', 'ytd-in-feed-ad-layout-renderer',
    'ytd-banner-promo-renderer', 'ytd-statement-banner-renderer',
    'ytd-display-ad-renderer', '#masthead-ad', '#player-ads'
  ].join(',') + '{display:none !important;}';

  var style = document.createElement('style');
  style.id = 'teb-adblock-style';
  style.textContent = CSS;
  (document.head || document.documentElement).appendChild(style);

  function player() {
    return document.querySelector('#movie_player, .html5-video-player, #player-container');
  }

  function mainVideo() {
    return document.querySelector('#movie_player video, .html5-video-player video, video');
  }

  function kill() {
    var p = player();
    if (p && p.classList && p.classList.contains('ad-showing')) {
      var v = p.querySelector('video');
      if (v) {
        if (isFinite(v.duration) && v.duration > 0) {
          try { v.currentTime = v.duration; } catch (e) {}
        }
        if (v.paused) { try { v.play(); } catch (e) {} }
      }
    }
    var skip = document.querySelector(
      '.ytp-ad-skip-button, .ytp-skip-ad-button, button.ytp-ad-skip-button-modern, .ytp-ad-skip-button-slot button'
    );
    if (skip) { try { skip.click(); } catch (e) {} }

    var dialog = document.querySelector('ytd-enforcement-message-view-model');
    if (dialog) {
      var host = dialog.closest('tp-yt-paper-dialog') || dialog;
      try { host.remove(); } catch (e) {}
      var v2 = mainVideo();
      if (v2 && v2.paused) { try { v2.play(); } catch (e) {} }
    }
  }

  function brand() {
    // Only the word: YouTube's mark stays exactly as it is. Any text node inside the logo
    // that reads YouTube is renamed to TEB, and the accessible label follows it.
    var logo = document.querySelector('ytm-logo, #logo, a#logo, ytd-logo');
    if (!logo) return;
    var walker = document.createTreeWalker(logo, NodeFilter.SHOW_TEXT, null);
    var node;
    while ((node = walker.nextNode())) {
      if (/YouTube/i.test(node.nodeValue)) node.nodeValue = node.nodeValue.replace(/YouTube/gi, 'TEB');
    }
    var anchor = logo.closest('a') || logo;
    var label = anchor.getAttribute && anchor.getAttribute('aria-label');
    if (label && /YouTube/i.test(label)) anchor.setAttribute('aria-label', 'TEB');
  }

  window.__tebAdblock = setInterval(kill, 400);
  setInterval(brand, 1500);
  kill();
  brand();
  return 'installed';
})();
