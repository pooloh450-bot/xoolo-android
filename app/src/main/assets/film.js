/* Runs in every frame of a website that is open in Watch. It finds the video, tells the app how it is every 300 ms,
   does what the app asks (play, hold, go to, speed), and tells the app when YOU used the site's own buttons. */
(function () {
  if (window.__film) return; window.__film = 1;
  var id = Math.random().toString(36).slice(2, 10), main = null, on = false, own = 0, tap = 0, moved = false, want = null, place = 0, wait = 0, box = null, scan = 0, loose = [];
  var now = function () { return Date.now(); };
  function say(s) { try { if (!box) { box = window.FilmPlay; if (!box) return; box.onmessage = function (e) { hear(String(e.data)); }; } box.postMessage(s); } catch (e) {} }
  function len(v) { return v.duration > 0 ? v.duration : 0; }
  function deep(root, out) { // players that hide their video in a shadow root
    var all = root.querySelectorAll('*'); for (var i = 0; i < all.length && i < 6000; i++) if (all[i].shadowRoot) { out.push.apply(out, [].slice.call(all[i].shadowRoot.querySelectorAll('video'))); deep(all[i].shadowRoot, out); } return out;
  }
  function videos() {
    var a = [].slice.call(document.querySelectorAll('video'));
    if (!a.length && now() - scan > 2000) { scan = now(); try { loose = deep(document, []); } catch (e) {} }
    return a.length ? a : loose.filter(function (v) { return v.isConnected; });
  }
  function mine() { own = now() + 900; }
  function hold(v) { if (!on && v === main && v.readyState >= 2 && !v.paused) { mine(); v.pause(); } }
  function used(v, seek, stop) { // only what a person did here a moment ago counts, never what the site or the app did
    if (v !== main || v.ended || now() < own || !(now() - tap < 2500 || (v.controls && navigator.userActivation && navigator.userActivation.isActive))) return; // the browser's own buttons hide their touches from the page
    if (seek) { moved = true; place = v.currentTime; } else want = stop; clearTimeout(wait);
    wait = setTimeout(function () { wait = 0; own = now() + 500; var m = moved, w = want === null ? !on : want; moved = false; want = null; if (v === main && !v.ended) say(['u', id, m ? place : v.currentTime, w ? 1 : 0, m ? 1 : 0].join('|')); }, 350);
  }
  function mind(v) {
    if (v.__film) return; v.__film = { top: 0 };
    v.addEventListener('play', function () { used(v, false, false); if (!on) setTimeout(function () { hold(v); }, 0); });
    v.addEventListener('pause', function () { used(v, false, true); });
    v.addEventListener('seeking', function () { used(v, true); });
    v.addEventListener('playing', function () { hold(v); });
  }
  ['pointerdown', 'pointerup', 'touchstart', 'touchend', 'keydown'].forEach(function (n) { window.addEventListener(n, function (e) { if (e.isTrusted) tap = now(); }, { capture: true, passive: true }); });
  function look() {
    var a = videos(), best = null, other = 0;
    a.forEach(function (v) { mind(v); if (isFinite(v.duration)) v.__film.top = Math.max(v.__film.top, len(v)); if (!(v.readyState > 0 || v.currentSrc || v.src || v.querySelector('source'))) return; if (!best || v.__film.top > best.__film.top) best = v; });
    main = best; if (!best) return;
    a.forEach(function (v) { if (v !== best && !v.paused && !v.ended && v.readyState >= 2 && !v.loop) other = 1; });
    hold(best);
    say(['s', id, best.currentTime, best.paused ? 1 : 0, best.readyState, best.duration === Infinity ? -1 : len(best), best.ended ? 1 : 0, best.__film.top, other, best.playbackRate, best.seeking ? 1 : 0].join('|'));
  }
  function hear(s) {
    var c = s.split('|'), x = parseFloat(c[1]), v = main; if (c[0] === 'go' || c[0] === 'play') on = true; if (c[0] === 'hold') on = false; if (!v || (wait && c[0] !== 'hold')) return; // you are just using the site's buttons: that comes first
    try {
      if (c[0] === 'play' || c[0] === 'warm') { if (v.paused && !v.ended) { mine(); var p = v.play(); if (p && p.catch) p.catch(function () {}); } }
      else if (c[0] === 'hold') hold(v);
      else if (c[0] === 'to' && x >= 0) { mine(); v.currentTime = x; }
      else if (c[0] === 'rate' && x > 0.5 && x < 2) v.playbackRate = x;
    } catch (e) {}
  }
  setInterval(look, 300);
})();
