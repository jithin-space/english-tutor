"""The invite link page: GET /join (issue 268).

An invite link is an ordinary https link, so a mail or chat app will make it tappable:

    https://<server>/join#server=<https origin>&code=<invite code>

Everything after the `#` stays in the browser. It is never sent in the request, so the code
cannot reach this server, a proxy or any log. The page is static and needs no sign-in. A
small script from this same server reads the fragment, checks it, and turns it into the
`englishtutor://connect` link the app already understands. The page never opens the app by
itself: the person taps "Open Lilibo", and the app then asks for its own second tap.

No third-party script, font or image is loaded, and the Content-Security-Policy allows
nothing else."""

from fastapi import APIRouter
from fastapi.responses import HTMLResponse, Response

DOWNLOAD_URL = "https://github.com/jithin-space/english-tutor/releases/latest"

HEADERS = {
    "Cache-Control": "no-cache",
    "X-Content-Type-Options": "nosniff",
    "Referrer-Policy": "no-referrer",
    "X-Frame-Options": "DENY",
    "Content-Security-Policy": (
        "default-src 'none'; script-src 'self'; style-src 'unsafe-inline'; "
        "base-uri 'none'; form-action 'none'; frame-ancestors 'none'"
    ),
}

PAGE = """<!doctype html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="robots" content="noindex">
<meta name="referrer" content="no-referrer">
<title>Join Lilibo</title>
<style>
body{margin:0;font:18px/1.5 system-ui,sans-serif;background:#F4F3F0;color:#17191A}
main{max-width:420px;margin:0 auto;padding:48px 24px}
h1{font-size:28px;line-height:1.2;margin:0 0 12px}
p{margin:0 0 20px;color:#55595B}
a.btn{display:block;text-align:center;padding:14px 18px;border-radius:12px;font-weight:600;
text-decoration:none;margin:0 0 14px}
a.main{background:#A3214F;color:#fff}
a.alt{border:1px solid #807C77;color:#17191A}
[hidden]{display:none}
@media (prefers-color-scheme:dark){body{background:#121314;color:#EDEBE8}p{color:#B5B2AD}
a.alt{color:#EDEBE8}}
</style></head><body><main>
<h1>You're invited to Lilibo</h1>
<p id="ok" hidden>Tap the button. Lilibo opens and asks you to confirm.</p>
<p id="bad" hidden>This invite link is not valid. Ask for a new one.</p>
<noscript><p>Turn on JavaScript to open this invite, or type the code in the app.</p></noscript>
<a id="open" class="btn main" hidden>Open Lilibo</a>
<a class="btn alt" href="__DOWNLOAD__" rel="noreferrer">Get the app</a>
<p>Do not have the app yet? Install it, then open this same link again.</p>
<script src="/join.js"></script>
</main></body></html>
""".replace("__DOWNLOAD__", DOWNLOAD_URL)

SCRIPT = """(function () {
  var params = new URLSearchParams(location.hash.slice(1));
  var server = params.get("server");
  var code = params.get("code") || "";
  var fine =
    location.protocol === "https:" &&
    /^[A-Za-z0-9-]{1,64}$/.test(code) &&
    (server === null || server === location.origin);
  if (fine) {
    var query = new URLSearchParams({ server: location.origin, code: code }).toString();
    document.getElementById("open").href = "englishtutor://connect?" + query;
    document.getElementById("open").hidden = false;
    document.getElementById("ok").hidden = false;
  } else {
    document.getElementById("bad").hidden = false;
  }
})();
"""


def build_router() -> APIRouter:
    router = APIRouter(include_in_schema=False)

    @router.get("/join")
    def join() -> HTMLResponse:
        return HTMLResponse(PAGE, headers=HEADERS)

    @router.get("/join.js")
    def join_script() -> Response:
        return Response(SCRIPT, media_type="text/javascript", headers=HEADERS)

    return router
