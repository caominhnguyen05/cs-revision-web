# 3. Generate paper migrations from a CSV file

[Product spec](../specs/2027-01-02-publishing.md) · [Previous](2027-01-02-search.md) · [Release sequence](2027-01-02-roadmap.md)

**Low difficulty, later.** Start when adding papers by hand becomes a nuisance. It needs `paper.max_mark` from the [attempts plan](2027-01-02-attempts.md).

An earlier draft published directly to the database with its own program, database role and replay of past files. For a few papers a year that was too much, and it gave the catalogue two sources. A generator keeps the useful checks and leaves Flyway as the only source.

## P1. Write the generator

- [ ] Add one Node script, run from `frontend/`, because the link rules are already in `lib/paper-utils.ts`. Reuse `isPaperId`, `paperFiles` and the URL builders instead of copying them. Node 22 can load that TypeScript file directly. Add no dependency.
- [ ] Accept exactly two columns. Reject quotes, extra columns, blank rows, repeated IDs and an empty file, with row numbers.
- [ ] Match IDs strictly: components 1–2 for 0478 and 1–4 for 9618, variants 1–3. `isPaperId` checks only the general shape.
- [ ] Find existing IDs by reading the migration files, so no database is needed.
- [ ] Request the start of each PDF, with a timeout and only a few requests at once. Follow HTTPS redirects that stay on the same site. Accept the file only if it begins with `%PDF`.
- [ ] Write `V<next>__add_<series>_papers.sql` with one `INSERT`, in ID order. Values are safe to write into the SQL because every one has passed a strict format check. Never overwrite a file.

## P2. Test and document

- [ ] Unit-test the parsing, the ID rules, duplicates and the generated SQL. Test the link check against a local server: a PDF, a web page with status 200, a 404, a redirect and a timeout. CI must not contact the PDF site.
- [ ] Generate a migration for made-up rows, apply it to an empty local database with Flyway and compare the rows. Do not commit it.
- [ ] Describe the steps in the [migration guide](../database-migrations.md): write the CSV, run the script, review the SQL, update the catalogue baselines, open a pull request, migrate production.
- [ ] Run the [shared checks](2027-01-02-roadmap.md).
