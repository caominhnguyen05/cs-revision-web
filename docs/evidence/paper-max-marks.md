# Maximum marks: evidence

Collected on 2 January 2027 for [V3__add_paper_max_marks.sql](../../backend/src/main/resources/db/migration/V3__add_paper_max_marks.sql). `MigrationTest` compares that migration with [paper-max-marks.csv](paper-max-marks.csv), paper by paper.

Each mark is the highest raw mark for one paper. It is not a grade boundary or a weighted total.

## Result

| Papers | Maximum |
|---|---|
| A-Level 9618, every component | 75 |
| IGCSE 0478 Paper 1 | 75 |
| IGCSE 0478 Paper 2, up to 2022 | 50 |
| IGCSE 0478 Paper 2, from 2023 | 75 |

## How it was checked

The CSV file has two marks for each of the 208 papers:

- **`cover_mark`**: the total mark printed on the cover of the question paper. The syllabus, component, variant and series on the cover also matched the paper ID. The documents are the question papers that the site links to.
- **`threshold_mark`**: the maximum raw mark for that component and variant, in the Cambridge grade threshold document for the series. The syllabus and series in the document's title were checked.

The two sources agree for 196 papers. The other 12 have only the cover, because the PDF site has no IGCSE threshold document for May/June 2020 or Oct/Nov 2023.

## Papers that do not exist

The catalogue also listed `9618_w21_qp_33` and `9618_w21_qp_43`. The PDF site has no question paper or mark scheme for them, and the threshold document for that series lists no component 33 or 43. The migration removes them. No student had saved either one on the day of the check, and the migration fails if someone has.

## Grade threshold documents

The documents are copies of Cambridge's, on the PDF site that this site links to. Each mark is in the first table.

| Syllabus | Series | Document |
|---|---|---|
| IGCSE 0478 | May/June 2017 | [0478_s17_gt.pdf](<https://pastpapers.co/caie/IGCSE/Computer-Science-0478/2017-May-June/0478_s17_gt.pdf>), page 1 |
| IGCSE 0478 | Oct/Nov 2017 | [0478_w17_gt.pdf](<https://pastpapers.co/caie/IGCSE/Computer-Science-0478/2017-Oct-Nov/0478_w17_gt.pdf>), page 1 |
| IGCSE 0478 | May/June 2018 | [0478_s18_gt.pdf](<https://pastpapers.co/caie/IGCSE/Computer-Science-0478/2018-May-June/0478_s18_gt.pdf>), page 1 |
| IGCSE 0478 | Oct/Nov 2018 | [0478_w18_gt.pdf](<https://pastpapers.co/caie/IGCSE/Computer-Science-0478/2018-Oct-Nov/0478_w18_gt.pdf>), page 1 |
| IGCSE 0478 | May/June 2019 | [0478_s19_gt.pdf](<https://pastpapers.co/caie/IGCSE/Computer-Science-0478/2019-May-June/0478_s19_gt.pdf>), page 1 |
| IGCSE 0478 | Oct/Nov 2019 | [0478_w19_gt.pdf](<https://pastpapers.co/caie/IGCSE/Computer-Science-0478/2019-Oct-Nov/0478_w19_gt.pdf>), page 1 |
| IGCSE 0478 | May/June 2020 | Not available |
| IGCSE 0478 | Oct/Nov 2020 | [0478_w20_gt.pdf](<https://pastpapers.co/caie/IGCSE/Computer-Science-0478/2020-Oct-Nov/0478_w20_gt.pdf>), page 1 |
| IGCSE 0478 | May/June 2021 | [0478_s21_gt.pdf](<https://pastpapers.co/caie/IGCSE/Computer-Science-0478/2021-May-June/0478_s21_gt.pdf>), page 1 |
| IGCSE 0478 | Oct/Nov 2021 | [0478_w21_gt.pdf](<https://pastpapers.co/caie/IGCSE/Computer-Science-0478/2021-Oct-Nov/0478_w21_gt.pdf>), page 1 |
| IGCSE 0478 | May/June 2022 | [0478_s22_gt.pdf](<https://pastpapers.co/caie/IGCSE/Computer-Science-0478/2022-May-June/0478_s22_gt.pdf>), page 1 |
| IGCSE 0478 | Oct/Nov 2022 | [0478_w22_gt.pdf](<https://pastpapers.co/caie/IGCSE/Computer-Science-0478/2022-Oct-Nov/0478_w22_gt.pdf>), page 1 |
| IGCSE 0478 | May/June 2023 | [0478_s23_gt.pdf](<https://pastpapers.co/caie/IGCSE/Computer-Science-0478/2023-May-June/0478_s23_gt.pdf>), page 1 |
| IGCSE 0478 | Oct/Nov 2023 | Not available |
| IGCSE 0478 | May/June 2024 | [0478_s24_gt.pdf](<https://pastpapers.co/caie/IGCSE/Computer-Science-0478/2024-May-June/0478_s24_gt.pdf>), page 1 |
| IGCSE 0478 | Oct/Nov 2024 | [0478_w24_gt.pdf](<https://pastpapers.co/caie/IGCSE/Computer-Science-0478/2024-Oct-Nov/0478_w24_gt.pdf>), page 1 |
| IGCSE 0478 | May/June 2025 | [0478_s25_gt.pdf](<https://pastpapers.co/caie/IGCSE/Computer-Science-0478/2025-May-June/0478_s25_gt.pdf>), page 1 |
| A-Level 9618 | May/June 2021 | [9618_s21_gt.pdf](<https://pastpapers.co/caie/A-Level/Computer%20Science%20(for%20first%20examination%20in%202021)%20(9618)/2021-May-June/9618_s21_gt.pdf>), page 1 |
| A-Level 9618 | Oct/Nov 2021 | [9618_w21_gt.pdf](<https://pastpapers.co/caie/A-Level/Computer%20Science%20(for%20first%20examination%20in%202021)%20(9618)/2021-Oct-Nov/9618_w21_gt.pdf>), page 1 |
| A-Level 9618 | May/June 2022 | [9618_s22_gt.pdf](<https://pastpapers.co/caie/A-Level/Computer%20Science%20(for%20first%20examination%20in%202021)%20(9618)/2022-May-June/9618_s22_gt.pdf>), page 1 |
| A-Level 9618 | Oct/Nov 2022 | [9618_w22_gt.pdf](<https://pastpapers.co/caie/A-Level/Computer%20Science%20(for%20first%20examination%20in%202021)%20(9618)/2022-Oct-Nov/9618_w22_gt.pdf>), page 1 |
| A-Level 9618 | May/June 2023 | [9618_s23_gt.pdf](<https://pastpapers.co/caie/A-Level/Computer%20Science%20(for%20first%20examination%20in%202021)%20(9618)/2023-May-June/9618_s23_gt.pdf>), page 1 |
| A-Level 9618 | Oct/Nov 2023 | [9618_w23_gt.pdf](<https://pastpapers.co/caie/A-Level/Computer%20Science%20(for%20first%20examination%20in%202021)%20(9618)/2023-Oct-Nov/9618_w23_gt.pdf>), page 1 |
| A-Level 9618 | May/June 2024 | [9618_s24_gt.pdf](<https://pastpapers.co/caie/A-Level/Computer%20Science%20(for%20first%20examination%20in%202021)%20(9618)/2024-May-June/9618_s24_gt.pdf>), page 1 |
| A-Level 9618 | Oct/Nov 2024 | [9618_w24_gt.pdf](<https://pastpapers.co/caie/A-Level/Computer%20Science%20(for%20first%20examination%20in%202021)%20(9618)/2024-Oct-Nov/9618_w24_gt.pdf>), page 1 |
| A-Level 9618 | May/June 2025 | [9618_s25_gt.pdf](<https://pastpapers.co/caie/A-Level/Computer%20Science%20(for%20first%20examination%20in%202021)%20(9618)/2025-May-June/9618_s25_gt.pdf>), page 1 |
