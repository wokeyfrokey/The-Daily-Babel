# Colab factory exports

`04_full_jlpt_colab_factory.ipynb` writes its reviewable hand-off artifacts here
when the factory is run from Google Colab (the notebook copies the files after
step 6). Everything in this folder is generated and reproducible from the
official bulk dumps; nothing here is authored text.

Expected files after a full run:

| File | Contents |
| --- | --- |
| `full_jlpt_manifest.json` | Edition/block/per-tier counts, benchmark count, constraint flags |
| `candidate_blocks.jsonl` | Curated blocks (N5 frozen + N4–N1) with typed Contract A payloads |
| `attribution.jsonl` | Data-source attribution ledger (no grammar rows; the verifier owns those) |
| `licenses.json` | Copy of the commercial release manifest |
| `release_summary.txt` | Console summary of `build_verified_db.py --commercial` |

The notebook never pre-approves rows. `approve_release_audit.py` is the only
producer of `verifier/packs/ja/audit_sheets/approved/` and
`build_verified_db.py` is the only producer of `release_db/`.
