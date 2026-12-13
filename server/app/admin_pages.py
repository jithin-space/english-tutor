"""HTML for the /admin pages (Jinja2, autoescape on, so nothing typed by a person is trusted).

Kept as strings, not template files, so the Docker image needs no package data. One CSS block,
no JavaScript, no external fonts. Colours follow design tokens v3 (docs/design-tokens.md)."""

from jinja2 import DictLoader, Environment

CSS = """
:root{--bg:#F7F5F3;--text:#211F1C;--muted:#67615B;--line:#DAD4CD;--bar:#CFC8BF;--accent:#AE5129;
--good:#216348;--bad:#B3261C}
@media (prefers-color-scheme:dark){:root{--bg:#141416;--text:#EDEBE8;--muted:#AAA6A2;
--line:#2C2C31;--bar:#3A3A40;--accent:#F0A27A;--good:#7CD3A0;--bad:#F2B8B5}}
*{box-sizing:border-box}
body{margin:0;background:var(--bg);color:var(--text);font:16px/1.5 system-ui,sans-serif;
font-variant-numeric:tabular-nums}
main{max-width:960px;margin:0 auto;padding:24px}
@media (max-width:600px){main{padding:16px}}
a,button.link{color:var(--accent)}
a:focus-visible,button:focus-visible,input:focus-visible,summary:focus-visible{
outline:3px solid var(--accent);outline-offset:2px}
header{display:flex;flex-wrap:wrap;justify-content:space-between;align-items:center;gap:8px 16px}
header h1{font-size:20px;margin:0}
header .right{display:flex;flex-wrap:wrap;align-items:center;gap:8px 16px;color:var(--muted)}
.link,header a{min-height:44px;display:inline-flex;align-items:center}
button.link{background:none;border:0;padding:0;font:inherit;text-decoration:underline;
cursor:pointer}
form.inline{display:inline}
nav.range{margin:8px 0 0}
nav.range a{margin-right:16px}
nav.range a[aria-current]{font-weight:700;text-decoration:underline;color:var(--text)}
section{border-top:1px solid var(--line);margin-top:34px;padding-top:24px}
h2{font-size:18px;margin:0 0 12px}
.nums{display:flex;gap:32px;flex-wrap:wrap}
@media (max-width:600px){.nums{flex-direction:column;gap:12px}}
.num b{display:block;font-size:34px;line-height:38px;font-weight:600}
.num span,.muted,caption{color:var(--muted);font-size:14px}
.empty{color:var(--muted)}
.good{color:var(--good)}.bad{color:var(--bad)}
.scroll{overflow-x:auto;box-shadow:inset 8px 0 8px -8px var(--line)}
table{border-collapse:collapse;width:100%;margin:12px 0}
caption{text-align:left;padding-bottom:4px}
th,td{text-align:right;padding:6px 8px;border-bottom:1px solid var(--line);white-space:nowrap}
th:first-child,td:first-child{text-align:left;position:sticky;left:0;background:var(--bg)}
.bars{display:flex;align-items:flex-end;gap:6px;height:90px;margin:16px 0 4px;overflow-x:auto}
.bars div{min-width:8px;flex:1;background:var(--bar)}
.bars div.flat{height:2px}
.labels{display:flex;gap:6px;font-size:12px;color:var(--muted);overflow-x:auto}
.labels span{min-width:8px;flex:1;text-align:center}
.labels span.today{font-weight:700;color:var(--text)}
.cost{display:inline-block;height:6px;background:var(--bar);margin-left:8px;vertical-align:middle}
.item{border-bottom:1px solid var(--line);padding:12px 0}
.item .text{white-space:pre-wrap;overflow-wrap:anywhere}
.login{max-width:360px;margin:15vh auto;padding:0 16px}
.login input[type=password],.login input[type=text]{width:100%;min-height:44px;padding:8px;
font:inherit;color:var(--text);background:var(--bg);border:1px solid var(--line)}
.login button.primary{width:100%;min-height:44px;margin-top:16px;background:var(--accent);
color:var(--bg);border:0;font:inherit;font-weight:600;cursor:pointer}
"""

BASE = """<!doctype html><html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="robots" content="noindex">
<title>{% block title %}English Tutor admin{% endblock %}</title>
<style>{{ css|safe }}</style></head><body>{% block body %}{% endblock %}</body></html>"""

LOGIN = """{% extends "base" %}{% block title %}Admin sign in{% endblock %}{% block body %}
<main class="login"><h1>Admin</h1>
<form method="post" action="/admin/login">
<label for="token">Access token</label>
<input id="token" name="token" type="password" autocomplete="current-password" required>
{% if error %}<p class="bad" role="alert">&#9888; {{ error }}</p>{% endif %}
<button class="primary" type="submit">Sign in</button></form></main>{% endblock %}"""

DASHBOARD = """{% extends "base" %}{% block body %}<main>
<header><h1>English Tutor admin</h1><div class="right"><span>Updated {{ updated }}</span>
<form class="inline" method="post" action="/admin/logout"><button class="link" type="submit">
Sign out</button></form></div></header>
<nav class="range" aria-label="Range">
{% for d in (7, 30) %}<a href="/admin?range={{ d }}"
{% if d == days %}aria-current="page"{% endif %}>{{ d }} days</a>{% endfor %}</nav>

<section><h2>Practice</h2>
{% if practice is none %}<p class="empty">Could not load this section.</p>
{% elif not practice.sessions %}<p class="empty">No sessions in this period.</p>{% else %}
<div class="nums"><div class="num"><b>{{ practice.sessions }}</b><span>Sessions</span></div>
<div class="num"><b>{{ practice.practice_days }} of {{ days }}</b><span>Practice days</span></div>
<div class="num"><b>{{ practice.minutes }}</b><span>Minutes practised</span></div></div>
<div class="bars" aria-hidden="true">{% for d in practice.days %}
<div class="{{ 'flat' if not d.height else '' }}"
style="{% if d.height %}height:{{ d.height }}px{% endif %}"></div>{% endfor %}</div>
<div class="labels" aria-hidden="true">{% for d in practice.days %}
<span class="{{ 'today' if d.today else '' }}">{{ d.label }}</span>{% endfor %}</div>
<details><summary>Show table</summary><div class="scroll"><table>
<caption>Minutes practised per day</caption>
<tr><th scope="col">Day</th><th scope="col">Sessions</th><th scope="col">Minutes</th></tr>
{% for d in practice.days %}<tr><th scope="row">{{ d.date }}</th><td>{{ d.sessions }}</td>
<td>{{ d.minutes }}</td></tr>{% endfor %}</table></div></details>{% endif %}</section>

<section><h2>Speed</h2>
{% if speed is none %}<p class="empty">Could not load this section.</p>
{% elif not speed.turns %}<p class="empty">No turns in this period.</p>{% else %}
<div class="scroll"><table><caption>Based on the last {{ speed.turns }} turns.</caption>
<tr><th scope="col">Stage</th><th scope="col">p50</th><th scope="col">p90</th>
<th scope="col">Turns</th></tr>
{% for r in speed.rows %}<tr><th scope="row">{{ r.name }}</th><td>{{ r.p50 }}</td>
<td>{{ r.p90 }}{% if r.slow %} <span class="bad">slow</span>{% endif %}</td><td>{{ r.n }}</td></tr>
{% endfor %}</table></div>{% endif %}</section>

<section><h2>Failed turns</h2>
{% if failures is none %}<p class="empty">Could not load this section.</p>
{% elif not failures.count %}<p class="good">&#10003; No failed turns.</p>{% else %}
<p>{{ failures.count }} of {{ failures.turns }} turns failed ({{ failures.percent }}%)</p>
<div class="scroll"><table><tr><th scope="col">When</th><th scope="col">Stage</th>
<th scope="col">Reason</th></tr>
{% for f in failures.rows %}<tr><th scope="row">{{ f.when }}</th><td>{{ f.stage }}</td>
<td>{{ f.reason }}</td></tr>{% endfor %}</table></div>
{% if failures.more %}<a href="/admin?range={{ days }}&amp;more=1">Show more</a>
{% endif %}{% endif %}
</section>

<section><h2>Cost and tokens</h2>
{% if costs is none %}<p class="empty">Could not load this section.</p>
{% elif not costs.sessions %}<p class="empty">No Claude calls in this period.</p>{% else %}
<div class="nums"><div class="num"><b>{{ costs.today }}</b><span>Cost today</span></div>
<div class="num"><b>{{ costs.period }}</b><span>Cost this period</span></div>
<div class="num"><b>{{ costs.average }}</b><span>Average per session</span></div></div>
<div class="scroll"><table><caption>Per day (the last 14 days with calls)</caption>
<tr><th scope="col">Day</th><th scope="col">Sessions</th><th scope="col">Input tokens</th>
<th scope="col">Output tokens</th><th scope="col">Cached</th><th scope="col">Cost</th></tr>
{% for d in costs.days %}<tr><th scope="row">{{ d.date }}</th><td>{{ d.sessions }}</td>
<td>{{ d.input }}</td><td>{{ d.output }}</td><td>{{ d.cached }}</td>
<td>{{ d.cost }}<span class="cost" aria-hidden="true" style="width:{{ d.bar }}px"></span></td></tr>
{% endfor %}</table></div>
<div class="scroll"><table><caption>Per session, last 10</caption>
<tr><th scope="col">Started</th><th scope="col">Tokens</th><th scope="col">Cost</th></tr>
{% for s in costs.recent %}<tr><th scope="row">{{ s.started }}</th><td>{{ s.tokens }}</td>
<td>{{ s.cost }}</td></tr>{% endfor %}</table></div>{% endif %}</section>

<section><h2>Latest feedback</h2>
{% if feedback is none %}<p class="empty">Could not load this section.</p>
{% elif not feedback.entries %}<p class="empty">No feedback yet.</p>{% else %}
{% for f in feedback.entries %}<div class="item">
<div>{% if f.rating %}<span aria-label="Rating {{ f.rating }} of 5">{{ f.rating }} of 5
{{ '●' * f.rating }}{{ '○' * (5 - f.rating) }}</span> · {% endif %}{{ f.kind }}
<span class="muted"> · {{ f.date }}</span></div>
{% if f.text %}<div class="text">{{ f.text }}</div>{% endif %}
<div class="muted">{{ f.meta }}</div></div>{% endfor %}
{% if feedback.more %}<a href="/admin?range={{ days }}&amp;more=1">Show more</a>{% endif %}
{% endif %}</section></main>{% endblock %}"""

env = Environment(
    loader=DictLoader({"base": BASE, "login": LOGIN, "dashboard": DASHBOARD}),
    autoescape=True,
)


def render(name: str, **context: object) -> str:
    return env.get_template(name).render(css=CSS, **context)
