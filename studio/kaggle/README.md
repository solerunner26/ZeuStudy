# Batch generation on a free GPU

Status: the script's job handling was tested here without a model (`--fake`). It has **not** been run on a real GPU.

## Read first: Kaggle's terms

Checked on 20 Dec 2026. [Kaggle's terms](https://www.kaggle.com/terms) allow only your "own internal, personal,
non-commercial use", not work for other people, and you need the rights to everything you upload.
Making packs for students does not clearly fit. Use Kaggle only for your own experiments with PDFs you own,
unless Kaggle tells you in writing that your use is fine.

## Run (you do the upload, nothing here uploads by itself)

1. `python studio/weekpack.py export PACK` makes `studio/weekpacks/PACK/gpu-batch/`. It refuses a source marked `reference` or `licensed`.
2. Create a **private** dataset from `job.json` and a **private** notebook from `batch_generate.py`. Turn on GPU T4 x2 and internet.
3. Use Save & Run All. If it stops early, put `results.json` next to the script and run again; finished days are skipped.
4. Download `results.json`, then run `python studio/weekpack.py import PACK results.json` and `python studio/weekpack.py build PACK`.

## If the GPU is not available

`results.json` can come from anything that follows the contract inside `job.json`:

| Runner | Cost | Notes |
|---|---|---|
| A Claude session in this folder | Within your plan | How both demo packs were written |
| Gemini API free tier | Free, needs your key | Free-tier input may be read by people and used to improve products; only for PDFs you own |
| Google Colab | Free, not guaranteed | Same script; limits change and are not published |
| Kaggle | Free weekly GPU hours | Personal use only, see above |

Keep one checked pack ahead. Then a missing GPU never reaches students: `python studio/weekpack.py status` shows the buffer.
