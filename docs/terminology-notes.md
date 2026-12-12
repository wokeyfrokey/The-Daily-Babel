# Terminology Note: Incremental-Learning References

Daily Babel's progression model — short guided steps, gradually increasing
difficulty, mastery-based advancement, spaced reinforcement, and self-paced
practice — was originally discussed internally using "Kumon" as a shorthand
for those widely known incremental-learning principles. The term appeared in
early prompts, specifications, and identifiers (for example the `KumonStage`
enum and the persisted `kumon_stage` column).

That shorthand described pedagogical inspiration only. Daily Babel is an
independent project and is **not** affiliated with, endorsed by, sponsored by,
or developed in partnership with Kumon. It does not reproduce Kumon's
instructional materials or branding, and it makes no claim over Kumon's
methodology.

The user-facing application, source identifiers, and development specifications
now use neutral terms such as *incremental learning*, *mastery-based
progression*, *guided practice*, *adaptive difficulty*, and *spaced
reinforcement*.

One reference remains, deliberately: the physical SQLite column
`player_srs_state.kumon_stage`. It is a persisted database identifier frozen by
the M1 contract tag (`v0.1-contract-freeze`); renaming it would require a schema
migration and a new contract freeze, which is out of scope for a terminology
cleanup. Kotlin code exposes the value as `SrsSchedule.masteryStage` /
`MasteryStage`.
