# Catalogue import and publishing

Proposed third release • [Implementation plan](../plans/2027-01-02-publishing.md)

A maintainer reviews a small CSV change in Git, previews its effect on a named database and explicitly publishes the reviewed batch. Students see new papers in browse and search and can record attempts against the correct maximum. No admin website or new hosted service is required.

## Author a batch

Use UTF-8 CSV with the exact header below. The second line illustrates the shape only. Replace the placeholder with the verified positive whole-number maximum before preview.

    paper_id,max_mark
    9618_s24_qp_12,<verified maximum>

Each row describes a question paper. Derive the qualification, year, season, component and variant from its ID. For the example those are A-Level, 2024, May/June, 1 and 2. Derive both PDF links using the site's conventions. Verify every raw maximum against the matching Cambridge grade threshold table and include the source and page in the review. An open PDF alone proves nothing about the maximum.

## Preview before writing

Preview is read-only. Show the target database label, input digest, row number, ID, maximum, derived fields, both link outcomes and one classification per row. Report totals and actionable errors.

| Classification | Meaning |
|---|---|
| New | Valid, both links checked, no matching ID or occupied metadata key |
| Unchanged | Existing ID, all metadata and maximum identical, both links checked |
| Invalid | Malformed input, duplicate within the file, unsupported code, nonpositive maximum, conflicting metadata or maximum, or a failed link check |

Check both question paper and mark scheme for every parseable supported paper, including unchanged papers. Distinguish a missing file from a timeout or temporary provider failure. Either blocks publication until a successful preview. Missing rows in a batch have no effect on existing papers.

## Publish deliberately

- Require an explicit publish command tied to the previewed file and target. Refuse changed inputs or an unexpected database change and explain how to preview again.
- A single invalid row blocks the entire batch. A database error leaves no partial inserts. Publishing an identical batch again adds zero papers and changes no existing row.
- Existing papers, marks, links, progress and attempts cannot be overwritten or removed by this command. Corrections need separate review, including the impact on recorded percentages.
- Report inserted and unchanged counts after commit. On a lost connection with an uncertain commit, preview again to reconcile the actual state. Search sees committed rows on the next uncached request. Browse can lag by the catalogue cache interval (currently five minutes) and revalidation.
- A maintainer uses a separate restricted database login. The web API keeps read-only access to papers. A Git merge, application startup or preview never publishes to production.

## Change to the current rule

Until the importer passes its release checks, keep adding papers with reviewed Flyway migrations including max_mark. At cutover freeze that historical catalogue in place. Flyway continues to own the schema, old seed data and exceptional reviewed repairs. Routine additions after cutover use immutable reviewed CSV batches and the publisher. A fresh environment runs Flyway and replays published batches. Never add the same new paper through both workflows.
