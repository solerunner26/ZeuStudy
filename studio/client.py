"""Minimal client for the ZeuStudy cloud studio API (stdlib only)."""
import json
import os
import urllib.error
import urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent


def load_env():
    env = {}
    f = HERE / ".studio.env"
    if f.is_file():
        for line in f.read_text(encoding="utf8").splitlines():
            if "=" in line and not line.lstrip().startswith("#"):
                k, v = line.split("=", 1)
                env[k.strip()] = v.strip()
    env.update({k: v for k, v in os.environ.items() if k.startswith("ZEUSTUDY_")})
    return env


class Cloud:
    def __init__(self):
        env = load_env()
        self.base = env.get("ZEUSTUDY_API", "").rstrip("/")
        self.key = env.get("ZEUSTUDY_STUDIO_KEY", "")
        if not self.base or not self.key:
            raise SystemExit("Missing studio/.studio.env. Run `npm run setup` in cloud/ first.")

    def call(self, path, body=None, timeout=60):
        data = None if body is None else json.dumps(body, ensure_ascii=False).encode("utf8")
        req = urllib.request.Request(self.base + path, data=data, method="GET" if body is None else "POST",
                                     headers={"authorization": "Bearer " + self.key,
                                              "content-type": "application/json"})
        try:
            with urllib.request.urlopen(req, timeout=timeout) as r:
                return json.loads(r.read().decode("utf8"))
        except urllib.error.HTTPError as e:
            detail = e.read().decode("utf8", "replace")
            try:
                detail = json.loads(detail).get("error", detail)
            except ValueError:
                pass
            raise RuntimeError(f"{e.code}: {detail}") from None

    def catalog(self):
        return self.call("/studio/catalog")

    def job(self, job_id, label, state, detail="", source=None):
        try:
            self.call("/studio/jobs", {"id": job_id, "label": label[:160], "state": state, "detail": detail[:1000],
                                       "source": source})
        except Exception:
            pass  # Progress reporting must never stop the pipeline.
