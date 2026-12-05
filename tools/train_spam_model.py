#!/usr/bin/env python3
# /// script
# requires-python = ">=3.11"
# dependencies = ["numpy==2.5.5", "scipy==1.18.1", "scikit-learn==1.9.1"]
# ///
"""
Fits the on-device spam model (app/src/main/resources/spam_model.tsv).

Input is the JSONL that SpamModelFeatureExport writes: the features come from the app's own
SpamTextScorer.features, so this script never featurizes text and can't drift from the app.

    PERSONAL_SMS_EVAL=~/.cache/afsh-messages/personal_eval_v2.jsonl \
    SPAM_MODEL_FEATURES=~/.cache/afsh-messages/spam_model_features.jsonl \
      ./gradlew :app:testDebugUnitTest --tests '*SpamModelFeatureExport'
    uv run tools/train_spam_model.py ~/.cache/afsh-messages/spam_model_features.jsonl

What ships, and why:
- Logistic regression (L2) on binary features scaled by 1/sqrt(distinct features), as the app scores.
- Privacy: a word, word pair or link site gets a weight only if it also occurs in a public corpus,
  so no string that appears only in the personal set (a name, an address) is in the file. The
  personal set still shapes the weights of public words.
- Only features in at least MIN_DF messages, then the TOP_K largest weights, in millilogits.
- The threshold is the one with the best personal F1 at a personal false-positive rate no higher
  than --max-fpr, read from 5-fold cross-validation grouped by sender (personal) or template
  (public), so a near-copy is never on both sides of a split. The reported scores are those
  out-of-fold scores of the whole filter: the explicit rules, then the model on what they leave.
"""

from __future__ import annotations

import argparse
import collections
import json
import math
import sys
from pathlib import Path

import numpy as np
import scipy.sparse as sp
from sklearn.linear_model import LogisticRegression
from sklearn.model_selection import GroupKFold

PRIVATE_PREFIXES = ("w:", "b:", "h:")
SOURCES = ("personal", "pssc", "mahdiyar", "uci")


def load(path: Path) -> list[dict]:
    rows = [json.loads(line) for line in path.open(encoding="utf-8") if line.strip()]
    # A public template labeled both ways is noise: drop every copy.
    labels = collections.defaultdict(set)
    for r in rows:
        if r["src"] != "personal":
            labels[r["group"]].add(r["spam"])
    return [r for r in rows if r["src"] == "personal" or len(labels[r["group"]]) == 1]


def vocabulary(rows: list[dict], min_df: int) -> dict[str, int]:
    public = {f for r in rows if r["src"] != "personal" for f in r["features"]}
    df = collections.Counter(
        f for r in rows for f in r["features"] if not f.startswith(PRIVATE_PREFIXES) or f in public
    )
    return {f: i for i, f in enumerate(sorted(f for f, n in df.items() if n >= min_df))}


def matrix(rows: list[dict], vocab: dict[str, int]) -> sp.csr_matrix:
    indptr, indices, data = [0], [], []
    for r in rows:
        scale = 1.0 / math.sqrt(len(r["features"]))
        cols = sorted({vocab[f] for f in r["features"] if f in vocab})
        indices += cols
        data += [scale] * len(cols)
        indptr.append(len(indices))
    return sp.csr_matrix((data, indices, indptr), shape=(len(rows), len(vocab)))


def fit(X, y, c: float, top_k: int) -> tuple[np.ndarray, int]:
    """Millilogit weights (all but the TOP_K largest zeroed) and bias, as the app reads them."""
    m = LogisticRegression(C=c, solver="liblinear", max_iter=5000, random_state=0).fit(X, y)
    w = m.coef_[0].copy()
    if top_k and len(w) > top_k:
        w[np.argsort(-np.abs(w))[top_k:]] = 0.0
    return np.rint(w * 1000).astype(np.int64), int(round(m.intercept_[0] * 1000))


def counts(pred: np.ndarray, y: np.ndarray) -> dict:
    tp = int((pred & y).sum()); fp = int((pred & ~y).sum())
    fn = int((~pred & y).sum()); tn = int((~pred & ~y).sum())
    p = tp / max(tp + fp, 1); r = tp / max(tp + fn, 1)
    return dict(tp=tp, fp=fp, fn=fn, tn=tn, precision=p, recall=r,
                f1=2 * p * r / max(p + r, 1e-12), fpr=fp / max(fp + tn, 1))


def line(name: str, c: dict) -> str:
    return (f"  {name:9s} P={c['precision']*100:.1f}% R={c['recall']*100:.1f}% F1={c['f1']*100:.1f}% "
            f"FPR={c['fpr']*100:.2f}% (tp={c['tp']} fp={c['fp']} tn={c['tn']} fn={c['fn']})")


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("features", type=Path)
    ap.add_argument("--out", type=Path, default=Path("app/src/main/resources/spam_model.tsv"))
    ap.add_argument("--c", type=float, default=16.0)
    ap.add_argument("--min-df", type=int, default=3)
    ap.add_argument("--top-k", type=int, default=20000)
    ap.add_argument("--max-fpr", type=float, default=0.0021,
                    help="personal false-positive ceiling; 0.0021 is the rules-and-old-model filter on personal_eval_v2")
    ap.add_argument("--exclude", action="append", default=[], help="leave a source out of training")
    ap.add_argument("--report", type=Path, help="write the cross-validated scores as JSON")
    args = ap.parse_args()

    rows = [r for r in load(args.features) if r["src"] not in args.exclude]
    src = np.array([r["src"] for r in rows])
    if not (src == "personal").any():
        sys.exit("No personal rows: export with PERSONAL_SMS_EVAL set; the threshold is chosen on them.")
    y = np.array([r["spam"] for r in rows])
    groups = np.array([r["group"] for r in rows])
    allowed = np.array([r["rule"] == "ALLOW" for r in rows])
    ruled_spam = np.array([r["rule"] == "BLOCK" for r in rows])
    vocab = vocabulary(rows, args.min_df)
    X = matrix(rows, vocab)
    print(f"rows={len(rows)} " + " ".join(f"{s}={int((src == s).sum())}" for s in SOURCES) + f" features={len(vocab)}")

    score = np.zeros(len(rows))
    for train, test in GroupKFold(n_splits=5).split(X, y, groups):
        w, b = fit(X[train], y[train], args.c, args.top_k)
        score[test] = X[test] @ w + b

    personal = src == "personal"
    best = None
    for t in range(-1000, 4001, 25):
        c = counts(~allowed[personal] & (ruled_spam[personal] | (score[personal] >= t)), y[personal])
        if c["fpr"] <= args.max_fpr and (best is None or c["f1"] > best[1]["f1"]):
            best = (t, c)
    if best is None:
        sys.exit(f"No threshold keeps the personal false-positive rate under {args.max_fpr}")
    threshold = best[0]
    blocked = ~allowed & (ruled_spam | (score >= threshold))
    report = {s: counts(blocked[src == s], y[src == s]) for s in SOURCES if (src == s).any()}
    print(f"cross-validated filter, threshold={threshold} millilogits:")
    for s, c in report.items():
        print(line(s, c))

    w, b = fit(X, y, args.c, args.top_k)
    names = sorted(vocab, key=vocab.get)
    kept = sorted((names[i], int(w[i])) for i in np.flatnonzero(w))
    with args.out.open("w", encoding="utf-8", newline="\n") as f:
        f.write(f"{b}\t{threshold}\n")
        for name, weight in kept:
            f.write(f"{name}\t{weight}\n")
    print(f"wrote {args.out}: {len(kept)} weights, bias={b}, threshold={threshold}")
    if args.report:
        args.report.write_text(json.dumps(dict(threshold=threshold, scores=report), indent=2))


if __name__ == "__main__":
    main()
