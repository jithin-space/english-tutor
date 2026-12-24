"""HTML for the /admin pages (Jinja2, autoescape on, so nothing typed by a person is trusted).

Kept as strings, not template files, so the Docker image needs no package data. One CSS block,
no JavaScript, no external fonts. Colours follow design tokens v3 (docs/design-tokens.md)."""

from jinja2 import DictLoader, Environment

CSS = """
:root{--bg:#F4F3F0;--surface:#E9E7E3;--line:#D9D6D1;--text:#17191A;--muted:#55595B;
--outline:#807C77;--accent:#A3214F;--bad:#B3382C;--good:#216348;--blue:#2A5FA0;--blue-bg:#DDE8F7;
--bar:#BDB9B3}
@media (prefers-color-scheme:dark){:root{--bg:#121615;--surface:#1D2321;--line:#2A312F;
--text:#ECEFED;--muted:#A9B2AE;--outline:#86918C;--accent:#E5568F;--bad:#FFB4AB;--good:#7CD3A0;
--blue:#8DB8E8;--blue-bg:#1C2B3D;--bar:#46504C}}
*{box-sizing:border-box}
body{margin:0;background:var(--bg);color:var(--text);font:16px/1.5 system-ui,sans-serif;
font-variant-numeric:tabular-nums}
main{max-width:1040px;margin:0 auto;padding:34px}
@media (max-width:600px){main{padding:22px}}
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
.sub{color:var(--muted);margin:2px 0 0;font-size:15px}
h1.title{font-size:30px;line-height:32px;margin:18px 0 4px;font-weight:700}
.bignums{display:grid;grid-template-columns:repeat(3,auto);justify-content:space-between;
gap:12px;margin:20px 0}
.bignums.four{grid-template-columns:repeat(4,auto)}
@media (max-width:600px){.bignums.four{grid-template-columns:repeat(2,auto);gap:16px 12px}}
.bignums b{display:block;font-size:30px;line-height:32px;font-weight:700}
.bignums span{font-size:14px;color:var(--muted)}
.tabs{display:flex;flex-wrap:wrap;align-items:center;gap:0 22px;border-bottom:1px solid var(--line);
margin-top:22px}
.tabs a{color:var(--muted);text-decoration:none;min-height:44px;display:inline-flex;
align-items:center;font-weight:600;border-bottom:3px solid transparent}
.tabs a[aria-current]{color:var(--text);border-bottom-color:var(--text)}
.tabs .sorts{margin-left:auto;font-size:14px;display:flex;gap:16px;flex-wrap:wrap}
.tabs .sorts a{font-weight:400;border:0;color:var(--accent);text-decoration:underline}
.tabs .sorts a[aria-current]{color:var(--text);text-decoration:none;font-weight:600}
@media (max-width:760px){.tabs .sorts{margin-left:0;width:100%}}
.chip{display:inline-flex;align-items:center;gap:6px;border:1px solid var(--outline);
border-radius:999px;padding:1px 10px;font-size:13px;line-height:18px;font-weight:600;
color:var(--muted)}
.chip svg{width:12px;height:12px;flex:none}
.chip.failing,.chip.no_consent,.chip.old_consent{color:var(--bad);border-color:var(--bad)}
.chip.near_limit{color:var(--blue);background:var(--blue-bg);border-color:var(--blue)}
.chip.ok{color:var(--good);border-color:var(--good)}
.chips{display:flex;flex-wrap:wrap;gap:6px}
.spark{display:flex;align-items:flex-end;gap:3px;height:26px}
.spark i{display:block;width:8px;background:var(--bar);min-height:2px}
.spark i.flat{height:2px}.spark i.today{background:var(--accent)}
.person{display:block;color:inherit;text-decoration:none}
.person:focus-visible{outline:3px solid var(--accent);outline-offset:-3px}
.pl{display:none}.pm{border-bottom:1px solid var(--line)}
.pm .person{padding:14px 0;min-height:64px}
.pm .top{display:flex;justify-content:space-between;gap:12px}
.pm .name,.pl .name,.title{overflow-wrap:anywhere}
.pm .name{font-size:17px;line-height:22px;font-weight:600}
.pm .last{color:var(--muted);font-size:14px}
.pm .chips,.pm .spark{margin-top:8px}
.pm .facts{margin-top:8px;font-size:14px;color:var(--muted)}
.pm .facts b{color:var(--text);font-weight:600;margin-right:10px}
@media (min-width:761px){.pm{display:none}.pl{display:block}
.grid{display:grid;align-items:center;column-gap:12px;
grid-template-columns:1.2fr 1fr 130px repeat(6,.55fr) 1.6fr}
.pl .head{font-size:11px;line-height:16px;letter-spacing:.1em;text-transform:uppercase;
color:var(--muted);padding:14px 0 10px;border-bottom:1px solid var(--text)}
.pl .row{border-bottom:1px solid var(--line)}
.pl .row .person{padding:12px 0;min-height:44px}
.pl .num{text-align:right}.pl .head .num{text-align:right}
.pl .spark i{width:5px}.pl .name{font-weight:600}
.pl .bad{font-weight:700}.pl .last{color:var(--muted)}}
.note{color:var(--muted);font-size:14px;margin-top:18px}
.kv{display:flex;justify-content:space-between;gap:16px;padding:12px 0;
border-bottom:1px solid var(--line)}
.kv span{color:var(--muted)}.kv b{font-weight:600;text-align:right}
.two{display:grid;grid-template-columns:1fr;gap:0 40px}
@media (min-width:900px){.two{grid-template-columns:1fr 1fr}}
h2.sec{font-size:21px;line-height:26px;font-weight:600;margin:28px 0 8px}
.hint{color:var(--muted);font-size:14px;margin:0 0 8px}
.pbars{display:flex;align-items:flex-end;gap:3px;height:84px;margin-top:12px}
.pbars i{flex:1;background:var(--bar);min-width:3px;min-height:2px}
.pbars i.today{background:var(--accent)}.pbars i.flat{height:2px}
.ends{display:flex;justify-content:space-between;font-size:12px;color:var(--muted);margin-top:4px}
.mrow{display:grid;grid-template-columns:1fr auto auto;align-items:center;gap:14px;
padding:12px 0;border-bottom:1px solid var(--line)}
.mrow .nm{font-size:17px;font-weight:600}.mrow .was{font-size:14px;color:var(--muted)}
.pair{display:flex;align-items:flex-end;gap:3px;height:28px}
.pair i{display:block;width:12px;background:var(--bar);min-height:2px}
.pair i.now{background:var(--text)}
.trend{font-weight:700;min-width:78px;text-align:right}
.face{vertical-align:-5px;margin-right:6px}
.fb{padding:12px 0;border-bottom:1px solid var(--line)}
.fb .text{white-space:pre-wrap;overflow-wrap:anywhere;margin-top:4px}
.back{color:var(--accent);font-weight:600;text-decoration:none}
.formpage{max-width:520px}
.formpage label{display:block;font-weight:600;margin:18px 0 6px}
.formpage input[type=text]{width:100%;min-height:48px;padding:8px 12px;font:inherit;
color:var(--text);background:var(--bg);border:1px solid var(--outline);border-radius:12px}
.formpage .error{color:var(--bad);font-weight:600;margin-top:12px}
button.primary,a.primary{display:inline-flex;align-items:center;justify-content:center;
min-height:48px;padding:0 22px;background:var(--accent);color:var(--bg);border:0;
border-radius:999px;font:inherit;font-weight:600;cursor:pointer;text-decoration:none}
button.ghost{min-height:48px;padding:0 22px;background:none;color:var(--accent);
border:2px solid var(--accent);border-radius:999px;font:inherit;font-weight:600;cursor:pointer}
.kv small{display:block;color:var(--muted);font-size:13px;font-weight:400}
.wk{display:flex;gap:10px;align-items:flex-end;margin:8px 0 16px}
.wk div{flex:1;display:flex;flex-direction:column;align-items:center;justify-content:flex-end;gap:4px;min-width:0}
.wk i{display:block;width:100%;background:var(--accent);border-radius:4px 4px 0 0;min-height:2px;max-height:100px}
.wk span{font-size:13px;color:var(--muted)}
a.ghostlink{display:inline-flex;align-items:center;min-height:48px;padding:0 22px;color:var(--accent);
border:2px solid var(--accent);border-radius:999px;font-weight:600;text-decoration:none}
.act label{display:block;font-weight:600;margin:18px 0 6px}
.act input[type=text]{width:100%;max-width:320px;min-height:48px;padding:8px 12px;font:inherit;
color:var(--text);background:var(--bg);border:1px solid var(--outline);border-radius:12px}
button.danger{min-height:48px;padding:0 22px;background:none;color:var(--bad);
border:2px solid var(--bad);border-radius:999px;font:inherit;font-weight:600;cursor:pointer}
button.danger.solid{background:var(--bad);color:var(--bg)}
p.error{color:var(--bad);font-weight:600;margin-top:12px}
.actions{display:flex;flex-wrap:wrap;gap:12px;align-items:center;margin-top:20px}
.addrow{display:flex;justify-content:space-between;align-items:center;gap:12px;flex-wrap:wrap}
.qr{display:block;width:240px;height:240px;margin:16px 0;background:#fff;border-radius:12px;
padding:8px}
.codebig{font-size:28px;letter-spacing:.12em;font-weight:700;overflow-wrap:anywhere}
.copybox{width:100%;min-height:90px;padding:10px;font:14px/1.4 ui-monospace,monospace;
color:var(--text);background:var(--surface);border:1px solid var(--line);border-radius:12px}
.login{max-width:360px;margin:15vh auto;padding:0 16px}
.login input[type=password],.login input[type=text]{width:100%;min-height:44px;padding:8px;
font:inherit;color:var(--text);background:var(--bg);border:1px solid var(--line)}
.login button.primary{width:100%;min-height:44px;margin-top:16px;background:var(--accent);
color:var(--bg);border:0;font:inherit;font-weight:600;cursor:pointer}
"""

BASE = """<!doctype html><html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="robots" content="noindex">
<title>{% block title %}Lilibo admin{% endblock %}</title>
<style>{{ css|safe }}</style></head><body>{% block body %}{% endblock %}</body></html>"""

LOGIN = """{% extends "base" %}{% block title %}Admin sign in{% endblock %}{% block body %}
<main class="login"><h1>Admin</h1>
<form method="post" action="/admin/login">
<label for="token">Access token</label>
<input id="token" name="token" type="password" autocomplete="current-password" required>
{% if error %}<p class="bad" role="alert">&#9888; {{ error }}</p>{% endif %}
<button class="primary" type="submit">Sign in</button></form></main>{% endblock %}"""

DASHBOARD = """{% extends "base" %}{% block body %}<main>
<header><h1>Lilibo admin</h1><div class="right"><a href="/admin/people">People</a> <a href="/admin/weeks">Weeks</a>
<span>Updated {{ updated }}</span>
<form class="inline" method="post" action="/admin/logout"><input type="hidden" name="csrf" value="{{ csrf }}"><button class="link" type="submit">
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

<section><h2>How Lily works</h2>
{% if lily is none %}<p class="empty">Could not load this section.</p>{% else %}
<p class="muted">Counts only. Nothing a learner said.</p>
<div class="nums"><div class="num"><b>{{ lily.accepted }}</b><span>Suggestions accepted</span></div>
<div class="num"><b>{{ lily.skipped }}</b><span>Suggestions skipped</span></div>
<div class="num"><b>{{ '–' if lily.accepted_percent is none else lily.accepted_percent ~ '%' }}</b><span>Accepted</span></div></div>
<div class="scroll"><table><tr><th scope="row">Steps dropped after 3 skips</th><td>{{ lily.dropped }}</td></tr>
<tr><th scope="row">Plans changed by a rule</th><td>{{ lily.changes }}</td></tr>
<tr><th scope="row">Plain rule used instead of Claude (a failed Claude call)</th><td>{{ lily.fallbacks }}</td></tr>
<tr><th scope="row">Talks extended by 5 minutes</th><td>{{ lily.extended }}</td></tr>
<tr><th scope="row">Turns refused after the hard stop (3 times the length)</th><td>{{ lily.hard_stops }}</td></tr></table></div>
{% if lily.people %}<div class="scroll"><table><caption>Per person</caption>
<tr><th scope="col">Person</th><th scope="col">Accepted</th><th scope="col">Skipped</th>
<th scope="col">Dropped</th><th scope="col">Plan changes</th><th scope="col">Plain rule</th>
<th scope="col">Cost</th></tr>
{% for p in lily.people %}<tr><th scope="row">{{ p.name }}</th><td>{{ p.accepted }}</td><td>{{ p.skipped }}</td>
<td>{{ p.dropped }}</td><td>{{ p.changes }}</td><td>{{ p.fallbacks }}</td><td>{{ p.cost }}</td></tr>{% endfor %}
</table></div>{% endif %}{% endif %}</section>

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
<p class="muted">By stage: {{ failures.by_stage }}</p>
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
{{ '●' * f.rating }}{{ '○' * (5 - f.rating) }}</span> · {% endif %}{{ f.kind }}{% if f.topics %} · {{ f.topics }}{% endif %}
<span class="muted"> · {{ f.date }}</span></div>
{% if f.text %}<div class="text">{{ f.text }}</div>{% endif %}
<div class="muted">{{ f.meta }}</div></div>{% endfor %}
{% if feedback.more %}<a href="/admin?range={{ days }}&amp;more=1">Show more</a>{% endif %}
{% endif %}</section></main>{% endblock %}"""

PARTS = """{% macro chip(c) %}<span class="chip {{ c.kind }}">
{% if c.kind == 'quiet' %}<svg viewBox="0 0 16 16" aria-hidden="true"><path fill="none"
stroke="currentColor" stroke-width="1.6" d="M13 9.5A5.5 5.5 0 0 1 6.5 3a5.5 5.5 0 1 0 6.5 6.5z"/></svg>
{% elif c.kind == 'failing' %}<svg viewBox="0 0 16 16" aria-hidden="true"><path fill="none"
stroke="currentColor" stroke-width="2" stroke-linecap="round" d="M8 3v6M8 13v.01"/></svg>
{% elif c.kind == 'near_limit' %}<svg viewBox="0 0 16 16" aria-hidden="true"><path fill="none"
stroke="currentColor" stroke-width="1.8" stroke-linecap="round" d="M2.5 12a5.5 5.5 0 0 1 11 0M8 12l3-4"/></svg>
{% else %}<svg viewBox="0 0 16 16" aria-hidden="true"><path fill="none" stroke="currentColor"
stroke-width="1.6" d="M4 7h8v6H4zM5.5 7V5a2.5 2.5 0 0 1 5 0v2"/></svg>{% endif %}{{ c.text }}</span>
{% endmacro %}
{% macro spark(bars) %}<div class="spark" aria-hidden="true">{% for b in bars %}<i
class="{{ 'flat' if not b.h else '' }} {{ 'today' if b.today else '' }}"
{% if b.h %}style="height:{{ b.h }}%"{% endif %}></i>{% endfor %}</div>{% endmacro %}
{% macro face(word) %}<svg class="face" width="22" height="22" viewBox="0 0 22 22" aria-hidden="true">
<circle cx="11" cy="11" r="10" fill="currentColor"/><circle cx="7.5" cy="9" r="1.4" fill="var(--bg)"/>
<circle cx="14.5" cy="9" r="1.4" fill="var(--bg)"/>
{% if word == 'Great' %}<path d="M6.5 13c1 2.6 8 2.6 9 0" fill="none" stroke="var(--bg)" stroke-width="1.6" stroke-linecap="round"/>
{% elif word == 'Okay' %}<path d="M7 14.5h8" stroke="var(--bg)" stroke-width="1.6" stroke-linecap="round"/>
{% else %}<path d="M6.5 15.5c1-2.6 8-2.6 9 0" fill="none" stroke="var(--bg)" stroke-width="1.6" stroke-linecap="round"/>
{% endif %}</svg>{% endmacro %}"""

PEOPLE = """{% extends "base" %}{% block title %}People · Lilibo admin{% endblock %}
{% from "parts" import chip, spark %}{% block body %}<main>
<header><a class="back" href="/admin">Lilibo admin</a><div class="right"><span>Updated {{ updated }}</span>
<form class="inline" method="post" action="/admin/logout"><input type="hidden" name="csrf" value="{{ csrf }}"><button class="link" type="submit">
Sign out</button></form></div></header>
<div class="addrow"><h1 class="title">People</h1>{% if actions %}<a class="primary"
href="/admin/people/new">+ Add person</a>{% endif %}</div>
<p class="sub">{% for d in (14, 30) %}{% if d == days %}Last {{ d }} days{% else %}<a
href="/admin/people?range={{ d }}&amp;show={{ show }}&amp;sort={{ sort }}">{{ d }} days</a>{% endif %}
{% if not loop.last %} · {% endif %}{% endfor %}</p>
{% if data is none %}<p class="empty">Could not load this section.</p>
{% else %}
<div class="bignums"><div><b>{{ data.practised_week }} of {{ data.total }}</b>
<span>practised this week</span></div><div><b>{{ data.look }}</b><span>need a look</span></div>
<div><b>{{ data.cost }}</b><span>last {{ days }} days</span></div></div>
<nav class="tabs" aria-label="Show"><a href="/admin/people?range={{ days }}&amp;show=look"
{% if show == 'look' %}aria-current="page"{% endif %}>Needs a look {{ data.look }}</a>
<a href="/admin/people?range={{ days }}&amp;show=all&amp;sort={{ sort }}"
{% if show == 'all' %}aria-current="page"{% endif %}>Everyone {{ data.total }}</a>
{% if show == 'all' %}<span class="sorts">{% for key, text in (('look', 'Needs a look first'),
('last', 'Last practice'), ('cost', 'Cost')) %}<a
href="/admin/people?range={{ days }}&amp;show=all&amp;sort={{ key }}"
{% if key == sort %}aria-current="true"{% endif %}>{{ text }}</a>{% endfor %}</span>{% endif %}</nav>
{% if not data.total %}<p class="empty">No one has joined yet.</p>
{% elif not data.people %}<p class="empty">No one needs a look.</p>{% else %}
<div class="pm">{% for p in data.people %}<a class="person" href="/admin/people/{{ p.id }}?range={{ days }}">
<div class="top"><span class="name">{{ p.name }}</span><span class="last">{{ p.last }}</span></div>
{% if p.chips %}<div class="chips">{% for c in p.chips %}{{ chip(c) }}{% endfor %}</div>{% endif %}
{{ spark(p.bars) }}<div class="facts"><b>{{ p.days }}</b>of {{ days }} days
<b>{{ p.minutes }}</b>min <b>{{ p.cost }}</b></div></a>{% endfor %}</div>
<div class="pl"><div class="grid head"><span>Person</span><span>Last practice</span>
<span>{{ days }} days</span><span class="num">Days</span><span class="num">Min</span>
<span class="num">Streak</span><span class="num">Failed</span><span class="num">Speed</span>
<span class="num">Cost</span><span>Flags</span></div>
{% for p in data.people %}<div class="row"><a class="person grid" href="/admin/people/{{ p.id }}?range={{ days }}">
<span class="name">{{ p.name }}</span><span class="last">{{ p.last }}</span>{{ spark(p.bars) }}
<span class="num">{{ p.days }}</span><span class="num">{{ p.minutes }}</span>
<span class="num">{{ p.streak }}</span><span class="num {{ 'bad' if p.failed_bad else '' }}">{{ p.failed }}</span>
<span class="num">{{ p.speed }}</span><span class="num">{{ p.cost }}</span>
<span class="chips">{% for c in p.chips %}{{ chip(c) }}{% endfor %}</span></a></div>{% endfor %}</div>
<p class="note">Speed is the slowest 1 in 20 turns (p95). Failed is the share of turns that did
not finish. Only numbers and mistake types are shown, never what a person said.</p>{% endif %}
{% endif %}</main>{% endblock %}"""

PERSON = """{% extends "base" %}{% block title %}{{ data.name if data else 'Person' }} · Lilibo admin{% endblock %}
{% from "parts" import chip, face %}{% block body %}<main>
<header><a class="back" href="/admin/people?range={{ days }}">&#8249; People</a><div class="right">
<form class="inline" method="post" action="/admin/logout"><input type="hidden" name="csrf" value="{{ csrf }}"><button class="link" type="submit">
Sign out</button></form></div></header>
{% if data is none %}<p class="empty">Could not load this page.</p>{% else %}
<h1 class="title">{{ data.name }}</h1><p class="sub">{{ data.status }}{% if data.disabled %} · turned off{% endif %}</p>
{% if notice %}<p class="{{ 'error' if error_notice else 'note' }}" role="status">{{ notice }}</p>{% endif %}
{% if actions %}<h2 class="sec">Actions</h2>
<form class="act" method="post" action="/admin/people/{{ data.id }}/ask"><input type="hidden" name="csrf" value="{{ csrf }}">
<div class="actions">
<button class="ghost" type="submit" name="action" value="invite">New invite code</button>
<button class="ghost" type="submit" name="action" value="{{ 'on' if data.disabled else 'off' }}">{{ 'Turn on' if data.disabled else 'Turn off' }}</button>
<button class="danger" type="submit" name="action" value="signout">Sign out their phone</button></div>
<label for="limit">Daily limit (turns a day, 0 = no limit, empty = the usual limit)</label>
<input type="text" id="limit" name="limit" inputmode="numeric" autocomplete="off" placeholder="{{ data.limit_now }}">
<div class="actions"><button class="ghost" type="submit" name="action" value="limit">Change daily limit</button></div>
<p class="hint">Every action asks first and is saved in the log with the time.</p></form>{% endif %}
<div class="bignums four"><div><b>{{ data.days_text }}</b><span>days practised</span></div>
<div><b>{{ data.minutes }}</b><span>minutes</span></div>
<div><b>{{ data.streak }}</b><span>day streak</span></div>
<div><b>{{ data.cost }}</b><span>cost</span></div></div>
<div class="chips">{% for c in data.chips %}{{ chip(c) }}{% else %}<span class="chip ok">
<svg viewBox="0 0 16 16" aria-hidden="true"><path fill="none" stroke="currentColor"
stroke-width="2" d="M3 8.5l3.2 3L13 4.5"/></svg>Nothing to flag</span>{% endfor %}</div>
<h2 class="sec">What {{ data.name }} plans</h2>
<div class="kv"><span>Focus area<small>one of: words, grammar, situations</small></span><b>{{ data.plan.area }}</b></div>
{% if data.plan.area_chosen %}<div class="kv"><span>Set by talking</span><b>chosen by the learner</b></div>{% endif %}
{% for step in data.plan.steps %}<div class="kv"><span>Step {{ loop.index }}{% if step.chosen %}<small>chosen by the learner</small>{% endif %}</span><b>{{ step.kind }}</b></div>
{% else %}<div class="kv"><span>Steps</span><b>No plan yet</b></div>{% endfor %}
{% if data.plan.reason %}<div class="kv"><span>Why</span><b>{{ data.plan.reason }}</b></div>{% endif %}
<div class="kv"><span>Changed</span><b>{{ data.plan.changed }}</b></div>
<div class="kv"><span>Days since last talk</span><b>{{ "–" if data.plan.days_since is none else data.plan.days_since }}</b></div>
<p class="hint">Kinds and rule reasons only. Nothing the learner said or chose is shown.</p>
<div class="two"><div>
<h2 class="sec">Practice, 30 days</h2>
<div class="pbars" aria-hidden="true">{% for b in data.bars %}<i
class="{{ 'flat' if not b.h else '' }} {{ 'today' if b.today else '' }}"
{% if b.h %}style="height:{{ b.h }}%"{% endif %}></i>{% endfor %}</div>
<div class="ends" aria-hidden="true"><span>{{ data.first_label }}</span><span>Today</span></div>
<details><summary>Show table</summary><div class="scroll"><table>
<caption>Minutes practised per day</caption><tr><th scope="col">Day</th>
<th scope="col">Minutes</th></tr>{% for b in data.bars %}<tr><th scope="row">{{ b.date }}</th>
<td>{{ b.minutes }}</td></tr>{% endfor %}</table></div></details>
<h2 class="sec">Speed and failures</h2>
<div class="kv"><span>Failed turns</span><b>{{ data.failed_text }}</b></div>
<div class="kv"><span>Slowest 1 in 20 turns (p95)</span><b>{{ data.p95 }}</b></div>
<div class="kv"><span>Today against the daily limit</span><b>{{ data.limit_text }}</b></div>
<h2 class="sec">Account</h2>
<div class="kv"><span>Phones</span><b>{{ data.phones }}</b></div>
<div class="kv"><span>Consent</span><b>{{ data.consent }}</b></div>
<div class="kv"><span>Joined</span><b>{{ data.joined }}</b></div></div>
<div><h2 class="sec">Mistakes that repeat</h2>
<p class="hint">Last 7 days against the 7 before. Names only, never sentences.</p>
{% for m in data.mistakes %}<div class="mrow"><div><div class="nm">{{ m.name }}</div>
{% if not m.fixed %}<div class="was">Was {{ m.before }}, now {{ m.now }}</div>{% endif %}</div>
{% if m.fixed %}<span></span><span class="trend good">&#10003; Fixed</span>{% else %}
<div class="pair" aria-hidden="true"><i style="height:{{ m.before_h }}%"></i><i class="now"
style="height:{{ m.now_h }}%"></i></div>
<span class="trend {{ m.trend.tone }}">{{ m.trend.arrow }} {{ m.trend.word }}</span>{% endif %}</div>
{% else %}<p class="empty">No mistakes recorded yet.</p>{% endfor %}
<div class="kv"><span>Fillers and restarts</span>{% if data.speech.trend %}<b class="{{ data.speech.trend.tone }}">
{{ data.speech.trend.arrow }} {{ data.speech.before }} &#8594; {{ data.speech.now }} per 100 words</b>
{% elif data.speech.now is not none %}<b>{{ data.speech.now }} per 100 words</b>
{% else %}<b>Not enough speech yet</b>{% endif %}</div>
<h2 class="sec">Their feedback</h2>
{% for f in data.feedback %}<div class="fb"><div>{% if f.face %}{{ face(f.face) }}<b>{{ f.face }}</b>{% if f.rating %} ({{ f.rating }}){% endif %} &middot; {% endif %}{{ f.kind }}{% if f.topics %}
&middot; {{ f.topics }}{% endif %} &middot; {{ f.date }}</div>{% if f.text %}<div class="text">{{ f.text }}</div>{% endif %}</div>
{% else %}<p class="empty">No feedback yet.</p>{% endfor %}</div></div>
{% endif %}</main>{% endblock %}"""

CONFIRMACTION = """{% extends "base" %}{% block title %}Confirm · Lilibo admin{% endblock %}
{% block body %}<main class="formpage"><header><a class="back" href="/admin/people/{{ uid }}">&#8249; Back</a></header>
<h1 class="title">{{ question }}</h1><p class="sub">{{ detail }}</p>
<form method="post" action="/admin/people/{{ uid }}/do">
<input type="hidden" name="csrf" value="{{ csrf }}"><input type="hidden" name="action" value="{{ action }}">
<input type="hidden" name="limit" value="{{ limit }}"><input type="hidden" name="token" value="{{ once }}">
<div class="actions"><button class="{{ 'danger solid' if red else 'primary' }}" type="submit">{{ button }}</button>
<a href="/admin/people/{{ uid }}">Cancel</a></div></form></main>{% endblock %}"""

WEEKS = """{% extends "base" %}{% block title %}Weeks · Lilibo admin{% endblock %}
{% block body %}<main><header><a class="back" href="/admin">&#8249; Dashboard</a><div class="right">
<a href="/admin/people">People</a>
<form class="inline" method="post" action="/admin/logout"><input type="hidden" name="csrf" value="{{ csrf }}"><button class="link" type="submit">
Sign out</button></form></div></header>
<h1 class="title">Weekly totals</h1>
{% if data is none %}<p class="empty">Could not load this page.</p>{% else %}
<p class="sub">Weeks of seven days that end today. The team's own accounts are left out.</p>
<h2 class="sec">New people per week</h2>
<div class="wk">{% for r in data.rows %}<div><b>{{ r.new }}</b><i style="height:{{ r.new_h }}px"></i><span>{{ r.start }}</span></div>{% endfor %}</div>
<h2 class="sec">Active people per week</h2>
<div class="wk">{% for r in data.rows %}<div><b>{{ r.active }}</b><i style="height:{{ r.active_h }}px"></i><span>{{ r.start }}</span></div>{% endfor %}</div>
<h2 class="sec">Back after 7 days: {{ data.back }}</h2>
<p class="hint">Of {{ data.eligible }} people whose first week after joining is over, the share that practised in it.</p>
<div class="scroll"><table><caption>People by the week they joined</caption>
<tr><th scope="col">Joined</th><th scope="col">People</th><th scope="col">Week 1</th>
<th scope="col">Week 2</th><th scope="col">Week 3</th></tr>
{% for r in data.rows %}<tr><th scope="row">{{ r.start }}</th><td>{{ r.people }}</td>
<td>{{ r.back[0] }}</td><td>{{ r.back[1] }}</td><td>{{ r.back[2] }}</td></tr>{% endfor %}</table></div>
<div class="actions"><a class="ghostlink" href="/admin/weeks.csv">Download CSV (numbers only)</a></div>
{% endif %}</main>{% endblock %}"""

NOTFOUND = """{% extends "base" %}{% block title %}Not found{% endblock %}{% block body %}
<main><header><a class="back" href="/admin/people">&#8249; People</a></header>
<h1 class="title">Not found</h1><p class="empty">There is no such person.</p></main>{% endblock %}"""

NEWPERSON = """{% extends "base" %}{% block title %}Add person · Lilibo admin{% endblock %}
{% block body %}<main class="formpage"><header><a class="back" href="/admin/people">&#8249; People</a></header>
<h1 class="title">Add person</h1>
<p class="sub">You get a link and a QR code to send them. Nothing is sent from here.</p>
<form method="post" action="/admin/people/new"><input type="hidden" name="csrf" value="{{ csrf }}">
<label for="name">Name</label>
<input type="text" id="name" name="name" value="{{ person }}" maxlength="80" autocomplete="off"
required>
<label for="limit">Daily limit (optional)</label>
<input type="text" id="limit" name="limit" value="{{ limit }}" inputmode="numeric"
placeholder="usual limit" autocomplete="off">
<p class="hint">Turns a day. Leave it empty to use the usual limit.</p>
{% if error %}<p class="error" role="alert">{{ error }}</p>{% endif %}
<div class="actions"><button class="primary" type="submit">Make invite</button>
<a href="/admin/people">Cancel</a></div></form></main>{% endblock %}"""

CONFIRMPERSON = """{% extends "base" %}{% block title %}Confirm · Lilibo admin{% endblock %}
{% block body %}<main class="formpage"><header><a class="back" href="/admin/people/new">&#8249; Back</a></header>
<h1 class="title">Make an invite for {{ person }}?</h1>
<p class="sub">This adds {{ person }} as a new person{% if limit %} with a limit of {{ limit }}
turns a day{% endif %}. The invite works once and stops after {{ days }} days. The code is shown
once, on the next page.</p>
<form method="post" action="/admin/people/new/confirm">
<input type="hidden" name="csrf" value="{{ csrf }}"><input type="hidden" name="name"
value="{{ person }}"><input type="hidden" name="limit" value="{{ limit or '' }}">
<input type="hidden" name="token" value="{{ once }}">
<div class="actions"><button class="primary" type="submit">Make invite for {{ person }}</button>
<a href="/admin/people">Cancel</a></div></form></main>{% endblock %}"""

INVITE = """{% extends "base" %}{% block title %}Invite · Lilibo admin{% endblock %}
{% block body %}<main class="formpage"><header><a class="back" href="/admin/people">&#8249; People</a></header>
<h1 class="title">Invite for {{ person }}</h1>
<p class="sub">Shown once. Works once, for {{ days }} days.</p>
{% if qr %}<img class="qr" src="{{ qr }}" alt="QR code for the invite">{% endif %}
<p class="codebig" id="code">{{ code }}</p>
{% if link %}<textarea class="copybox" id="link" readonly rows="2">{{ link }}</textarea>
<div class="actions"><button class="ghost" type="button" data-copy="link" data-done="Link copied">
Copy link</button>
<button class="ghost" type="button" data-copy="email" data-done="Email text copied">
Copy email text</button>
<button class="ghost" type="button" data-copy="code" data-done="Code copied">Copy code</button></div>
<h2 class="sec">Email text</h2>
<textarea class="copybox" id="email" readonly rows="16">{{ email }}</textarea>
<p class="hint">Paste it into your own mail app. This page does not send mail.</p>
{% else %}<p class="error">PUBLIC_URL is not set, so there is no link or QR code. Send the code
above and the server address by hand, or set PUBLIC_URL and make a new invite.</p>
<div class="actions"><button class="ghost" type="button" data-copy="code" data-done="Code copied">
Copy code</button></div>{% endif %}
<p class="note">When you leave this page the code is gone.</p>
<div class="actions"><a class="primary" href="/admin/people">Done</a></div>
<script src="/admin/copy.js"></script></main>{% endblock %}"""

INVITEGONE = """{% extends "base" %}{% block title %}Invite · Lilibo admin{% endblock %}
{% block body %}<main class="formpage"><header><a class="back" href="/admin/people">&#8249; People</a></header>
<h1 class="title">That invite was already made</h1>
<p class="sub">A code is shown only once, so it cannot be shown again. This page also shows
if the server restarted before you tapped. Look in People: if the person is there, add them
again; if not, add them now.</p><div class="actions"><a class="primary" href="/admin/people/new">Add person</a>
</div></main>{% endblock %}"""

FORBIDDEN = """{% extends "base" %}{% block title %}Please reload{% endblock %}{% block body %}
<main><header><a class="back" href="/admin">&#8249; Dashboard</a></header>
<h1 class="title">That did not work</h1>
<p class="empty">The page was open too long or came from another place. Go back to the
dashboard and try again.</p></main>{% endblock %}"""

env = Environment(
    loader=DictLoader(
        {
            "base": BASE,
            "login": LOGIN,
            "dashboard": DASHBOARD,
            "parts": PARTS,
            "people": PEOPLE,
            "person": PERSON,
            "notfound": NOTFOUND,
            "forbidden": FORBIDDEN,
            "newperson": NEWPERSON,
            "weeks": WEEKS,
            "confirmperson": CONFIRMPERSON,
            "confirmaction": CONFIRMACTION,
            "invite": INVITE,
            "invitegone": INVITEGONE,
        }
    ),
    autoescape=True,
)


def render(name: str, **context: object) -> str:
    return env.get_template(name).render(css=CSS, **context)
