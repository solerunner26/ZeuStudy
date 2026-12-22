"""Read a small page range from a local PDF. Text first, tables as rows, OCR only when a page has no text."""
import shutil
from pathlib import Path

try:
    import fitz  # PyMuPDF
except ImportError:  # pragma: no cover
    fitz = None


def page_count(pdf: Path) -> int:
    if fitz is None:
        raise RuntimeError("PyMuPDF is missing. Run: pip install -r studio/requirements.txt")
    with fitz.open(pdf) as doc:
        return doc.page_count


def outline(pdf: Path) -> list[tuple[str, int, int]]:
    """Top-level bookmarks as (title, first page, last page), 1-based. Empty when the PDF has no outline."""
    if fitz is None:
        raise RuntimeError("PyMuPDF is missing. Run: pip install -r studio/requirements.txt")
    with fitz.open(pdf) as doc:
        top = [(t, p) for level, t, p in doc.get_toc() if level == 1 and p > 0]
        out = []
        for i, (title, first) in enumerate(top):
            last = (top[i + 1][1] - 1) if i + 1 < len(top) else doc.page_count
            if last >= first:
                out.append((title, first, last))
        return out


def read_pages(pdf: Path, first: int, last: int, ocr_lang: str = "eng+hin") -> list[dict]:
    """Returns [{page, label, text, tables, ocr}] for 1-based pages first..last."""
    if fitz is None:
        raise RuntimeError("PyMuPDF is missing. Run: pip install -r studio/requirements.txt")
    out = []
    with fitz.open(pdf) as doc:
        for n in range(first - 1, min(last, doc.page_count)):
            page = doc[n]
            text = page.get_text("text", sort=True).strip()
            tables = []
            try:
                for t in page.find_tables().tables[:4]:
                    rows = [[(c or "").strip() for c in row] for row in t.extract()]
                    if rows:
                        tables.append(rows)
            except Exception:
                pass
            ocr = False
            if len(text) < 40 and shutil.which("tesseract"):
                try:
                    tp = page.get_textpage_ocr(language=ocr_lang, dpi=300, full=True)
                    text = page.get_text("text", textpage=tp, sort=True).strip()
                    ocr = True
                except Exception:
                    pass
            out.append({"page": n + 1, "label": page.get_label() or str(n + 1), "text": text, "tables": tables,
                        "ocr": ocr})
    return out


def as_prompt_text(pages: list[dict], limit: int = 7000) -> str:
    parts = []
    for p in pages:
        parts.append(f"[page {p['label']}]\n{p['text']}")
        for t in p["tables"]:
            parts.append("[table]\n" + "\n".join(" | ".join(r) for r in t))
    return "\n\n".join(parts)[:limit]
