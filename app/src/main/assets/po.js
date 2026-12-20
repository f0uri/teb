(function () {
  var b64u = function (u8) {
    var s = ''; for (var i = 0; i < u8.length; i++) s += String.fromCharCode(u8[i]);
    return btoa(s).replace(/\+/g, '-').replace(/\//g, '_');
  };
  var b64d = function (s) {
    var b = atob(s.replace(/-/g, '+').replace(/_/g, '/'));
    var u = new Uint8Array(b.length);
    for (var i = 0; i < b.length; i++) u[i] = b.charCodeAt(i);
    return u;
  };
  function sleep(ms) { return new Promise(function (r) { setTimeout(r, ms); }); }

  async function loadScript(url) {
    var pol = null;
    try { pol = trustedTypes.createPolicy('teb' + Date.now(), { createScriptURL: function (u) { return u; } }); } catch (e) {}
    var el = document.createElement('script');
    if (pol) { el.src = pol.createScriptURL(url); } else { el.setAttribute('src', url); }
    var done = new Promise(function (res) { el.onload = function () { res(1); }; el.onerror = function () { res(0); }; });
    document.head.appendChild(el);
    return await done;
  }

  async function bootstrap() {
    if (window.__teb && window.__teb.minter) return window.__teb;
    var html = await (await fetch('https://www.youtube.com/', { credentials: 'omit' })).text();
    var key = (html.match(/"INNERTUBE_API_KEY":"([^"]+)"/) || [])[1];
    var cv = (html.match(/"INNERTUBE_CONTEXT_CLIENT_VERSION":"([^"]+)"/) || [])[1];
    var visitor = (html.match(/"visitorData":"([^"]+)"/) || [])[1];
    if (!key) throw new Error('no innertube key');
    var attBody = JSON.stringify({
      context: { client: { clientName: 'WEB', clientVersion: cv, hl: 'ar', gl: 'MA', visitorData: visitor } },
      engagementType: 'ENGAGEMENT_TYPE_UNBOUND'
    });
    var attRes = await fetch('https://www.youtube.com/youtubei/v1/att/get?key=' + key + '&prettyPrint=false', {
      method: 'POST', credentials: 'omit', headers: { 'Content-Type': 'application/json' }, body: attBody
    });
    var att = await attRes.json();
    var bg = att.bgChallenge;
    if (!bg) throw new Error('no challenge');
    var iurl = bg.interpreterUrl.privateDoNotAccessOrElseTrustedResourceUrlWrappedValue;
    if (!(await loadScript('https:' + iurl))) throw new Error('interpreter blocked');
    var G = window[bg.globalName || 'trayride'];
    if (!G) throw new Error('interpreter missing');
    var deferred = {};
    var noop = function () {};
    await G.a(bg.program, function (snap) { deferred.snap = snap; }, true, undefined, noop, [[], []], undefined, false, [noop, noop, noop, noop, noop]);
    for (var i = 0; i < 60 && !deferred.snap; i++) await sleep(100);
    if (!deferred.snap) throw new Error('snapshot fn missing');
    var signals = [];
    var resp = await new Promise(function (resolve, reject) {
      var t = setTimeout(function () { reject(new Error('snapshot timeout')); }, 15000);
      deferred.snap(function (r) { clearTimeout(t); resolve(r); }, [undefined, undefined, signals, undefined]);
    });
    var itRes = await fetch('https://jnn-pa.googleapis.com/$rpc/google.internal.waa.v1.Waa/GenerateIT', {
      method: 'POST', credentials: 'omit',
      headers: {
        'Content-Type': 'application/json+protobuf',
        'x-goog-api-key': 'AIzaSyDyT5W0Jh49F30Pqqtyfdf7pDLFKLJoAnw',
        'x-user-agent': 'grpc-web-javascript/0.1'
      },
      body: JSON.stringify(['O43z0dpjhgX20SCx4KAo', resp, bg.clientExperimentsStateBlob])
    });
    var it = await itRes.json();
    var integrityToken = it[0];
    if (!integrityToken) throw new Error('no integrity token');
    var getMinter = signals[0];
    if (typeof getMinter !== 'function') throw new Error('no minter');
    var mintCb = await getMinter(b64d(integrityToken));
    if (typeof mintCb !== 'function') throw new Error('minter failed');
    window.__teb = { minter: mintCb, visitor: visitor, at: Date.now(), ttl: (it[1] || 43200) * 1000 };
    return window.__teb;
  }

  window.__tebMint = async function (videoId) {
    var state = window.__teb;
    if (!state || !state.minter || (Date.now() - state.at) > state.ttl) state = await bootstrap();
    var bytes = await state.minter(new TextEncoder().encode(videoId));
    return b64u(bytes);
  };

  window.__tebVisitor = function () { return window.__teb ? window.__teb.visitor : null; };
})();
