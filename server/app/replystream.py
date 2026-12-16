"""Reads the `reply` text out of Claude's JSON answer while it is still being written.

The tutor answers with `{"reply": "...", "corrections": [...]}`. The reply is the first
field, so its words arrive first. `ReplyFieldReader` takes the raw text chunks as they
stream in and hands back the reply's characters as soon as they are complete, so the
server can speak the first sentence while the corrections are still being written
(ADR 0005, phase 2). It only decodes; the finished answer is still validated against the
schema as a whole, and that validated reply is the one that is saved.
"""

import re
from dataclasses import dataclass

_REPLY_KEY = re.compile(r'"reply"\s*:\s*"')
_SIMPLE_ESCAPES = {
    '"': '"',
    "\\": "\\",
    "/": "/",
    "b": "\b",
    "f": "\f",
    "n": "\n",
    "r": "\r",
    "t": "\t",
}


@dataclass(frozen=True)
class ReplyEnd:
    """Marks that the reply text is complete (its closing quote arrived), before the rest."""


class ReplyFieldReader:
    """Feed it raw JSON text; it returns the newly finished characters of the reply."""

    def __init__(self) -> None:
        self._raw = ""  # text not used yet: the key search, or an unfinished escape
        self._inside = False
        self._pending_high: str | None = None  # a high surrogate waiting for its pair
        self.done = False  # the reply's closing quote has been seen

    def feed(self, chunk: str) -> str:
        if self.done:
            return ""
        self._raw += chunk
        if not self._inside:
            found = _REPLY_KEY.search(self._raw)
            if found is None:
                # Keep only what could still be the start of the key.
                self._raw = self._raw[-16:]
                return ""
            self._raw = self._raw[found.end() :]
            self._inside = True
        return self._decode()

    def _decode(self) -> str:
        out: list[str] = []
        raw = self._raw
        i = 0
        while i < len(raw):
            ch = raw[i]
            if ch == '"':
                self.done = True
                i += 1
                break
            if ch != "\\":
                out.append(ch)
                i += 1
                continue
            if i + 1 >= len(raw):
                break  # the escape is cut off: wait for more text
            code = raw[i + 1]
            if code == "u":
                if i + 6 > len(raw):
                    break
                try:
                    value = int(raw[i + 2 : i + 6], 16)
                except ValueError:
                    value = 0xFFFD
                i += 6
                char = self._unicode(value)
                if char:
                    out.append(char)
                continue
            out.append(_SIMPLE_ESCAPES.get(code, code))
            i += 2
        self._raw = "" if self.done else raw[i:]
        return "".join(out)

    def _unicode(self, value: int) -> str:
        """One \\uXXXX escape; characters outside the basic plane come as two of them."""
        if 0xD800 <= value < 0xDC00:
            self._pending_high = chr(value)
            return ""
        if 0xDC00 <= value < 0xE000:
            high, self._pending_high = self._pending_high, None
            if high is None:
                return "�"
            return (high + chr(value)).encode("utf-16", "surrogatepass").decode("utf-16")
        return chr(value)
