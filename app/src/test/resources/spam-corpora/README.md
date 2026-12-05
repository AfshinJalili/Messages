# Spam-filter evaluation corpora

These fixtures are used by host-JVM tests. `MustNotFlagTest` reads the vendored
`must-not-flag.json` and needs no network. `SpamFilterAccuracyTest` reads the
labeled public corpora, which are **downloaded at test time** into the cache and
checksum-verified — they are not committed to this repository.

## Must-not-flag (vendored)

`must-not-flag.json` is project-authored OTP, bank, and receipt templates
(including the mandatory `لغو11` line), plus a friend concert invite with no
link. Every row must not score `BLOCK` (OTP/bank stay `ALLOW`; the invite may
be `NO_VERDICT`). The last rows are synthetic one-time codes that also carry
promo words, emojis and links: PSSC masks every digit as `&number`, so only
these rows show the code exemption working. A row's `sender` only names it in
a failure: the filter reads the body alone. No invented emoji-ham fixtures —
real ham protection is `must-not-flag.json` plus PSSC/UCI ham. No private
inbox text.

## PSSC v0.3 — Persian SMS Spam Collection

- Authors: Salari & Shayegan, 2023
- DOI: https://doi.org/10.5281/zenodo.7832188
- Zenodo record: https://zenodo.org/records/7832188
- File: `PSSCv0.3.sqlite3` (md5 `bd7f112cff47d5930085336276cd1aa7`)
- Citation: Salari & Shayegan (2023), Persian SMS Spam Collection (PSSC) v0.3.

Downloaded from Zenodo on each test run (cached). The test fails clearly if
the md5 does not match. Do not vendor the SQLite file into the repo.

PSSC masks links (`&link`), emojis (`&emoji`) and digits (`&number`).
`SpamCorpora` writes a link back in place of `&link` and a two-digit number in
place of `&number` (never long enough to be a one-time code), and drops
`&emoji`, on spam and ham alike. PSSC never exercises promo emojis or one-time
codes.

License: CC BY-NC-SA 4.0. The on-device model's weights are fitted partly on
this corpus.

## UCI SMS Spam Collection v.1

- Authors: Almeida & Hidalgo, 2011
- DOI: https://doi.org/10.24432/C5CC84
- License: CC BY 4.0 (UCI page); keep the authors' bundled `readme` terms in mind
- Zip: https://archive.ics.uci.edu/static/public/228/sms+spam+collection.zip
  (sha256 `1587ea43e58e82b14ff1f5425c88e17f8496bfcdb67a583dbff9eefaf9963ce3`)

English supplement. The filter is Persian-keyword-first; English recall is not
a merge gate. Downloaded and checksum-verified at test time (cached).

## Mahdiyar Persian SMS Spam Dataset

- Repository: https://github.com/MahdiyarGHD/sms-spam-dataset (also used to
  train the Gheychi SMS app's model)
- File: `data.json` at commit `55769357ce2cf9af3da4bf7988e9d8b0720d7566`
  (sha256 `d764da125dd6d4fc9951f9707756a94fa2a2f9b7f8a99103b689ab68dd055a4c`)
- 7,612 Persian messages: ads, scams and nuisance SMS (label 1) and ordinary
  messages (label 0). Collected "for research purposes"; the repository states
  no license.

Masks are read back as text of the same kind (`SpamCorpora.MAHDIYAR_MASKS`):
numbers, links, phone numbers, USSD codes, dates and times. Masked names and
English runs are dropped.

## Training the on-device model

`app/src/main/resources/spam_model.tsv` is fitted from these corpora plus the
local personal set, never committed (see `tools/train_spam_model.py`):

```sh
PERSONAL_SMS_EVAL=~/.cache/afsh-messages/personal_eval_v2.jsonl \
SPAM_MODEL_FEATURES=~/.cache/afsh-messages/spam_model_features.jsonl \
  ./gradlew :app:testDebugUnitTest --tests '*SpamModelFeatureExport'
uv run tools/train_spam_model.py ~/.cache/afsh-messages/spam_model_features.jsonl
```

The script prints 5-fold cross-validated scores, grouped by sender or template.
A word, word pair or link site only ships if a public corpus has it too, so no
string seen only in the personal set lands in the repository.
`SpamFilterAccuracyTest.modelHoldsOnlyPublicStrings` checks that.

`personal_eval_v2.jsonl` is `personal_eval.jsonl` with the 993 rows where the
filter or a model disagreed with the label re-labeled blind (body and sender
only), with the rubric in `tools/sms_spam_eval.py`. 577 labels or categories
changed, mostly ads, surveys and broadcasts that were marked ham.
