# Paper search fixtures

[cases.json](cases.json) describes the [public search contract](../../../backend/openapi/papers.yml) with examples. `PaperSearchFixtureTest` runs them against the API, and `paper-search-params.test.ts` checks that the site accepts and rejects the same queries.

- **v1Sample** is a fixed set of paper IDs from Flyway V1, with both programs, variants, and multiple series. Use exactly these rows for the fixture. Tests against the full live or seeded catalogue should use separate expectations.
- **synthetic** defines the Cartesian product of syllabus codes, inclusive years, season codes, components and variants. It contains 132 papers. Derive the usual IDs and Paper fields from each combination. Every synthetic row has component 1. Use fixture-only values for any additional required database columns.
- Keep the datasets separate. When testing SQL, load them in a disposable database or fixture-specific table setup and vary insert order. Do not replace the shared catalogue used by other tests.

Append each case's encoded query string to /api/v1/papers/search, preserving duplicate keys. For success compare the status, total, page, pageSize and every item ID in order. For frontend response fixtures, populate each item as a complete Paper object from its ID and dataset. For validation errors compare the status and the exact field and reason. The file records the expected order directly so tests need no copy of the production ranking code.
