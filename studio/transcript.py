"""YouTube video -> plain transcript text, for the local agents to teach from.

The idea comes from obra/Youtube2Webpage (captions -> readable page), trimmed to what the agents need:
captions only, no video download and no screenshots. Uses yt-dlp (pip install yt-dlp).

  python studio/transcript.py URL        prints title, language and the first part of the transcript

The transcript is a reference for coverage, exactly like PDF pages: lessons are written fresh, never copied,
and the student watches the original video inside the app.
"""
import html
import re
import sys
import tempfile
from pathlib import Path

ID_RE = re.compile(r"^[A-Za-z0-9_-]{11}$")
HOSTS = {"youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "youtu.be", "www.youtube-nocookie.com",
         "youtube-nocookie.com"}
# Preferred caption tracks: human Hindi/English first, then auto captions in the same order.
LANGS = ["hi", "en", "en-IN", "en-US", "en-GB"]


def video_id(url: str):
    """Returns the 11-character id for watch, youtu.be, shorts, live and embed links, else None. Rejects look-alike hosts."""
    from urllib.parse import parse_qs, urlparse
    s = (url or "").strip()
    if ID_RE.match(s):
        return s
    if "://" not in s:
        s = "https://" + s
    u = urlparse(s)
    if u.scheme not in ("http", "https") or (u.hostname or "").lower() not in HOSTS:
        return None
    if u.hostname.lower() == "youtu.be":
        cand = u.path.strip("/").split("/")[0]
    else:
        parts = [p for p in u.path.split("/") if p]
        if parts and parts[0] in ("shorts", "live", "embed", "v") and len(parts) > 1:
            cand = parts[1]
        else:
            cand = (parse_qs(u.query).get("v") or [""])[0]
    return cand if ID_RE.match(cand or "") else None


def vtt_to_text(vtt: str) -> str:
    """Caption file -> deduplicated plain text. Auto captions repeat each line while it scrolls; keep each once."""
    out, last = [], ""
    for line in vtt.splitlines():
        line = line.strip()
        if not line or line == "WEBVTT" or "-->" in line or line.isdigit() or re.match(r"^(Kind|Language|NOTE|STYLE)\b", line):
            continue
        line = html.unescape(re.sub(r"<[^>]+>", "", line)).strip()
        line = re.sub(r"\[(Music|Applause|संगीत|Laughter)\]", "", line, flags=re.I).strip()
        if not line or line == last or (out and out[-1].endswith(line)):
            continue
        # Rolling captions: the new line often starts with the previous one.
        if last and line.startswith(last):
            line = line[len(last):].strip()
            if not line:
                continue
        out.append(line)
        last = line
    text = " ".join(out)
    return re.sub(r"\s+", " ", text).strip()


def _pick_track(info):
    subs, auto = info.get("subtitles") or {}, info.get("automatic_captions") or {}
    orig = (info.get("language") or "").split("-")[0]
    order = ([orig] if orig else []) + LANGS
    for table, kind in ((subs, "manual"), (auto, "auto")):
        for lang in order:
            # Auto captions also offer machine translations ("hi-en"); only take the spoken-language track.
            if lang in table and (kind == "manual" or not orig or lang.split("-")[0] == orig):
                return lang, kind
    return None, None


def fetch_info(vid: str):
    """Full metadata for one video (no download)."""
    import yt_dlp
    with yt_dlp.YoutubeDL({"quiet": True, "no_warnings": True, "skip_download": True, "noplaylist": True}) as y:
        return y.extract_info(f"https://www.youtube.com/watch?v={vid}", download=False)


def fetch(url: str, max_chars: int = 60000):
    """Returns {id, url, title, channel, seconds, views, lang, kind, text}. Raises ValueError with a plain reason."""
    import yt_dlp
    vid = video_id(url)
    if not vid:
        raise ValueError("Not a YouTube video link.")
    watch = f"https://www.youtube.com/watch?v={vid}"
    base = {"quiet": True, "no_warnings": True, "noprogress": True, "skip_download": True, "noplaylist": True}
    with yt_dlp.YoutubeDL(base) as y:
        info = y.extract_info(watch, download=False)
    if info.get("is_live"):
        raise ValueError("Live streams have no finished captions yet.")
    lang, kind = _pick_track(info)
    meta = {"id": vid, "url": watch, "title": info.get("title") or "", "channel": info.get("channel") or info.get("uploader") or "",
            "seconds": int(info.get("duration") or 0), "views": int(info.get("view_count") or 0),
            "embeddable": info.get("playable_in_embed", True) is not False, "lang": lang, "kind": kind,
            "description": (info.get("description") or "")[:1500]}
    if not lang:
        raise ValueError("This video has no Hindi or English captions, so the agents cannot read it.")
    with tempfile.TemporaryDirectory() as tmp:
        opts = {**base, "writesubtitles": kind == "manual", "writeautomaticsub": kind == "auto", "subtitleslangs": [lang],
                "subtitlesformat": "vtt", "outtmpl": str(Path(tmp) / "%(id)s.%(ext)s")}
        with yt_dlp.YoutubeDL(opts) as y:
            y.download([watch])
        files = list(Path(tmp).glob("*.vtt"))
        if not files:
            raise ValueError("Captions could not be downloaded. Try again later.")
        text = vtt_to_text(files[0].read_text("utf8", errors="replace"))
    if len(text) < 300:
        raise ValueError("The captions are too short to teach from.")
    meta["text"] = text[:max_chars]
    return meta


def search(query: str, limit: int = 12):
    """Keyless YouTube search through yt-dlp. Returns [{id, title, channel, seconds, views}] (flat, fast)."""
    import yt_dlp
    with yt_dlp.YoutubeDL({"quiet": True, "no_warnings": True, "extract_flat": True, "skip_download": True}) as y:
        r = y.extract_info(f"ytsearch{limit}:{query}", download=False)
    out = []
    for e in r.get("entries") or []:
        if e and ID_RE.match(e.get("id") or ""):
            out.append({"id": e["id"], "title": e.get("title") or "", "channel": e.get("channel") or e.get("uploader") or "",
                        "seconds": int(e.get("duration") or 0), "views": int(e.get("view_count") or 0)})
    return out


if __name__ == "__main__":
    m = fetch(sys.argv[1])
    print(f"{m['title']} | {m['channel']} | {m['seconds']}s | {m['lang']} ({m['kind']}) | {len(m['text'])} chars")
    print(m["text"][:1200])
