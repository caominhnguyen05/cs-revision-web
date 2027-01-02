# Classrooms Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Let tutors run classrooms on the site: lessons, calendar, announcements, notifications, homework, submissions and grades.

**Architecture:** The Spring API owns all new data in PostgreSQL and checks every permission. Next.js pages call it through `lib/api.ts`, and changes are Server Actions. A change and its notifications are one transaction. The bell asks for a count every 45 seconds.

**Tech stack:** Java 21, Spring Boot 4, `JdbcClient`, Flyway, PostgreSQL 17, Next.js 15, React 19, Tailwind, shadcn/ui, Vitest, Playwright.

**Spec:** [docs/specs/2027-01-02-classrooms.md](../specs/2027-01-02-classrooms.md). Read it with this plan. It decides behavior, this plan decides names and order.

## Global Constraints

- Follow [AGENTS.md](../../AGENTS.md). No new dependencies.
- The user ID comes only from the verified token. The API reads only `id` and `name` from `user`.
- Missing and forbidden both answer 404. A student of the classroom who tries a teacher's action gets 403.
- Subjects: `CS_IGCSE`, `CS_A_LEVEL`, `MATHS_A_LEVEL`. Roles: `TEACHER`, `STUDENT`.
- Limits: names and titles 200 characters, announcements and lesson messages 2,000, feedback 5,000, other long text 10,000, 10 links of 2,000 characters, totals 1 to 1,000, lessons up to 8 hours, 50 classrooms per teacher, 50 students per classroom.
- Links are `http` or `https` only, and open with `target="_blank" rel="noopener noreferrer"`. All text is plain text.
- Times travel as UTC instants (`2027-01-09T03:00:00Z`) and are shown in the browser's time zone.
- IDs of created things are UUIDs made by the browser. Repeating a `PUT` with the same values answers 200 and changes nothing. Other values under the same ID answer 409 `ID_TAKEN`.
- Public pages stay static. Nothing here reads the session in the root layout.
- Homework never reads or writes `user_paper` or `attempt`.

## Review Focus

Situations the spec implies but does not name, most likely first. Each has a test in the task shown.

1. A submission is saved, its answer is lost, and the student tries again after the deadline: it must say saved, not closed (Task 13).
2. A new student opens an invitation, signs up with Google and chooses a role: they must return to the invitation (Task 5).
3. A lesson is entered at a local time that the clock change skips: the form must refuse it, not move it silently (Task 7).
4. The session expires while a tab is open: the bell stops quietly, without errors or repeated requests (Task 11).
5. Pasted text contains a NUL character, or only spaces: the API answers 400, not 500, and required fields count as empty (Task 2).

## Releases and pull requests

| Release | API pull request | Site pull request | Migrations |
|---|---|---|---|
| 1 Classrooms | Tasks 1–3 | Tasks 4–5 | V5, V6 |
| 2 Lessons | Task 6 | Tasks 7–8 | V7 |
| 3 Announcements | Task 9 | Tasks 10–11 | V8 |
| 4 Homework | Tasks 12–13 | Task 14 | V9 |
| 5 Grading | Task 15 | Tasks 16–17 | V10 |

For each release, follow the [release order](2027-01-02-roadmap.md#release-order): run the migration and `api-role.sql` in production, merge the API, check it, then merge the site. The owner runs the production steps. If another migration is merged first, renumber before merging.

Open pull requests #31–#33 change `lib/api.ts`, `auth-form.tsx` and `profile-sidebar.tsx`. Start from `main` after they are merged, and apply Task 4 to `components/auth/email-password-form.tsx` if #33 is in.

## Files

```text
backend/src/main/java/com/csrevision/
  web/            Refused, RefusedHandler, Input
  roles/          Roles, RoleController
  classrooms/     Classrooms, ClassroomAccess, Joining, controllers
  lessons/        Lessons, LessonController
  calendar/       Calendar, CalendarController
  announcements/  Announcements, AnnouncementController
  notifications/  Notifications, NotificationController
  homework/       Homework, Submissions, Grades, controllers
backend/openapi/  roles, classrooms, lessons, announcements, notifications, homework (.yml)

frontend/lib/
  roles.ts, classrooms.ts, lessons.ts, calendar.ts,
  announcements.ts, notifications.ts, homework.ts     server-only API clients
  classroom-utils.ts, calendar-utils.ts, homework-utils.ts, local-time.ts, next-path.ts
  change.ts, form-draft.ts, use-change-form.ts         shared by all new forms
  poller.ts
  actions/{role,classroom,lesson,announcement,notification,homework}-actions.ts
frontend/components/  local-time.tsx, link-list.tsx, links-field.tsx, notification-bell.tsx
frontend/app/         welcome/  join/[token]/  classrooms/  homework/[id]/  calendar/
                      api/notifications/route.ts  api/notifications/unread/route.ts
```

## How to run the checks

- API: in `backend/`, `./mvnw verify`. One class: `./mvnw test -Dtest=RolesApiTest`. On Windows use `.\mvnw.cmd`.
- Site: in `frontend/`, `npm run lint`, `npm test`, `npm run build`, `npm run test:e2e`. One file: `npm run test:e2e -- classrooms.spec.ts`.
- Every "run it" step below means: see the new tests fail for the stated reason, then pass. Before each commit, run the whole suite of the side you changed.

---

# Release 1: Classrooms

### Task 1: Roles in the API

**Files:**
- Create: `V5__add_user_role.sql`, `web/Refused.java`, `web/RefusedHandler.java`, `roles/Roles.java`, `roles/RoleController.java`, `backend/openapi/roles.yml`
- Modify: `backend/database/api-role.sql`, `ApiRoleTest.java`, `ApiTest.java`, `MigrationTest.java`
- Test: `RolesApiTest.java`

**Interfaces — produces:**
- `class Refused extends RuntimeException { Refused(HttpStatus status, String reason) }`. `RefusedHandler` (`@RestControllerAdvice`) answers with that status and `{"reason":"…"}`.
- `enum Role { TEACHER, STUDENT }`
- `Roles.find(String userId): Optional<Role>`, `Roles.choose(String userId, Role role): Role`, `Roles.require(String userId, Role role): void` (403 `TEACHERS_ONLY` or `STUDENTS_ONLY`)
- `GET /api/v1/me/role` → `{"role":"TEACHER"}` or `{"role":null}`. `PUT` with `{"role":"TEACHER"}` → 200, or 409 `ROLE_CHOSEN`.
- In `ApiTest`: `createTeacher()`, `createStudent()`, `createUser(String name)`, and the existing `atOnce` moved up from `AttemptsApiTest`.

```sql
CREATE TABLE "user_role" (
    "user_id" TEXT PRIMARY KEY REFERENCES "user" ("id") ON DELETE CASCADE,
    "role" TEXT NOT NULL CHECK ("role" IN ('TEACHER', 'STUDENT')),
    "chosen_at" TIMESTAMPTZ NOT NULL DEFAULT statement_timestamp()
);
```

Grants: `SELECT`, `INSERT ("user_id", "role")` on `user_role`. No `UPDATE` or `DELETE`: the choice is permanent.

- [ ] **Step 1: Write `RolesApiTest`**

```java
@Test void aNewAccountHasNoRole()            // GET → 200 {"role":null}
@Test void aRoleIsChosenOnce()               // PUT TEACHER → 200; again TEACHER → 200; STUDENT → 409 {"reason":"ROLE_CHOSEN"}; GET → TEACHER
@Test void twoTabsCannotChooseDifferentRoles() // atOnce(PUT TEACHER, PUT STUDENT), 25 rounds: statuses are one 200 and one 409, GET matches the 200
@ParameterizedTest void refusesOtherRoles(String json) // {"role":"ADMIN"}, {"role":null}, {} → 400
@Test void needsAToken()                     // GET and PUT without one → 401
```

- [ ] **Step 2:** Add to `ApiRoleTest`: `UPDATE "user_role" SET "role" = 'TEACHER'` and `DELETE FROM "user_role"` are denied. Add `"5"` to the versions in `MigrationTest`.
- [ ] **Step 3:** Run `./mvnw test -Dtest=RolesApiTest+ApiRoleTest`. Expected: failures, because the table does not exist.
- [ ] **Step 4:** Implement. `choose` inserts with `ON CONFLICT DO NOTHING`, then reads the row and compares. An account that no longer exists answers 401, as in `AttemptController`.
- [ ] **Step 5:** Run `./mvnw verify`. Expected: pass.
- [ ] **Step 6:** Commit: `Add a permanent role to each account`

### Task 2: Classrooms in the API

**Files:**
- Create: `V6__add_classrooms.sql`, `web/Input.java`, `classrooms/{Subject,ClassroomAccess,Classrooms,ClassroomController}.java`, `backend/openapi/classrooms.yml`
- Modify: `api-role.sql`, `ApiRoleTest.java`, `MigrationTest.java`, `docs/deployment.md`
- Test: `InputTest.java`, `ClassroomsApiTest.java`

**Interfaces:**
- Consumes: `Roles.require`, `Refused`
- Produces:
  - `Input.requireText(String value, int max): String` (trimmed, not empty), `Input.optionalText(String value, int max): String` (trimmed, null becomes `""`), `Input.links(List<String> links): List<String>`. Each answers 400 for too long, NUL characters, or a link that is not absolute `http`/`https` with a host.
  - `ClassroomAccess.roleIn(String userId, UUID classroomId): Role` (404 if neither), `requireTeacher(String userId, UUID classroomId): void` (404, or 403 `TEACHERS_ONLY`), `lock(UUID classroomId): void` (`SELECT … FOR UPDATE`, 404 if gone)
  - JSON `Classroom`: `{id, name, subjects, role, teacherName, students: [{id, name}], invitation: {code, token} | null}`. The invitation is null for students.
  - JSON `ClassroomSummary`: `{id, name, subjects, teacherName, studentCount}`

```sql
CREATE TABLE "classroom" (
    "id" UUID PRIMARY KEY,
    "teacher_id" TEXT NOT NULL REFERENCES "user" ("id") ON DELETE CASCADE,
    "name" TEXT NOT NULL,
    "join_code" TEXT NOT NULL UNIQUE CHECK ("join_code" ~ '^[A-HJKMNP-Z2-9]{8}$'),
    "join_token" TEXT NOT NULL UNIQUE,
    "created_at" TIMESTAMPTZ NOT NULL DEFAULT statement_timestamp()
);
CREATE INDEX "classroom_teacher" ON "classroom" ("teacher_id");

CREATE TABLE "classroom_subject" (
    "classroom_id" UUID NOT NULL REFERENCES "classroom" ("id") ON DELETE CASCADE,
    "subject" TEXT NOT NULL CHECK ("subject" IN ('CS_IGCSE', 'CS_A_LEVEL', 'MATHS_A_LEVEL')),
    PRIMARY KEY ("classroom_id", "subject")
);

CREATE TABLE "classroom_student" (
    "classroom_id" UUID NOT NULL REFERENCES "classroom" ("id") ON DELETE CASCADE,
    "student_id" TEXT NOT NULL REFERENCES "user" ("id") ON DELETE CASCADE,
    "joined_at" TIMESTAMPTZ NOT NULL DEFAULT statement_timestamp(),
    PRIMARY KEY ("classroom_id", "student_id")
);
CREATE INDEX "classroom_student_student" ON "classroom_student" ("student_id");
```

Grants: `SELECT ("id", "name")` on `user`. `SELECT, INSERT, DELETE` on the three tables. `UPDATE ("name", "join_code", "join_token")` on `classroom`, which also allows `FOR UPDATE`.

| Request | Body | Answer |
|---|---|---|
| `GET /api/v1/classrooms` | | `ClassroomSummary[]` by name, for the teacher or the student |
| `PUT /api/v1/classrooms/{id}` | `{name, subjects}` | 201 or 200 `Classroom`. 403 `TEACHERS_ONLY`, 409 `TOO_MANY_CLASSROOMS` |
| `GET /api/v1/classrooms/{id}` | | `Classroom` |
| `PATCH /api/v1/classrooms/{id}` | `{name, subjects}`, both required | `Classroom`. 409 `SUBJECT_IN_USE` from Task 6 on |
| `DELETE /api/v1/classrooms/{id}` | | 204, or 409 `CLASSROOM_NOT_EMPTY` |
| `POST /api/v1/classrooms/{id}/invitation` | | `Classroom` with a new code and token |

- [ ] **Step 1: Write `InputTest`** (plain unit test)

```java
requireText("  Logic \n gates ", 200)  → "Logic \n gates"
requireText("   ", 200), requireText(null, 200), requireText("a\u0000b", 200), requireText("a".repeat(201), 200) → 400
optionalText(null, 200) → "";  optionalText("a\u0000", 200) → 400
links(null) → [];  links(List.of(" https://docs.google.com/d/1 ")) → trimmed
links: "javascript:alert(1)", "ftp://a.b", "docs.google.com/x", "https://", "//a.b", 11 links, 2,001 characters → 400
```

- [ ] **Step 2: Write `ClassroomsApiTest`**

```java
@Test void aTeacherCreatesAClassroom()      // 201; code matches [A-HJKMNP-Z2-9]{8}; token matches [A-Za-z0-9_-]{22}; role TEACHER; students []
@Test void repeatingTheRequestCreatesOne()  // same ID and values → 200 with the same code; other name → 409 ID_TAKEN
@Test void aStudentCannotCreateOne()        // 403 TEACHERS_ONLY; an account without a role too
@Test void anotherTeachersIdIsNotRevealed() // PUT another teacher's ID → 409 ID_TAKEN with no classroom data; GET → 404
@Test void editsNameAndSubjects()           // PATCH; no subjects or an unknown one → 400; duplicates count once
@Test void aNewInvitationReplacesTheOld()   // both code and token differ from before
@Test void deletesOnlyAnEmptyClassroom()    // with a student → 409 CLASSROOM_NOT_EMPTY; empty → 204, then GET → 404
@Test void aTeacherHasAtMostFiftyClassrooms() // insert 49 with SQL, atOnce two PUTs → one 201, one 409 TOO_MANY_CLASSROOMS
@Test void studentsSeeNamesOnly()           // body has no "@", no "email", "invitation":null
```

- [ ] **Step 3:** In `ApiRoleTest`, `SELECT 1 FROM "user"` becomes allowed because some columns are readable. Replace it with `SELECT "email" FROM "user"`, `SELECT "image" FROM "user"`, `SELECT * FROM "user"` and `UPDATE "user" SET "name" = 'x'`, all denied. Add `"6"` to `MigrationTest`.
- [ ] **Step 4:** Run the new tests. Expected: fail.
- [ ] **Step 5:** Implement. Code: 8 characters, each chosen with `SecureRandom` from `ABCDEFGHJKMNPQRSTUVWXYZ23456789`. The API stores and returns it without the hyphen. Token: 16 random bytes, base64url without padding. Insert with `ON CONFLICT DO NOTHING` and try new values up to 5 times if the code is taken. To count classrooms safely, first take `pg_advisory_xact_lock(hashtextextended('classrooms ' || :userId, 0))`. `PATCH`, `DELETE` and the invitation call `lock` first.
- [ ] **Step 6:** In `docs/deployment.md`, update the sentence about what the role may do. Run `./mvnw verify`. Expected: pass.
- [ ] **Step 7:** Commit: `Add the classrooms API`

### Task 3: Joining, leaving and removing in the API

**Files:**
- Create: `classrooms/Joining.java`, `classrooms/JoiningController.java`
- Modify: `classrooms.yml`
- Test: `JoiningApiTest.java`

**Interfaces — produces:**

| Request | Answer |
|---|---|
| `GET /api/v1/invitations/{token}` | `{classroomName, teacherName, classroomId}`. `classroomId` is null unless the caller is a member. 404 `UNKNOWN_INVITATION` |
| `POST /api/v1/me/classrooms` with exactly one of `{code}` or `{token}` | 200 `{classroomId}`, also if already a member |
| `DELETE /api/v1/classrooms/{id}/students/{studentId}` | 204. Allowed for the teacher, and for a student with their own ID. Repeating it answers 404 |

Refusals for joining: 403 `STUDENTS_ONLY`, 400 for a malformed code, 404 `UNKNOWN_CODE` or `UNKNOWN_INVITATION`, 409 `CLASSROOM_FULL`. The API accepts only the stored form of a code. The site converts what people type.

- [ ] **Step 1: Write `JoiningApiTest`**

```java
@Test void joinsWithTheCodeOrTheLink()      // both → 200; classmates see the name in GET /classrooms/{id}
@Test void joiningAgainChangesNothing()     // 200; joined_at is unchanged
@Test void aTeacherCannotJoin()             // 403 STUDENTS_ONLY, their own classroom too
@Test void anOldCodeAndLinkStopWorking()    // after POST /invitation → 404 for both
@Test void unknownAndMalformedCodes()       // "AAAAAAAA" → 404 UNKNOWN_CODE; "k7mp4xqd", "123456", both code and token, neither → 400
@Test void theLastPlaceGoesToOneStudent()   // 49 students, atOnce two joins → one 200, one 409 CLASSROOM_FULL
@Test void leavingAndRemovingEndAccess()    // afterwards GET /classrooms/{id} → 404 and it is not in the list; another student's ID → 403
@Test void anotherTeacherCannotRemove()     // 404
```

- [ ] **Step 2:** Run it. Expected: fail with 404 from missing routes.
- [ ] **Step 3:** Implement `Joining.join(String userId, String code, String token): UUID` in one transaction. Order: role, lookup, lock the classroom, check again that the code or token is still current, return at once for a member, check the number of students, insert with `ON CONFLICT DO NOTHING`.
- [ ] **Step 4:** Run `./mvnw verify`. Expected: pass. Commit: `Let students join and leave classrooms`

### Task 4: Choosing a role on the site

**Files:**
- Create: `lib/next-path.ts`, `lib/roles.ts`, `lib/change.ts`, `lib/actions/role-actions.ts`, `app/welcome/{page,role-form,error}.tsx`
- Modify: `lib/api.ts`, `app/auth/{page,auth-form}.tsx`, `app/profile/page.tsx`, `tests/e2e/fixtures.ts`, `tests/e2e/{auth,static-pages,api-outage}.spec.ts`
- Test: `lib/next-path.test.ts`, `tests/e2e/roles.spec.ts`

**Interfaces — produces:**
- `class ApiError { status: number; reason: string | null }`. `callApi` reads `reason` from a JSON body, and uses null if there is none.
- `safeNextPath(value: unknown): string`: returns `/profile`, `/classrooms`, `/calendar`, or a path that matches `^/join/[A-Za-z0-9_-]{22}$`. Anything else returns `/`.
- `type Role = "TEACHER" | "STUDENT"`, `getRole(): Promise<Role | null>` (wrapped in React `cache`), `requireRole(next: string): Promise<Role>`: redirects to `/auth?next=…` without a session and to `/welcome?next=…` without a role.
- `type ChangeOutcome = { result: "saved" | "invalid" | "signed-out" | "missing" | "unknown" } | { result: "refused"; reason: string }`
- `runChange(request: () => Promise<unknown>, paths: string[]): Promise<ChangeOutcome>` in `lib/change.ts`, server-only, modeled on `change` in `attempt-actions.ts`. 401 → `signed-out`, 404 without a reason → `missing`, any reason → `refused`, 400 without one → `invalid`. It revalidates `paths` in the same cases as the original.
- `chooseRole(role: Role): Promise<ChangeOutcome>`
- Fixture: `signUp(page, baseURL, role: Role | null = "STUDENT")` also inserts the role with `sql`, and returns `{ ...user, id }`. Existing tests then keep passing unchanged.

Flow: signing in and signing up, by email, Google or GitHub, continue to `/welcome?next=<safe path>`. That page redirects to `next` if the account has a role. If the API does not answer, it also redirects to `next`, so that a sleeping API never blocks past papers. Pages that need the role ask again.

- [ ] **Step 1: Write `next-path.test.ts`:** each allowed path returns itself. `"https://evil.test"`, `"//evil.test"`, `"/join/../auth"`, `"/join/short"`, `"/classrooms?x=1"`, `["/profile"]` and `undefined` return `/`.
- [ ] **Step 2: Write `roles.spec.ts`**

```ts
test("a new account chooses a role once")            // sign up on /auth → /welcome; choose "I'm a teacher", confirm → "/"; /welcome now redirects to "/"
test("the choice has to be confirmed")               // the confirmation says "You can't change this later."; going back saves nothing
test("an account without a role is asked by /profile, not by past papers") // signUp(..., null)
test("signing in works while the API is down")       // in api-outage.spec.ts: role request refused → lands on "/"
test("an invitation preselects Student")             // /welcome?next=/join/<22 characters> → the Student option is checked
```

- [ ] **Step 3:** Run both. Expected: fail.
- [ ] **Step 4:** Implement. The form is a `RadioGroup` with the spec's two options: "I'm a student: join classrooms and hand in homework" and "I'm a teacher: create classrooms, lessons and homework". A `ROLE_CHOSEN` refusal refreshes the page, which then redirects. `/profile` calls `requireRole("/profile")`. Keep `callbackURL` relative, and always pass it through `safeNextPath`.
- [ ] **Step 5:** In `docs/deployment.md`, add how the owner corrects a wrong role with SQL in Neon, and that someone's classrooms or memberships must be empty first. Add `/welcome` to the "never cached" list in `static-pages.spec.ts`. Run lint, unit tests, build and the whole e2e suite. Expected: pass, including the unchanged public page tests.
- [ ] **Step 6:** Commit: `Ask every account for its role`

### Task 5: Classroom pages and joining on the site

**Files:**
- Create: `lib/{classrooms,classroom-utils,form-draft,use-change-form}.ts`, `lib/actions/classroom-actions.ts`, `app/classrooms/{page,error,loading,classroom-form,join-form}.tsx`, `app/classrooms/[id]/{page,error,loading,invitation,student-list}.tsx`, `app/join/[token]/{page,error,join-button}.tsx`
- Modify: `components/navigation-bar.tsx`, `static-pages.spec.ts`
- Test: `lib/classroom-utils.test.ts`, `lib/form-draft.test.ts`, `tests/e2e/classrooms.spec.ts`

**Interfaces — produces:**
- Types `Subject`, `Classroom`, `ClassroomSummary`, and `subjects: Record<Subject, { name: string; program: Program | null }>` with the names "CS IGCSE", "CS A-Level", "Maths A-Level". The program is null for Maths.
- `isUuid(value: unknown): value is string`, `readJoinCode(value: string): string | null` (removes spaces and hyphens, turns letters into capitals, then needs 8 characters of the code alphabet)
- `getClassrooms()`, `getClassroom(id): Promise<Classroom | null>`, `getInvitation(token)`. Null means 404.
- `readDraft(key)`, `saveDraft(key, draft)`, `clearDraft(key)` with `type Draft = { requestId: string; fields: Record<string, string> }`, in `sessionStorage`
- `useChangeForm({ draftKey, action, onSaved }): { pending, outcome, submit(fields), draft }`. `action(requestId, fields)` returns a `ChangeOutcome`. The request ID survives `unknown` and `signed-out`, and is replaced after every other outcome, as in `score-form.tsx`. Leave the attempts form as it is.
- Actions: `saveClassroom(id, input)`, `editClassroom(id, input)`, `deleteClassroom(id)`, `replaceInvitation(id)`, `joinClassroom({ code } | { token })`, `removeStudent(classroomId, studentId)`

- [ ] **Step 1: Write the unit tests.** `readJoinCode(" k7mp-4xqd ")` → `"K7MP4XQD"`, and `"K7MP4XQ"`, `"K7MP4XQDA"`, `"K7MP4XQ0"` → null. A draft round-trips, a malformed one reads as null, and a throwing `sessionStorage` is ignored.
- [ ] **Step 2: Write `classrooms.spec.ts`** with one browser context per person

```ts
test("a teacher creates a classroom and a student joins with the code")
test("someone new follows an invitation through Google sign-up and role choice") // ends on /join/<token>, which shows both names; Join → /classrooms/<id>
test("opening an invitation does not join")          // classroom_student is empty until Join is pressed
test("a student who already joined goes straight to the classroom")
test("a teacher who opens an invitation reads why they cannot join")
test("replacing the invitation stops the old link")
test("leaving and removing ask first, then end access") // the page then shows not found
test("a wrong code says so and stays in the field")
test("the code is shown as K7MP-4XQD and works in small letters")
test("Classrooms shows only to signed-in people, without moving the page") // extend the existing navigation test
test("a student sees no email address or invitation in the page source")
```

- [ ] **Step 3:** Run them. Expected: fail.
- [ ] **Step 4:** Implement with Server Components for reading. The invitation shows the code, the full link built from `BETTER_AUTH_URL`, and a copy button. `/classrooms/[id]` has the two-column layout from the spec, with only students and invitation filled in for now. Add **Calendar** to the navigation bar in Task 8, not here.
- [ ] **Step 5:** Update `docs/architecture.md` (Request flow, Data) and the ownership line in `AGENTS.md`. Run all site checks. Expected: pass.
- [ ] **Step 6:** Commit: `Add classroom pages and invitations`

---

# Release 2: Lessons and the calendar

### Task 6: Lessons and calendar in the API

**Files:**
- Create: `V7__add_lessons.sql`, `lessons/{Lessons,LessonController}.java`, `calendar/{Calendar,CalendarController}.java`, `backend/openapi/lessons.yml`
- Modify: `classrooms/Classrooms.java`, `api-role.sql`, `ApiRoleTest.java`, `MigrationTest.java`
- Test: `LessonsApiTest.java`, `CalendarApiTest.java`

**Interfaces — produces:**
- `Lesson`: `{id, classroomId, classroomName, role, subject, title, objectives, content, links, startsAt, endsAt, canceled}`
- `LessonInput`: `{subject, title, objectives, content, links, startsAt, endsAt}`

```sql
CREATE TABLE "lesson" (
    "id" UUID PRIMARY KEY,
    "classroom_id" UUID NOT NULL REFERENCES "classroom" ("id") ON DELETE CASCADE,
    "subject" TEXT NOT NULL,
    "title" TEXT NOT NULL,
    "objectives" TEXT NOT NULL DEFAULT '',
    "content" TEXT NOT NULL DEFAULT '',
    "links" TEXT[] NOT NULL DEFAULT '{}',
    "starts_at" TIMESTAMPTZ NOT NULL,
    "ends_at" TIMESTAMPTZ NOT NULL,
    "canceled_at" TIMESTAMPTZ,
    "created_at" TIMESTAMPTZ NOT NULL DEFAULT statement_timestamp(),
    CHECK ("ends_at" > "starts_at" AND "ends_at" <= "starts_at" + interval '8 hours'),
    -- NO ACTION is checked at the end, so deleting a whole classroom still works.
    FOREIGN KEY ("classroom_id", "subject") REFERENCES "classroom_subject" ON DELETE NO ACTION
);
CREATE INDEX "lesson_time" ON "lesson" ("classroom_id", "starts_at");
```

Grants: `SELECT, INSERT`, and `UPDATE` on every column except `id`, `classroom_id` and `created_at`. `DELETE`.

| Request | Answer |
|---|---|
| `GET /api/v1/classrooms/{id}/lessons` | `Lesson[]`, newest start first |
| `PUT /api/v1/classrooms/{id}/lessons/{lessonId}` with `LessonInput` | 201 or 200 `Lesson` |
| `GET /api/v1/lessons/{id}` | `Lesson` |
| `PATCH /api/v1/lessons/{id}` with a full `LessonInput` | `Lesson`. New times on a canceled lesson → 409 `LESSON_CANCELED`, other fields are fine |
| `DELETE /api/v1/lessons/{id}` | 204. From Task 12 on, 409 `LESSON_HAS_HOMEWORK` |
| `POST /api/v1/lessons/{id}/cancel` with `{}` | `Lesson`. Repeating it changes nothing |
| `GET /api/v1/me/calendar?from=&to=` | `{lessons: Lesson[], homework: []}`. Lessons where `starts_at < to AND ends_at > from`. Over 100 days, or `to` not after `from` → 400 |

- [ ] **Step 1: Write the tests**

```java
// LessonsApiTest
@Test void aTeacherCreatesAndEditsALesson()     // instants return exactly as sent, in UTC
@Test void repeatingTheRequestCreatesOne()
@Test void refusesImpossibleTimes()             // end = start, 8 h 1 s, missing → 400; exactly 8 h → 201
@Test void theSubjectMustBelongToTheClassroom() // 400
@Test void aSubjectInUseCannotBeRemoved()       // PATCH classroom → 409 SUBJECT_IN_USE
@Test void cancelingIsFinalAndRepeatable()
@Test void aMistakenLessonCanBeDeleted()        // upcoming, past and canceled → 204, then 404; afterwards the classroom can be deleted
@Test void aClassroomWithLessonsCannotBeDeleted() // 409, even without students
@Test void onlyMembersReadAndOnlyTheTeacherWrites() // student writes → 403; removed student, other teacher, other classroom → 404; no token → 401
// CalendarApiTest
@Test void showsLessonsOfAllMyClassrooms()      // two classrooms in, one foreign out; canceled ones included
@Test void includesLessonsThatCrossTheEdges()   // one that started before "from" and ends after it
@Test void limitsTheRange()                     // 100 days → 200, more → 400
```

- [ ] **Step 2:** Run. Expected: fail. Add `"7"` to `MigrationTest`; in `ApiRoleTest` deny `UPDATE "lesson" SET "classroom_id" = gen_random_uuid()`.
- [ ] **Step 3:** Implement. Every write calls `ClassroomAccess.requireTeacher`, then `lock`. Map the foreign key violation on removing a subject to `SUBJECT_IN_USE`.
- [ ] **Step 4:** Run `./mvnw verify`. Expected: pass. Commit: `Add the lessons and calendar API`

### Task 7: Lessons on the site

**Files:**
- Create: `lib/{lessons,local-time}.ts`, `lib/actions/lesson-actions.ts`, `components/{local-time,link-list,links-field}.tsx`, `app/classrooms/[id]/lesson-list.tsx`, `app/classrooms/[id]/lessons/new/page.tsx`, `app/classrooms/[id]/lessons/[lessonId]/{page,lesson-form,cancel-lesson,delete-lesson}.tsx`
- Modify: `app/classrooms/[id]/page.tsx`
- Test: `lib/local-time.test.ts`, `tests/e2e/lessons.spec.ts`

**Interfaces — produces:**
- `toInstant(local: string): string | null`: from the value of a `datetime-local` field to UTC. Null if it is malformed or the clock change skips that time.
- `toLocalInput(instant: string): string`, `localDay(instant: string): string` (`"2027-01-09"`), `formatTime(instant)` (`"10:00"`), `formatDay(instant)` (`"Sat 9 Jan 2027"`), `timeZoneName(): string` (such as `"Asia/Ho_Chi_Minh"`). Day and month names come from fixed lists, for the reason given at `formatDate` in `attempt-utils.ts`.
- `<LocalTime instant end? />`: renders after the first render in the browser, and keeps its space until then. Output: `Sat 9 Jan 2027, 10:00–11:30`.
- `<LinkList links />` and `<LinksField name value onChange />`, one link per row, up to 10
- `readLinks(links: string[]): { links: string[] } | { error: string }` in `classroom-utils.ts`. It adds `https://` to something like `docs.google.com/x`, and refuses other schemes.
- Actions: `saveLesson(id, classroomId, input)`, `editLesson(id, input)`, `cancelLesson(id)`, `deleteLesson(id)`, where `missing` counts as deleted

- [ ] **Step 1: Write `local-time.test.ts`**, setting `process.env.TZ` in each test

```ts
// Asia/Ho_Chi_Minh
expect(toInstant("2027-01-09T10:00")).toBe("2027-01-09T03:00:00.000Z");
expect(toLocalInput("2027-01-09T03:00:00Z")).toBe("2027-01-09T10:00");
expect(localDay("2027-01-08T18:00:00Z")).toBe("2027-01-09");
// Europe/London: 28 March 2027, 01:00–02:00 does not exist
expect(toInstant("2027-03-28T01:30")).toBeNull();
expect(toInstant("2027-03-28T02:30")).toBe("2027-03-28T01:30:00.000Z");
// malformed
expect(toInstant("2027-02-30T10:00")).toBeNull();
```

- [ ] **Step 2: Write `lessons.spec.ts`**

```ts
test("a teacher in Hanoi and a student in London see the same lesson in their own time") // two contexts with timezoneId; 17:00 and 10:00 on 9 January
test("upcoming lessons come before past ones")     // upcoming soonest first, past newest first
test("a lesson is changed after it ended")         // adds content and a link; the link has rel="noopener noreferrer"
test("canceling asks first and crosses the lesson out")
test("deleting warns that students are not told")   // "Students are not told. If they are expecting this lesson, cancel it instead."
test("a skipped local time is refused with an explanation") // timezoneId Europe/London: "This time does not exist because the clocks change."
test("text is shown as typed")                     // "<b>x</b>\nsecond line" appears literally on two lines
```

- [ ] **Step 3:** Run. Expected: fail.
- [ ] **Step 4:** Implement. Show `Times are in {timeZoneName()}` under the time fields. The form sends instants, and the server action validates them again. `revalidatePath` the classroom, lesson and calendar pages.
- [ ] **Step 5:** Run all site checks. Expected: pass. Commit: `Add lessons to classrooms`

### Task 8: The calendar page

**Files:**
- Create: `lib/{calendar,calendar-utils}.ts`, `app/calendar/{page,error,loading,calendar-view,month-grid,upcoming-list}.tsx`
- Modify: `components/navigation-bar.tsx`, `static-pages.spec.ts`, `docs/architecture.md`
- Test: `lib/calendar-utils.test.ts`, `tests/e2e/calendar.spec.ts`

**Interfaces — produces:**
- `isMonth(value: unknown): value is string`, `monthDays(month: string): string[]` (whole weeks from Monday), `shiftMonth(month: string, by: 1 | -1): string`
- `calendarRange(month: string | null, now: Date): { from: string; to: string }`: the grid of the month plus one day before and two after. Without a month, it uses the current one and extends to 31 days from now.
- `type CalendarItem = { kind: "lesson" | "homework"; id: string; classroomId: string; title: string; subject: Subject; at: string; end: string | null; canceled: boolean }`, `toItems(calendar): CalendarItem[]`, `itemsByDay(items): Map<string, CalendarItem[]>` by local day, then time
- URL: `/calendar?month=2027-01&classroom=<uuid>&view=month|list`. All optional. Invalid values are ignored.

- [ ] **Step 1: Write `calendar-utils.test.ts`:** January 2027 starts on `2026-12-28` and has 35 days. August 2026 has 42, February 2027 has 28. `shiftMonth("2026-12", 1)` is `"2027-01"`. `calendarRange("2027-08", …)` stays within 100 days. An item at `2027-01-08T18:00Z` falls on 9 January in Hanoi and 8 January in London.
- [ ] **Step 2: Write `calendar.spec.ts`**

```ts
test("a computer opens the month and a phone the list")  // viewports 1280 and 390, no view in the URL
test("the switch and the classroom filter survive a reload")
test("the previous and next month keep the filter")
test("a canceled lesson is crossed out and says so")     // also in its accessible name
test("the list covers the next 30 days, into the next month") // page.clock at 31 January
test("a student sees only their own classrooms and no New lesson")
```

- [ ] **Step 3:** Run. Expected: fail.
- [ ] **Step 4:** Implement. Without `view`, render both and hide one with `md:` classes. The grid is a `<table>` with day headers, and each item is a link. Use six colors with readable contrast, given by the position of the classroom in the list, and always print its name or subject. **New lesson** lets the teacher pick a classroom, then opens its lesson form.
- [ ] **Step 5:** Run all site checks. Expected: pass. Commit: `Add the calendar`

---

# Release 3: Announcements and notifications

### Task 9: Announcements and notifications in the API

**Files:**
- Create: `V8__add_announcements.sql`, `announcements/*.java`, `notifications/*.java`, `backend/openapi/{announcements,notifications}.yml`
- Modify: `lessons/{Lessons,LessonController}.java`, `classrooms/Joining.java`, `api-role.sql`, `ApiRoleTest.java`, `MigrationTest.java`
- Test: `AnnouncementsApiTest.java`, `NotificationsApiTest.java`

**Interfaces — produces:**
- `Notifications.tellAnnouncement(UUID classroomId, UUID announcementId): void`, `Notifications.tellJoined(UUID classroomId, String studentId): void` for the teacher, `Notifications.forget(String userId, UUID classroomId): void`. These, and the ones added in Tasks 12 and 15, are `@Transactional(propagation = MANDATORY)`, so they can only run inside the change they report.
- `Announcements.postLessonChange(Lesson before, Lesson after, String message): void`
- `Announcement`: `{id, kind, body, createdAt, lesson: {id, title} | null, previousStartsAt, previousEndsAt, startsAt, endsAt}`
- `Notification`: `{id, kind, classroomId, classroomName, announcementId, announcementKind, homeworkId, homeworkTitle, studentId, studentName, createdAt, read}`. The homework fields are null until Task 12 fills them

```sql
CREATE TABLE "announcement" (
    "id" UUID PRIMARY KEY,
    "classroom_id" UUID NOT NULL REFERENCES "classroom" ("id") ON DELETE CASCADE,
    "kind" TEXT NOT NULL CHECK ("kind" IN ('POST', 'LESSON_MOVED', 'LESSON_CANCELED')),
    "body" TEXT NOT NULL,
    "lesson_id" UUID REFERENCES "lesson" ("id") ON DELETE CASCADE,
    "previous_starts_at" TIMESTAMPTZ,
    "previous_ends_at" TIMESTAMPTZ,
    "starts_at" TIMESTAMPTZ,
    "ends_at" TIMESTAMPTZ,
    "created_at" TIMESTAMPTZ NOT NULL DEFAULT statement_timestamp(),
    CHECK ("kind" <> 'POST' OR ("lesson_id" IS NULL AND "body" <> '')),
    CHECK ("kind" = 'POST' OR ("lesson_id" IS NOT NULL AND "previous_starts_at" IS NOT NULL AND "previous_ends_at" IS NOT NULL)),
    CHECK (("kind" = 'LESSON_MOVED') = ("starts_at" IS NOT NULL AND "ends_at" IS NOT NULL))
);
CREATE INDEX "announcement_time" ON "announcement" ("classroom_id", "created_at" DESC);

CREATE TABLE "notification" (
    "id" BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    "user_id" TEXT NOT NULL REFERENCES "user" ("id") ON DELETE CASCADE,
    "classroom_id" UUID NOT NULL REFERENCES "classroom" ("id") ON DELETE CASCADE,
    "kind" TEXT NOT NULL CONSTRAINT "notification_kind" CHECK ("kind" IN ('ANNOUNCEMENT', 'STUDENT_JOINED')),
    "announcement_id" UUID REFERENCES "announcement" ("id") ON DELETE CASCADE,
    "student_id" TEXT REFERENCES "user" ("id") ON DELETE CASCADE,
    "created_at" TIMESTAMPTZ NOT NULL DEFAULT statement_timestamp(),
    "read_at" TIMESTAMPTZ,
    CONSTRAINT "notification_subject" CHECK (
        ("kind" = 'ANNOUNCEMENT') = ("announcement_id" IS NOT NULL)
        AND ("kind" = 'STUDENT_JOINED') = ("student_id" IS NOT NULL))
);
CREATE INDEX "notification_list" ON "notification" ("user_id", "id" DESC);
CREATE INDEX "notification_unread" ON "notification" ("user_id") WHERE "read_at" IS NULL;
```

Grants: `announcement`: `SELECT, INSERT, DELETE, UPDATE ("body")`. `notification`: `SELECT, INSERT, DELETE, UPDATE ("read_at")`.

| Request | Answer |
|---|---|
| `GET /api/v1/classrooms/{id}/announcements` | The latest 50, newest first |
| `PUT /api/v1/classrooms/{id}/announcements/{announcementId}` with `{body}` | 201 or 200 |
| `PATCH /api/v1/announcements/{id}` with `{body}`, `DELETE` | 200, 204. The body may be empty only for automatic ones |
| `PATCH /api/v1/lessons/{id}`, `POST …/cancel` | Now also accept an optional `message` |
| `GET /api/v1/me/notifications` | The latest 30, newest first |
| `GET /api/v1/me/notifications/unread-count` | `{"count":3}` |
| `POST /api/v1/me/notifications/{id}/read` | 204, repeatable. Someone else's → 404 |
| `POST /api/v1/me/notifications/read?upTo={id}` | 204. Marks that ID and all older ones |

- [ ] **Step 1: Write the tests**

```java
// AnnouncementsApiTest
@Test void everyCurrentStudentIsToldOnce()        // 2 students → 2 rows, none for the teacher; repeating the PUT adds none
@Test void editingTellsNobodyAndDeletingRemovesTheNotification()
@Test void movingALessonPostsTheOldAndNewTimes()  // with and without a message
@Test void savingTheSameTimesPostsNothing()       // also title-only edits, and repeating the PATCH after a lost answer
@Test void correctingAPastLessonPostsNothing()    // old and new start in the past; one of them in the future → posts
@Test void cancelingPostsOnce()                   // a second cancel posts nothing
@Test void aFailureSavesNeither()                 // a trigger on notification that raises → lesson unchanged, no announcement
@Test void accessIsChecked()                      // as in onlyMembersReadAndOnlyTheTeacherWrites
// NotificationsApiTest
@Test void countsAndListsOnlyMyOwn()
@Test void markingUpToLeavesNewerOnesUnread()
@Test void leavingRemovesThatClassroomsNotifications() // other classrooms keep theirs
@Test void nobodyIsToldAfterBeingRemoved()        // atOnce(remove student, post), 25 rounds: a removed student never has a row
@Test void joiningTellsTheTeacher()               // joining again while a member adds none; leaving and rejoining adds one
@Test void deletingALessonRemovesItsAnnouncements() // and their notifications; nobody is told
@Test void joiningLaterBringsNoOldNotifications() // but the announcements are visible
```

- [ ] **Step 2:** Run. Expected: fail. Add `"8"` to `MigrationTest`. In `ApiRoleTest` deny `UPDATE "notification" SET "user_id" = 'x'`.
- [ ] **Step 3:** Implement. `tellAnnouncement` is one `INSERT … SELECT` from `classroom_student`, after `ClassroomAccess.lock`. Removing a student calls `forget` under the same lock.
- [ ] **Step 4:** Run `./mvnw verify`. Expected: pass. Commit: `Add announcements and notifications to the API`

### Task 10: Announcements on the site

**Files:**
- Create: `lib/announcements.ts`, `lib/actions/announcement-actions.ts`, `app/classrooms/[id]/{announcements,announcement-form}.tsx`
- Modify: `app/classrooms/[id]/page.tsx`, `lesson-form.tsx`, `cancel-lesson.tsx`, `lesson-actions.ts`
- Test: `tests/e2e/announcements.spec.ts`

**Interfaces — produces:** `saveAnnouncement(id, classroomId, body)`, `editAnnouncement(id, body)`, `deleteAnnouncement(id)`. `editLesson` and `cancelLesson` gain `message: string`. Each announcement has the anchor `id="announcement-<uuid>"`.

- [ ] **Step 1: Write `announcements.spec.ts`**

```ts
test("a teacher posts, edits and deletes an announcement")
test("a moved lesson announces itself in each reader's time zone") // Hanoi and London contexts; "Logic gates moved from Sat 9 Jan 2027, 17:30–19:00 to Sat 9 Jan 2027, 17:00–18:30" and the same 7 hours earlier
test("a canceled lesson shows the teacher's message")              // "I'm sick, sorry"
test("the message field appears only when the times change")
test("a student has no controls")
```

- [ ] **Step 2:** Run. Expected: fail. Implement: build the sentence in the browser from the stored times, through `<LocalTime>`. Next to the message field, say "Your students will be told."
- [ ] **Step 3:** Run all site checks. Expected: pass. Commit: `Show announcements in classrooms`

### Task 11: The notification bell

**Files:**
- Create: `lib/{notifications,notification-utils,poller}.ts`, `lib/actions/notification-actions.ts`, `app/api/notifications/route.ts`, `app/api/notifications/unread/route.ts`, `components/notification-bell.tsx`
- Modify: `components/navigation-bar.tsx`, `docs/architecture.md`, `static-pages.spec.ts`
- Test: `lib/poller.test.ts`, `lib/notification-utils.test.ts`, `tests/e2e/notifications.spec.ts`

**Interfaces — produces:**
- `startPolling({ check, interval, page }): () => void`, where `check(): Promise<"continue" | "stop">` and `page = { isVisible(): boolean; onVisibilityChange(listener: () => void): () => void }`. It returns a function that stops it.
- `describeNotification(n: Notification): { text: string; href: string }`
- `GET /api/notifications/unread` → `{count}` and `GET /api/notifications` → the list. Both `no-store`, 401 without a session, 503 if the API fails.
- `markRead(id: number)`, `markAllRead(upTo: number)`

- [ ] **Step 1: Write `poller.test.ts`** with fake timers

```ts
it("checks at once, then every 45 seconds")
it("does not check while hidden, and checks at once when shown again")
it("never runs two checks at the same time")       // a check that takes 60 seconds
it("continues after a failed check")               // check rejects → next one 45 seconds later
it("stops for good when told to")                  // "stop" → nothing after 10 minutes or a visibility change
```

- [ ] **Step 2: Write the other tests.** `notification-utils.test.ts`: an announcement leads to `/classrooms/<id>#announcement-<id>`, with text for a post, a moved lesson and a canceled one. `STUDENT_JOINED` reads "Ben joined IGCSE CS Group" and leads to the classroom. `notifications.spec.ts`:

```ts
test("a student sees the number, opens the announcement and the number drops")
test("a new announcement appears after 45 seconds without a reload") // page.clock.fastForward
test("a teacher is told when a student joins")
test("mark all as read leaves one that arrives meanwhile")
test("an expired session stops the bell quietly")                   // setSessionExpiry(email, -1): one 401, then no more requests, no toast
test("signed-out visitors make no notification requests")
test("the bell exists once on a phone and on a computer")
```

- [ ] **Step 3:** Run. Expected: fail.
- [ ] **Step 4:** Implement. Render the bell once, outside the desktop and mobile menus, so it never polls twice. Show it only when `authClient.useSession()` has a user, and keep its space until then. A failed check keeps the last number. Above 99, show `99+`. The accessible name is "Notifications, 3 unread". Load the list when the menu opens.
- [ ] **Step 5:** Run all site checks. Expected: pass, and public pages are still static. Commit: `Add the notification bell`
- [ ] **Step 6:** After the release, leave one tab open for an hour. Record in `docs/evidence/classrooms.md` the number of requests, and the Vercel CPU and memory, Render and Neon hours used.

---

# Release 4: Homework

### Task 12: Homework in the API

**Files:**
- Create: `V9__add_homework.sql`, `homework/{Homework,HomeworkController}.java`, `backend/openapi/homework.yml`
- Modify: `lessons/Lessons.java`, `calendar/Calendar.java`, `notifications/Notifications.java`, `lessons.yml`, `api-role.sql`, `ApiRoleTest.java`, `MigrationTest.java`
- Test: `HomeworkApiTest.java`, additions to `CalendarApiTest.java` and `LessonsApiTest.java`

**Interfaces — produces:**
- `HomeworkInput`: `{title, instructions, links, paperId, totalMarks, dueAt}`. `paperId` may be null.
- `HomeworkSummary`: `{id, title, dueAt, totalMarks, status, studentCount, submittedCount, toGradeCount}`. For students, `status` is `NOT_SUBMITTED`, `SUBMITTED` or `GRADED` and the counts are null. For teachers it is the reverse. Counts include only current students.
- `Lesson` gains `homework: HomeworkSummary[]`, by deadline. The calendar fills `homework` with `HomeworkSummary` plus `classroomId, classroomName, subject`, where `from <= due_at < to`.
- `HomeworkDetail`: `{id, classroomId, classroomName, lessonId, lessonTitle, subject, role, title, instructions, links, paperId, totalMarks, dueAt, submission, students}`. For students, `submission` is their own or null, and `students` is null. For teachers, `students` is `[{id, name, submission}]` by name, and `submission` is null.
- `Submission`: `{body, links, version, submittedAt}`
- `GET /api/v1/lessons/{id}` gains `reviewedHomework: ReviewedHomework[]`, by deadline: `HomeworkSummary` plus `{lessonId, lessonTitle, lessonStartsAt, results}` of the lesson that set it. For teachers, `results` is `[{studentId, name, status}]` for current students by name. For students it is null, and `status` is their own. The lesson list leaves this field out.
- Notification kinds `HOMEWORK_POSTED`, `DEADLINE_MOVED`, `SUBMITTED`, with `Notifications.tellHomework(UUID classroomId, Kind kind, UUID homeworkId): void` for all students and `Notifications.tellSubmitted(UUID homeworkId, String studentId): void` for the teacher

```sql
CREATE TABLE "homework" (
    "id" UUID PRIMARY KEY,
    "lesson_id" UUID NOT NULL REFERENCES "lesson" ("id") ON DELETE CASCADE,
    "title" TEXT NOT NULL,
    "instructions" TEXT NOT NULL DEFAULT '',
    "links" TEXT[] NOT NULL DEFAULT '{}',
    "paper_id" TEXT REFERENCES "paper" ("id") ON DELETE RESTRICT,
    "total_marks" INTEGER NOT NULL CHECK ("total_marks" BETWEEN 1 AND 1000),
    "due_at" TIMESTAMPTZ NOT NULL,
    "created_at" TIMESTAMPTZ NOT NULL DEFAULT statement_timestamp()
);
CREATE INDEX "homework_due" ON "homework" ("lesson_id", "due_at");

CREATE TABLE "submission" (
    "homework_id" UUID NOT NULL REFERENCES "homework" ("id") ON DELETE CASCADE,
    -- Not the membership, so the work is kept when a student leaves.
    "student_id" TEXT NOT NULL REFERENCES "user" ("id") ON DELETE CASCADE,
    "body" TEXT NOT NULL,
    "links" TEXT[] NOT NULL,
    "version" INTEGER NOT NULL DEFAULT 1,
    "submitted_at" TIMESTAMPTZ NOT NULL DEFAULT statement_timestamp(),
    PRIMARY KEY ("homework_id", "student_id"),
    CHECK ("body" <> '' OR cardinality("links") > 0)
);

CREATE TABLE "lesson_reviewed_homework" (
    "lesson_id" UUID NOT NULL REFERENCES "lesson" ("id") ON DELETE CASCADE,
    "homework_id" UUID NOT NULL REFERENCES "homework" ("id") ON DELETE CASCADE,
    PRIMARY KEY ("lesson_id", "homework_id")
);
CREATE INDEX "lesson_reviewed_homework_homework" ON "lesson_reviewed_homework" ("homework_id");

ALTER TABLE "notification"
    ADD COLUMN "homework_id" UUID REFERENCES "homework" ("id") ON DELETE CASCADE,
    DROP CONSTRAINT "notification_kind",
    DROP CONSTRAINT "notification_subject",
    ADD CONSTRAINT "notification_kind" CHECK ("kind" IN
        ('ANNOUNCEMENT', 'STUDENT_JOINED', 'HOMEWORK_POSTED', 'DEADLINE_MOVED', 'SUBMITTED', 'GRADED')),
    ADD CONSTRAINT "notification_subject" CHECK (
        ("kind" = 'ANNOUNCEMENT') = ("announcement_id" IS NOT NULL)
        AND ("kind" NOT IN ('ANNOUNCEMENT', 'STUDENT_JOINED')) = ("homework_id" IS NOT NULL)
        AND ("kind" IN ('STUDENT_JOINED', 'SUBMITTED')) = ("student_id" IS NOT NULL));
```

Grants: `homework`: `SELECT, INSERT, DELETE, UPDATE` on `title, instructions, links, paper_id, total_marks, due_at`. `submission`: `SELECT, INSERT ("homework_id", "student_id", "body", "links"), UPDATE ("body", "links", "version", "submitted_at")`. No `DELETE` on submissions. `lesson_reviewed_homework`: `SELECT, INSERT, DELETE`.

| Request | Answer |
|---|---|
| `PUT /api/v1/lessons/{lessonId}/homework/{id}` with `HomeworkInput` | 201 or 200 `HomeworkDetail`. 400 `DUE_IN_PAST`, 400 `UNKNOWN_PAPER` |
| `GET /api/v1/homework/{id}` | `HomeworkDetail` |
| `PATCH /api/v1/homework/{id}` with a full `HomeworkInput` | `HomeworkDetail`. A changed `dueAt` must be in the future |
| `DELETE /api/v1/homework/{id}` | 204, or 409 `HAS_SUBMISSIONS`, which also counts students who left |
| `PUT` and `DELETE /api/v1/lessons/{lessonId}/reviewed-homework/{homeworkId}` | 204, both repeatable. Homework of another classroom → 404, of this same lesson → 400 `SAME_LESSON` |

- [ ] **Step 1: Write the tests**

```java
@Test void postingHomeworkTellsEveryStudentOnce()
@Test void movingTheDeadlineTellsThemEachTime()       // two moves → two notifications; other edits → none
@Test void anOldDeadlineMayStayButNotBeChosen()       // editing the title after the deadline → 200; a new past time → 400 DUE_IN_PAST
@Test void aCanceledLessonCanHaveHomework()
@Test void homeworkWithSubmissionsCannotBeDeleted()   // also when the only submitter has left
@Test void aPaperIsOnlyAShortcut()                    // user_paper and attempt rows are equal before and after posting
@Test void aStudentSeesOnlyTheirOwnSubmission()       // response has no classmate's body and "students":null
@Test void countsIgnoreStudentsWhoLeft()
@Test void aLessonWithHomeworkCannotBeDeleted()       // its own or reviewed → 409 LESSON_HAS_HOMEWORK; also atOnce with adding homework, 25 rounds
@Test void accessIsChecked()                          // all writers and readers, as before
@Test void theCalendarShowsDeadlines()                // at "from" included, at "to" not
@Test void aLessonListsReviewedHomework()             // added twice → listed once, with the lesson that set it; nobody is told
@Test void onlyEarlierWorkOfTheClassroomCanBeReviewed() // the teacher's other classroom → 404; same lesson → 400 SAME_LESSON; a student adding → 403
@Test void removingAReviewKeepsTheHomework()          // homework and submissions are unchanged
@Test void aStudentSeesOnlyTheirOwnReviewStatus()     // "results":null, and no classmate's name or ID in reviewedHomework
```

- [ ] **Step 2:** Run. Expected: fail. Add `"9"` to `MigrationTest`. In `ApiRoleTest` deny `DELETE FROM "submission"` and `UPDATE "submission" SET "student_id" = 'x'`.
- [ ] **Step 3:** Implement. Writes lock the classroom row, then the homework row `FOR UPDATE`. Always in this order, here and in Tasks 13 and 15. Insert submissions with SQL in these tests, because the endpoint comes next. Load a lesson list with its homework in two queries, not one per lesson.
- [ ] **Step 4:** Run `./mvnw verify`. Expected: pass. Commit: `Add the homework API`

### Task 13: Submissions in the API

**Files:**
- Create: `homework/{Submissions,SubmissionController}.java`
- Modify: `homework.yml`
- Test: `SubmissionsApiTest.java`

**Interfaces — produces:** `PUT /api/v1/homework/{id}/submission` with `{body, links}` → 200 `Submission`. 400 if both are empty, 403 `STUDENTS_ONLY` for the teacher, 409 `DEADLINE_PASSED`.

- [ ] **Step 1: Write `SubmissionsApiTest`**

```java
@Test void submittingTellsTheTeacher()               // version 1; one SUBMITTED row with the student's ID
@Test void resubmittingReplacesAndTellsAgain()       // version 2, later submittedAt, one row in submission, two notifications
@Test void sendingTheSameAgainChangesNothing()       // version 1, same submittedAt, one notification
@Test void aRetryAfterTheDeadlineIsStillSaved()      // submit, move due_at to the past with SQL, same content → 200; other content → 409 DEADLINE_PASSED
@Test void theDeadlineItselfIsTooLate()              // due_at = now() in SQL → 409
@Test void movingTheDeadlineReopensIt()
@Test void waitsForADeadlineThatIsBeingMoved()       // a test connection updates due_at to the past and holds the row; the submission waits; commit → 409
@Test void twoFirstSubmissionsLeaveOneRow()          // atOnce with the same content, 25 rounds: 200 and 200, version 1, one notification
@Test void workReturnsWhenAStudentRejoins()          // leave → submitting 404, teacher's list without them; rejoin → same submission
@Test void paperProgressIsUntouched()                // homework on a paper in the to-do list: GET /me/progress is identical before and after
@Test void accessIsChecked()
```

- [ ] **Step 2:** Run. Expected: fail.
- [ ] **Step 3:** Implement in one transaction:
  1. Lock the classroom row `FOR SHARE` and check membership, so that removing the student cannot overlap.
  2. Lock the homework row `FOR SHARE`.
  3. In a **new** statement, compare with the stored submission. Identical content returns it, whatever the deadline is.
  4. In the same new statement, read `due_at > statement_timestamp()`. A statement that waits for a lock keeps the time at which it started, so the time must not come from step 2.
  5. Write it, and notify only if a row comes back:

```sql
INSERT INTO "submission" ("homework_id", "student_id", "body", "links")
VALUES (:homeworkId, :studentId, :body, :links)
ON CONFLICT ("homework_id", "student_id") DO UPDATE
SET "body" = excluded."body", "links" = excluded."links",
    "version" = "submission"."version" + 1, "submitted_at" = statement_timestamp()
WHERE ("submission"."body", "submission"."links") IS DISTINCT FROM (excluded."body", excluded."links")
RETURNING "version"
```

- [ ] **Step 4:** Run `./mvnw verify`. Expected: pass. Commit: `Let students submit homework`

### Task 14: Homework on the site

**Files:**
- Create: `lib/{homework,homework-utils}.ts`, `lib/actions/homework-actions.ts`, `app/homework/[id]/{page,error,loading,student-view,submission-form,teacher-view}.tsx`, `app/classrooms/[id]/lessons/[lessonId]/homework/new/page.tsx`, `app/classrooms/[id]/lessons/[lessonId]/reviewed-homework.tsx`, `components/homework-form.tsx`
- Modify: `lesson-list.tsx`, the lesson page, `calendar-utils.ts`, `month-grid.tsx`, `upcoming-list.tsx`, `notification-utils.ts`, `docs/architecture.md`, `tests/e2e/api-outage.spec.ts`
- Test: `lib/homework-utils.test.ts`, `tests/e2e/homework.spec.ts`

**Interfaces — produces:**
- `homeworkStatus(summary, now): { label: string; tone: "neutral" | "warning" | "success" }`. For students: "Not submitted", "Missed" after the deadline, "Submitted", "Graded". For teachers: "2 of 3 submitted".
- Actions: `saveHomework(id, lessonId, input)`, `editHomework(id, input)`, `deleteHomework(id)`, `submitHomework(id, { body, links })`, `addReviewedHomework(lessonId, homeworkId)`, `removeReviewedHomework(lessonId, homeworkId)`
- Links from notifications: `/homework/<id>`, and `/homework/<id>?student=<id>` for `SUBMITTED`

- [ ] **Step 1: Write the tests.** Unit: each status, at one second before and after the deadline. `homework.spec.ts`:

```ts
test("a teacher sets a past paper and the total is filled in")  // Paper 12 Oct/Nov 2022 in an IGCSE classroom → its max_mark, which can be changed
test("a Maths lesson offers no past papers")
test("a student submits text and a link, then replaces them")
test("after the deadline the form is gone and the page says why") // deadline moved with sql
test("a form that was open when the deadline passed keeps the text and explains") // DEADLINE_PASSED
test("completing the paper elsewhere does not submit the homework, and the reverse")
test("deadlines appear in the calendar as Due with a dashed outline")
test("a teacher opens a submission from the notification")
test("a teacher adds homework from an earlier lesson to Homework reviewed") // it names that lesson and links to the homework
test("a student sees only their own status in Homework reviewed")          // the page source has no classmate's status
```

In `api-outage.spec.ts`: the answer to a submission is lost → the text stays, trying again shows it as submitted, and the teacher has one notification. An expired session keeps the text in the tab.

- [ ] **Step 2:** Run. Expected: fail.
- [ ] **Step 3:** Implement. The paper picker reads `getPaperCatalogue` for the program of the lesson's subject. Selecting a paper shows `describePaper` and the question paper link, never the mark scheme. Under the links field: "Check that your teacher can open each link." The deadline and its time zone are shown above the submit button. On the lesson page, **Homework reviewed** comes before the content and new homework after it. Its picker lists the homework of the classroom's other lessons from `GET /classrooms/{id}/lessons`, newest lesson first, without what is already added. Students do not see the section when it is empty.
- [ ] **Step 4:** Run all site checks. Expected: pass. Commit: `Add homework and submissions`

---

# Release 5: Grading

### Task 15: Grading in the API

**Files:**
- Create: `V10__add_grades.sql`, `homework/{Grades,GradeController}.java`
- Modify: `homework/{Homework,Submissions}.java`, `lessons/Lessons.java`, `homework.yml`, `lessons.yml`, `api-role.sql`, `ApiRoleTest.java`, `MigrationTest.java`
- Test: `GradesApiTest.java`

**Interfaces — produces:**
- `Submission` gains `grade: {marks, feedback, gradedAt} | null`. `toGradeCount` counts submissions without a grade. In `reviewedHomework`, each teacher result gains `marks`, and students get their own `marks` beside `status`. Both are null without a grade.
- `PUT /api/v1/homework/{id}/submissions/{studentId}/grade` with `{version, marks, feedback}` → 200 `Submission`. 400 for marks outside 0 to the total, 404 if there is no submission or the student is not in the classroom, 409 `NEW_VERSION`.
- `DELETE …/grade` → 204, repeatable. It also deletes that student's unread `GRADED` notifications for this homework
- `Notifications.tellGraded(UUID homeworkId, String studentId): void`
- `PUT …/submission` now answers 409 `GRADED`, and `PATCH /homework/{id}` answers 409 `TOTAL_LOCKED`

```sql
ALTER TABLE "submission"
    ADD COLUMN "marks" INTEGER CHECK ("marks" >= 0),
    ADD COLUMN "feedback" TEXT,
    ADD COLUMN "graded_at" TIMESTAMPTZ,
    ADD CHECK (("marks" IS NULL) = ("graded_at" IS NULL) AND ("feedback" IS NULL) = ("graded_at" IS NULL));
```

Grants: `UPDATE ("marks", "feedback", "graded_at")` on `submission`.

- [ ] **Step 1: Write `GradesApiTest`**

```java
@Test void gradingTellsOnlyThatStudent()
@Test void marksMustFitTheTotal()                  // 0 and the total → 200; -1, total + 1, 12.5, null → 400
@Test void aGradedStudentCannotResubmit()          // before the deadline → 409 GRADED; classmates still can; identical content → 200
@Test void correctingAGradeTellsAgain()            // the same marks and feedback → no second notification
@Test void removingAGradeReopensIt()               // open deadline → submitting works; passed → 409 DEADLINE_PASSED; nobody is told
@Test void anOldVersionCannotBeGraded()            // grade version 1 after a resubmission → 409 NEW_VERSION, no grade saved
@Test void gradingAndResubmittingDoNotOverlap()    // atOnce, 25 rounds: 200/409 or 409/200; a saved grade always belongs to the stored version
@Test void theTotalIsLockedWhileAnythingIsGraded() // atOnce(grade with the full total, lower the total) never leaves marks above the total
@Test void aStudentNeverSeesAClassmatesGrade()     // in the homework, the lesson, its reviewed homework, the calendar and notifications
@Test void reviewedHomeworkShowsCurrentMarks()     // null, then 58 after grading, then 60 after a correction
@Test void studentsCannotGrade()                   // 403; another teacher → 404
@Test void gradesDoNotBecomeAttempts()             // attempt and user_paper unchanged
```

- [ ] **Step 2:** Run. Expected: fail. Add `"10"` to `MigrationTest`.
- [ ] **Step 3:** Implement. Grading locks the classroom and homework rows `FOR SHARE`, then the submission `FOR UPDATE`. Add `"submission"."graded_at" IS NULL` to the `WHERE` of the upsert in Task 13. If it returns no row, read the submission again: identical content is saved, a grade is `GRADED`.
- [ ] **Step 4:** Run `./mvnw verify`. Expected: pass. Commit: `Add grading to the API`

### Task 16: Grading on the site

**Files:**
- Create: `app/homework/[id]/{grade-form,grade-view}.tsx`
- Modify: `app/homework/[id]/{page,teacher-view,student-view}.tsx`, `homework-actions.ts`, `homework-utils.ts`, `lesson-list.tsx`, `reviewed-homework.tsx`, `notification-utils.ts`
- Test: additions to `homework-utils.test.ts`, `tests/e2e/grading.spec.ts`

**Interfaces — produces:** `gradeSubmission(homeworkId, studentId, { version, marks, feedback })`, `removeGrade(homeworkId, studentId)`, `readMarks(value: string, total: number): number | null`. The chosen student is in the URL as `?student=<id>`.

- [ ] **Step 1: Write `grading.spec.ts`**

```ts
test("a teacher grades one student and continues with the next") // after saving, the next "To grade" student is one click away
test("the student sees marks and feedback, and no form")         // "58 / 75"
test("a resubmission while grading shows the new version and keeps the typed feedback") // NEW_VERSION
test("removing a grade asks first and lets the student submit again")
test("a classmate's page contains neither the grade nor the feedback")
test("the grading page works with the keyboard and at 390 pixels")
test("Homework reviewed shows all marks to the teacher and only their own to a student") // "An 58/75", "Chi not submitted"
```

- [ ] **Step 2:** Run. Expected: fail. Implement the three columns from the approved mockup, stacked on narrow screens. Beside **Save grade**, say "{name} can't resubmit after this." The classroom page shows "1 to grade" or "All graded".
- [ ] **Step 3:** Run all site checks. Expected: pass. Commit: `Let teachers grade homework`

### Task 17: The whole journey, and the documents

**Files:**
- Create: `tests/e2e/classroom-journey.spec.ts`
- Modify: `docs/architecture.md`, `README.md`, `docs/evidence/classrooms.md`

- [ ] **Step 1: Write one test** with a teacher in Hanoi and a student in London, using only the interface: sign up, choose roles, create a classroom, join by link, add a lesson, move it with a message, read the notification, set homework, submit, resubmit, grade, read the feedback, and review that homework in the next lesson. Check the calendar of both after each change.
- [ ] **Step 2:** Run it. It should pass without changes to the code. If it does not, fix the cause in the task that owns it.
- [ ] **Step 3:** Check the spec's "It fails if" list by hand against the built site, and record each result with the commit in `docs/evidence/classrooms.md`.
- [ ] **Step 4:** Update the README feature list and the diagram in `docs/architecture.md`. Run every check on both sides. Expected: pass.
- [ ] **Step 5:** Commit: `Test the classroom journey and document it`
