"""Find the best embeddable YouTube video for a concept (one Hindi, one English).

Uses the official YouTube Data API v3 with a free API key (ZEUSTUDY_YT_KEY in studio/.studio.env).
Each concept costs about 202 quota units (2 searches + 1 details call); the free daily quota is 10,000.
Only embeddable, public, non-made-for-kids videos of 4-30 minutes whose title matches the concept are considered.
Ranking favours views, then like ratio. The owner can replace any choice in the CMS.
"""
import json
import math
import re
import urllib.parse
import urllib.request

from client import load_env

KEY = load_env().get("ZEUSTUDY_YT_KEY", "")
API = "https://www.googleapis.com/youtube/v3/"


def _get(path, params):
    params = {**params, "key": KEY}
    with urllib.request.urlopen(API + path + "?" + urllib.parse.urlencode(params), timeout=30) as r:
        return json.loads(r.read().decode("utf8"))


def _seconds(iso):
    m = re.fullmatch(r"PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?", iso or "")
    return 0 if not m else int(m[1] or 0) * 3600 + int(m[2] or 0) * 60 + int(m[3] or 0)


def _words(s):
    return {w for w in re.findall(r"[a-zऀ-ॿ]{3,}", s.lower())}


def find(concept, chapter, exam, lang):
    """Returns {id, title, channel, views, seconds} or None."""
    if not KEY:
        return None
    tail = "in Hindi" if lang == "hi" else "concept tricks"
    q = f"{concept} {chapter} {exam} {tail}"
    found = _get("search", {"part": "snippet", "q": q, "type": "video", "videoEmbeddable": "true", "videoSyndicated": "true",
                            "safeSearch": "strict", "regionCode": "IN", "relevanceLanguage": lang, "order": "relevance",
                            "maxResults": 15})
    ids = [i["id"]["videoId"] for i in found.get("items", [])]
    if not ids:
        return None
    details = _get("videos", {"part": "snippet,statistics,contentDetails,status", "id": ",".join(ids)})
    key = _words(concept) | _words(chapter)
    best, best_score = None, -1.0
    for v in details.get("items", []):
        st, sn, stats = v.get("status", {}), v["snippet"], v.get("statistics", {})
        secs = _seconds(v["contentDetails"].get("duration"))
        if not st.get("embeddable") or st.get("privacyStatus") != "public" or st.get("madeForKids"):
            continue
        if not 240 <= secs <= 1800 or not (_words(sn["title"]) & key):
            continue
        views = int(stats.get("viewCount", 0))
        likes = int(stats.get("likeCount", 0))
        score = math.log10(views + 1) + 2 * (likes / views if views else 0)
        if score > best_score:
            best_score = score
            best = {"id": v["id"], "title": sn["title"][:200], "channel": sn["channelTitle"][:120], "views": views, "seconds": secs}
    return best


def find_keyless(concept, chapter, exam, lang):
    """Same rules as find(), through yt-dlp search when there is no API key: most viewed matching 4-30 min video."""
    import transcript
    tail = "in Hindi" if lang == "hi" else "concept tricks"
    key = _words(concept) | _words(chapter)
    hits = [v for v in transcript.search(f"{concept} {chapter} {exam} {tail}", 15)
            if 240 <= v["seconds"] <= 1800 and _words(v["title"]) & key]
    for v in sorted(hits, key=lambda v: -v["views"])[:3]:
        try:
            info = transcript.fetch_info(v["id"])
        except Exception:
            continue
        if info.get("playable_in_embed", True) is not False and info.get("availability") in (None, "public"):
            return {"id": v["id"], "title": v["title"][:200], "channel": v["channel"][:120], "views": v["views"], "seconds": v["seconds"]}
    return None


def video_for(concept, chapter, exam):
    out = {}
    for lang in ("hi", "en"):
        try:
            v = find(concept, chapter, exam, lang) if KEY else find_keyless(concept, chapter, exam, lang)
        except Exception:
            v = None
        if v:
            out[lang] = v
    return out or None
