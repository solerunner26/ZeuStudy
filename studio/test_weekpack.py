"""python studio/test_weekpack.py    Breaks the saved packs on purpose and checks that each fault is caught."""
import copy
import json
import subprocess
import sys
import tempfile
import unittest
from argparse import Namespace
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import weekpack as w

ONE, TWO = w.PACKS / "wk01-monuments", w.PACKS / "wk02-percentages"


class Packs(unittest.TestCase):
    def setUp(self):
        self.job, self.res = w.read(ONE / "job.json"), w.read(ONE / "results.json")

    def problems(self):
        return " | ".join(w.compile_pack(self.job, self.res)[1]["problems"])

    def test_both_saved_packs_are_clean_and_repeatable(self):
        for d in (ONE, TWO):
            job, res = w.read(d / "job.json"), w.read(d / "results.json")
            units, report = w.compile_pack(job, res)
            self.assertEqual(report["problems"], [])
            self.assertEqual(units, w.read(d / "pack.json")["units"])
            self.assertTrue(all(30 <= u["day"]["minutes"] <= 60 for u in units))

    def test_invented_quote(self):
        self.res["days"][0]["entities"][0]["facts"]["state"][3] = "in the state of Uttar Pradesh since 1950"
        self.assertIn("is not on page", self.problems())

    def test_quote_about_another_monument(self):
        e = self.res["days"][0]["entities"]
        e[0]["facts"]["state"][3] = e[2]["facts"]["known"][3]
        self.assertIn("is not about", self.problems())

    def test_page_outside_the_day(self):
        self.res["days"][0]["idea_src"][0][0] = 5
        self.assertIn("not part of this day", self.problems())

    def test_wrong_year(self):
        self.res["days"][0]["entities"][0]["facts"]["unesco"][0] = "1985"
        self.assertIn("1985 is not in the quoted line", self.problems())

    def test_moved_pin(self):
        self.res["days"][0]["activity"]["targets"][0]["x"] += 1.5
        self.assertIn("is not in the quoted line", self.problems())

    def test_missing_day(self):
        self.res["days"].pop()
        self.assertIn("day 7 is missing", self.problems())

    def test_hindi_number_mismatch(self):
        self.res["days"][1]["example"][0][1] += " 999"
        self.assertIn("numbers differ", self.problems())

    def test_half_written_day(self):
        self.res["days"][2] = {"day": 3, "fake": True}
        self.assertIn("day 3: malformed", self.problems())

    def test_maths_options_must_differ(self):
        job, res = w.read(TWO / "job.json"), w.read(TWO / "results.json")
        res["days"][0]["templates"][0]["wrong"][0] = "a*b/100"
        self.assertIn("options repeat", " | ".join(w.compile_pack(job, res)[1]["problems"]))

    def test_copied_source_text_is_caught(self):
        job, res = w.read(TWO / "job.json"), w.read(TWO / "results.json")
        words = job["pages"]["65"]["text"].split()
        res["days"][0]["idea"][0] = " ".join(words[:120])[:900]
        self.assertIn("copies source wording", " | ".join(w.compile_pack(job, res)[1]["problems"]))

    def test_source_we_do_not_own_never_leaves_or_is_quoted(self):
        with self.assertRaises(SystemExit) as e:
            w.export(Namespace(id="wk02-percentages"))
        self.assertIn("Refused", str(e.exception))
        self.assertNotIn("Read this line again", (TWO / "pack.json").read_text(encoding="utf8"))

    def test_server_refuses_broken_activity(self):
        u = w.read(ONE / "pack.json")["units"][0]
        faults = [("board kind", lambda a: a["board"].update(kind="globe")), ("outside the board", lambda a: a["targets"][0].update(x=500)),
                  ("3 to 8", lambda a: a.update(targets=a["targets"][:2])), ("type", lambda a: a.update(type="script")),
                  ("label and clue", lambda a: a["targets"][0]["hi"].update(label=""))]
        units = [u]
        for _, f in faults:
            x = copy.deepcopy(u)
            f(x["activity"])
            units.append(x)
        got = w.server_gate(units)
        self.assertEqual(got[0], [])
        for (words, _), p in zip(faults, got[1:]):
            self.assertIn(words, " | ".join(p))

    def test_batch_script_resumes_and_its_fake_output_is_refused(self):
        with tempfile.TemporaryDirectory() as t:
            out = Path(t) / "results.json"
            cmd = [sys.executable, str(w.HERE / "kaggle/batch_generate.py"), "--job", str(ONE / "job.json"), "--out", str(out), "--fake"]
            subprocess.run(cmd, check=True, capture_output=True)
            part = json.loads(out.read_text(encoding="utf8"))
            part["days"] = part["days"][:3]
            out.write_text(json.dumps(part), encoding="utf8")
            log = subprocess.run(cmd, check=True, capture_output=True, text=True).stdout
            self.assertNotIn("day 3 saved", log)
            self.assertIn("7 of 7 days", log)
            self.res = json.loads(out.read_text(encoding="utf8"))
            self.assertIn("malformed", self.problems())

    def test_day_files_from_any_ai_tool(self):
        text = (w.HERE / "samples/day-example.json").read_text(encoding="utf8")
        fence = "`" * 3
        with tempfile.TemporaryDirectory() as t:
            (Path(t) / "day1.json").write_text(f"Here is Day 1:\n{fence}json\n{text}\n{fence}\n", encoding="utf8")
            (Path(t) / "plan.txt").write_text("DAYS: 1,2,3,4,5,6,7", encoding="utf8")
            got = w.day_files(t, "wk01-monuments")
        units, report = w.compile_pack(self.job, got)
        self.assertEqual(report["problems"], [f"day {n} is missing" for n in range(2, 8)])
        u = units[0]
        self.assertEqual((len(u["questions"]), len(u["cards"]), len(u["truths"]), len(u["pairs"])), (16, 12, 8, 6))
        self.assertTrue(30 <= u["day"]["minutes"] <= 60)
        self.assertEqual(w.server_gate(units), [[]])
        day = got["days"][0]
        day["questions"][0]["calc"] = "2*3"
        day["truths"][0]["src"][1] = "The Taj Mahal stands in Delhi"
        day["terms"][0][2][0] = 5
        p = " | ".join(w.compile_pack(self.job, got)[1]["problems"])
        for words in ("is not 2*3", "true/false 1", "term 1: page 5"):
            self.assertIn(words, p)

    def test_map_pin_without_coordinates_is_flagged_and_activity_is_optional(self):
        a = self.res["days"][0]["activity"]["targets"][0]
        a.update(approx=True, label=["Taj Mahal", "ताजमहल"], src=[1, "The Taj Mahal stands in Agra"])
        del self.res["days"][1]["activity"]
        units, report = w.compile_pack(self.job, self.res)
        self.assertEqual(report["problems"], [])
        self.assertIn("is Taj Mahal in the right spot", " ".join(report["look_at"]))
        self.assertIn("day 2: no map", " ".join(report["look_at"]))
        self.assertEqual(w.server_gate(units), [[]] * 7)
        w.review_page(self.job, self.res, units, {**report, "generator": "test"})


if __name__ == "__main__":
    unittest.main()
