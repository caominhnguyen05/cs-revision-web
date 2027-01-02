# Adding papers from a CSV file

Planned for later, after attempts and search • [Implementation plan](../plans/2027-01-02-publishing.md)

Cambridge publishes a few new papers a year. Today each one is added by writing an `INSERT` in a Flyway migration by hand, and nothing checks the IDs, the maximum marks or the links. A small script should write that migration from a reviewed CSV file.

## Scope

Flyway stays the only way papers enter a database, so a new database always has the full catalogue. The script writes a file. It never connects to a database, and it needs no credentials, database role or server.

Not included: an admin page, a command that publishes directly to a database, and corrections to existing papers. A correction is a migration written by hand, because it can change recorded percentages.

## Input

A UTF-8 CSV file with this exact header. Replace the placeholder with the verified maximum.

    paper_id,max_mark
    9618_s24_qp_12,<verified maximum>

Everything else comes from the ID: here A-Level, 2024, May/June, component 1, variant 2. Take each maximum from the Cambridge grade threshold document for that series, and name the document in the pull request.

## Checks

| Check | Problem it finds |
|---|---|
| The ID matches a supported qualification, series, component and variant | Typing mistakes, mark scheme IDs |
| The ID appears once in the file and in no earlier migration | Duplicates |
| The maximum is a positive whole number | Missing or wrong marks |
| Both links open a real PDF | Papers that are missing or named differently |

The PDF site answers 200 with a web page when a file does not exist, so the last check has to look at the content, not the status. It also redirects, so follow redirects.

One problem in any row means no file is written. The script lists every problem with its row number. A timeout is reported separately from a missing file, so that the maintainer knows to try again.

## Result

One new migration that inserts all the rows, or none if it fails. It goes through a pull request like any other migration, and someone runs it in production by hand. Browse shows the papers within five minutes.
