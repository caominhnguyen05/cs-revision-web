import type { Page } from "@playwright/test";
import papersData from "../../lib/papers-data";
import { paperFiles, parseFileName } from "../../lib/paper-utils";
import { expect, test } from "./fixtures";

// Records every paper the site shows, in order, with its links. The files in
// tests/e2e/baseline must stay the same when the source of the data changes.
// After an intended catalogue change, run:
//   npm run test:e2e -- catalogue --update-snapshots

const programs = [
  {
    program: "a-level",
    tabs: ["All Papers", "Paper 1", "Paper 2", "Paper 3", "Paper 4"],
  },
  { program: "igcse", tabs: ["All Papers", "Paper 1", "Paper 2"] },
];

const seriesLinks = (page: Page, program: string) =>
  page.locator(`a[href^="/past-papers/${program}?series="]`);

const describePage = async (page: Page) => {
  const title = await page.getByRole("heading", { level: 1 }).innerText();
  const papers = await page.locator('[data-slot="card"]').evaluateAll((cards) =>
    cards.map((card) =>
      [
        card.querySelector('[data-slot="card-title"]')?.textContent?.trim(),
        ...Array.from(card.querySelectorAll("a"), (a) => a.getAttribute("href")),
      ].join("\n    ")
    )
  );
  return [title.replace(/\s+/g, " "), ...papers.map((p) => `  ${p}`)].join("\n");
};

for (const { program, tabs } of programs) {
  test(`${program}: Spring returns the complete catalogue in display order`, async ({ request }) => {
    const response = await request.get(`${process.env.TEST_SPRING_API_URL}/api/v1/papers`, {
      params: { program },
    });
    expect(response.ok()).toBe(true);
    const expected = papersData.papers.filter((paper) => paper.program === program).map(({ qp }) => {
      const id = qp.replace(".pdf", "");
      const number = id.split("_")[3];
      const parsed = parseFileName(qp)!;
      return {
        id,
        program,
        year: parsed.fullYear,
        season: parsed.seriesSlug.endsWith("-on") ? "OCT_NOV" : "MAY_JUNE",
        component: Number(number[0]),
        variant: Number(number[1]),
      };
    }).sort((a, b) => b.year - a.year || b.season.localeCompare(a.season)
      || a.component - b.component || a.variant - b.variant);
    const actual: typeof expected = await response.json();
    expect(actual).toEqual(expected);
    expect(actual.map(({ id }) => ({ program, ...paperFiles(id) })).toSorted((a, b) => a.qp.localeCompare(b.qp)))
      .toEqual(papersData.papers.filter((paper) => paper.program === program).toSorted((a, b) => a.qp.localeCompare(b.qp)));
  });

  test(`${program}: the default page shows the newest series`, async ({
    page,
  }) => {
    await page.goto(`/past-papers/${program}`);
    const newest = await seriesLinks(page, program).first().innerText();

    await expect(page.getByRole("heading", { level: 1 })).toContainText(newest);
    await expect(page.getByRole("tab")).toHaveText([
      ...tabs,
      "Grade Thresholds",
    ]);
  });

  test(`${program}: every series matches the baseline`, async ({ page }) => {
    test.slow();
    await page.goto(`/past-papers/${program}`, {
      waitUntil: "domcontentloaded",
    });
    const urls = await seriesLinks(page, program).evaluateAll((links) =>
      links.map((link) => link.getAttribute("href")!)
    );

    const sections: string[] = [];
    for (const url of urls) {
      await page.goto(url, { waitUntil: "domcontentloaded" });
      sections.push(`${url}\n${await describePage(page)}`);
    }
    expect(`${sections.join("\n\n")}\n`).toMatchSnapshot(`${program}.txt`);
  });
}

test("Spring rejects unsupported or missing programmes", async ({ request }) => {
  const endpoint = `${process.env.TEST_SPRING_API_URL}/api/v1/papers`;
  expect((await request.get(endpoint)).status()).toBe(400);
  expect((await request.get(endpoint, { params: { program: "unknown" } })).status()).toBe(400);
});

test("the grade threshold tab shows the document for the series", async ({
  page,
}) => {
  // The document is on another site, which the test must not depend on.
  await page.route("https://pastpapers.co/**", (route) =>
    route.fulfill({ contentType: "text/html", body: "threshold" })
  );
  await page.goto("/past-papers/a-level?series=2023-on");
  await page.getByRole("tab", { name: "Grade Thresholds" }).click();

  await expect(page.locator("iframe")).toHaveAttribute(
    "src",
    /\/2023-Oct-Nov\/9618_w23_gt\.pdf$/
  );
});
