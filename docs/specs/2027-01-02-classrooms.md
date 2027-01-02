# Classrooms for tutors and their students

Approved design • 2 January 2027 • [Implementation plan](../plans/2027-01-02-classrooms.md)

Private tutors plan lessons, set homework from them, and grade what comes back, all on the site their students already use for past papers. Students see their lessons, deadlines and feedback in one place. Everyone else keeps using the site exactly as today.

Points marked † were filled in while writing this document and were approved with it. So were the goals below and the details under Technical design, How it is tested and Known consequences.

## Goals and limits

**It works if** a tutor can run a week of lessons without another tool for scheduling, homework or grades, and a student can always answer "what is next, what is due, and how did I do?"

**It fails if** any of these happen, even when the rest works:

- A student sees another student's submission, grade or feedback.
- A submission is lost, or shown as saved when it was not.
- Homework changes a student's own paper progress, or the reverse.
- Public pages stop being static, or someone without a classroom has to deal with classrooms.

**Not in this version:** file uploads, submission history, repeating lessons, emails, replies to announcements, homework drafts, homework for only some students, averages, several teachers in one classroom, and detecting that a linked document changed after the deadline.

The A-Level Maths paper list is a separate project with its own design. Classrooms only need "A-Level Maths" as a subject.

## Roles

- Everyone chooses **Teacher** or **Student** when signing up. The choice is permanent: there is no button to switch, and an account has one role.
- A teacher sees everything on the site today, and can also create classrooms and lessons, set homework and grade it. A teacher cannot join a classroom.
- A student sees everything on the site today, and the classrooms they have joined.
- † The choice is its own step right after signing up, because Google and GitHub sign-ups never show the sign-up form. It asks for confirmation, since it cannot be undone. Nobody has a role until they answer. Someone who came from an invitation finds **Student** already selected, and still confirms it.
- † Accounts that exist today have no role. They are asked once, when they next sign in or open their profile, Classrooms or Calendar. Past papers and public pages never ask.
- † If someone chose the wrong role, the site's owner can correct it in the database, or they can sign up with another email address.

## Classrooms

- A classroom has a name, one teacher, one or more students and one or more subjects: CS IGCSE, CS A-Level or Maths A-Level. Every lesson has one of those subjects, and its homework has the same one.
- Lessons, homework and announcements go to the whole classroom.
- Students join at once, with a link or an 8-character code. The teacher can replace both together, which stops the old ones, and can remove a student.
- A student who joins late sees everything posted before.
- Students see the teacher's and classmates' names, never emails, submissions, grades or feedback. † The teacher also sees names only.
- A student can leave. Leaving and being removed do the same thing: access ends, submissions and grades are kept but hidden, and they return if the student joins again. Only the membership row is deleted.
- A classroom can be deleted only while it has no students and no lessons, so finished classes stay in the list. † A subject cannot be removed while a lesson uses it.
- † Limits: 50 classrooms per teacher and 50 students per classroom.

### Joining safely

- The code has 8 characters, shown as `K7MP-4XQD`. It uses capital letters and digits without I, L, O, 0 and 1, which are easy to confuse. Capitals, spaces and the hyphen do not matter when typing it.
- That gives about 850 billion codes. Even with 50 classrooms and 100 tries a second, finding one would take about five years on average, so wrong codes need no limit.
- † The link holds a long random value instead of the code, so it cannot be guessed.
- † The link opens a page with the classroom's name, the teacher's name and a **Join** button. Opening it never joins by itself. Someone signed out signs in or signs up first, chooses a role if they have none, then returns to this page.

## Lessons

- The teacher creates a lesson with a subject, title, objectives, content, links, start and end. † Only the title, subject and times are required. Everything can be changed during or after the lesson.
- Everyone sees times in their own time zone.
- A lesson can be moved or canceled. A canceled lesson stays visible, crossed out.
- Moving or canceling posts an announcement by itself, with an optional message from the teacher. † It is not posted if both the old and new start are in the past, because that only corrects the record.
- Creating a lesson tells nobody. † Nor does changing its text.
- † A lesson lasts at most 8 hours. Canceling is final. Homework in a canceled lesson stays open.
- A lesson created by mistake can be deleted while it has no homework, new or reviewed. This also removes its automatic announcements, and tells nobody. The confirmation says so, and suggests canceling if students are expecting the lesson.

### Homework reviewed

A lesson often starts with homework from an earlier one. So that the lesson lists everything done in it, the teacher can add existing homework to its **Homework reviewed** section.

- The teacher picks one or more homeworks of the same classroom. † Not homework set in this same lesson, which is already listed there.
- The teacher sees every current student's status and marks. Each student sees only their own.
- Marks are read when the page opens, so grading during the lesson shows here too.
- It is only a link. The homework stays with the lesson that set it, and removing the link deletes nothing. Adding or removing it tells nobody.

```text
Logic gates                              Thu 7 Jan, 17:00-18:30

HOMEWORK REVIEWED                                [Add homework]
  Paper 12 Oct/Nov 2022        from the lesson on Fri 1 Jan
  An 58/75     Ben 61/75     Chi not submitted
CONTENT
  AND, OR and NOT gates, truth tables
NEW HOMEWORK
  Logic gates worksheet        due Wed 13 Jan, 18:00
```

## Announcements

- A short text from the teacher to the classroom, newest first. The teacher can edit the text or delete the announcement. † Neither notifies anyone.
- An automatic announcement stores the old and new times, not a finished sentence. So each student reads them in their own time zone.

## Homework

- Homework belongs to a lesson. It has a title, instructions, links, a total mark and a deadline with a time. Students see it as soon as it is posted.
- It can point to one past paper on the site. This is a shortcut: it never reads or changes the student's to-do list, completed papers or attempts. † Choosing a paper fills in its maximum mark as the total, which the teacher can change.
- † Changing the deadline requires a future time, and tells the students. The total cannot change while any submission is graded. Homework can be deleted only while it has no submissions.

### Submitting

- A submission is text, links or both. A new one replaces the old one.
- It is accepted only before the deadline, † by the server's clock, and only while it is not graded. Moving the deadline reopens it for everyone who is not graded.
- † Sending exactly the same submission again changes nothing and notifies nobody, so retrying after a timeout is safe.
- † If saving fails, the form keeps what the student typed.

### Grading

- The teacher sees every current student as not submitted, to grade, or graded, and enters marks from 0 to the total with optional feedback. † Marks are whole numbers, as in attempts.
- Grading locks that student's homework, even before the deadline. The teacher can correct a grade, or remove it so that the student can submit again while the deadline is open.
- † Only a submission can be graded.
- † If the student resubmits while the teacher is reading the earlier version, saving the grade is refused and the new version is shown. Otherwise the grade would lock work the teacher has not seen.
- Only that student and the teacher see the grade and feedback.

## Notifications

| Who | Is told when |
|---|---|
| Teacher | A student joins a classroom, † also when they rejoin |
| Teacher | A student submits or resubmits |
| Students | An announcement is posted, including automatic ones |
| Students | Homework is posted |
| Students | A deadline moves |
| That student | Their work is graded, † or the grade is corrected |

- A bell in the navigation bar shows the number of unread notifications. It opens the † latest 30. Choosing one marks it as read and opens what it is about. † There is also **Mark all as read**.
- The number updates when a page opens and every 45 seconds. Checks stop while the tab is hidden and run at once when it is shown again.
- † Every event adds its own notification, including each resubmission, moved deadline and corrected grade. Grouping repeats can be added later without changing stored data.
- † A student who leaves or is removed loses that classroom's notifications.

## Screens

**Classrooms** and **Calendar** appear in the navigation bar only for signed-in people.

| Page | Teacher | Student |
|---|---|---|
| `/welcome` | † Choose a role, once | The same |
| `/classrooms` | Their classrooms, **New classroom** | Their classrooms, a field for the code |
| `/classrooms/[id]` | Lessons with homework, announcements, students, invitation | The same, with their own homework status and no controls |
| `/classrooms/[id]/lessons/[lessonId]` | Lesson details, homework reviewed with everyone's marks, edit, move, cancel, delete, add homework | Lesson details, homework reviewed with their own marks, homework |
| `/homework/[id]` | Students on the left, submission, marks and feedback | Instructions, their submission, grade and feedback |
| `/calendar` | All their classrooms, **New lesson** | All their classrooms |
| `/join/[token]` | An explanation that teachers cannot join | Classroom and teacher name, **Join** |

**The classroom page puts lessons first.** Each homework sits under its lesson. Upcoming lessons come before past ones. On narrow screens the side column moves below.

```text
IGCSE CS Group  [CS IGCSE]             [Invite students] [New lesson]

UPCOMING                                        | ANNOUNCEMENTS  [Post]
  Logic gates        Sat 9 Jan, 10:00-11:30     |  Lesson moved to
                                 [Add homework] |  Sat 10:00
PAST                                            |
  Binary and hexadecimal     Tue 5 Jan, 19:00   | STUDENTS (3)
    Paper 12 Oct/Nov 2022    due Fri 8, 18:00   |  An
    2 of 3 submitted         1 to grade         |  Ben, Chi
```

**The calendar** opens as a month on computers and as an upcoming list on phones, with a switch between them. Weeks start on Monday. Each classroom has its own color, homework has a dashed outline and the word "Due", and canceled lessons are crossed out, so color is never the only signal. A filter shows one classroom. † The list covers the next 30 days.

## Approaches considered

**Where the feature lives.** In the existing Spring API and PostgreSQL database. Reading the database from Next.js would break the rule that the API owns this data, and a separate service would be another thing to host for no benefit.

**How notifications are stored.**

| Approach | For | Against |
|---|---|---|
| **One row per person, saved with the change** (chosen) | Never one without the other. Read state for each item. Counting is a small indexed query | More rows, which is negligible at this size |
| Worked out when someone looks | Nothing extra to store | No read state for each item. Every check searches four kinds of data |
| A queue and a background worker | Suits emails and very large classes | Another part that can fail, on a free server that sleeps |

**How the bell updates.** It asks every 45 seconds. Holding requests open (long polling) would be faster, but Vercel bills memory while a request waits. The free plan includes [360 GB-hours a month](https://vercel.com/docs/functions/usage-and-pricing) and each instance [has 2 GB](https://vercel.com/docs/functions/limitations), so about 180 hours with at least one tab open would use it up. Vercel can then pause the whole site.

## Technical design

### Data

Names are in snake case, as in `attempt`. IDs of things people create are UUIDs made by the browser, so sending a form twice saves it once. All times are `TIMESTAMPTZ`. Links are `TEXT[]`.

```mermaid
erDiagram
  user ||--o| user_role : chooses
  user ||--o{ classroom : teaches
  classroom ||--|{ classroom_subject : covers
  classroom ||--o{ classroom_student : has
  user ||--o{ classroom_student : joins
  classroom ||--o{ lesson : has
  classroom ||--o{ announcement : has
  lesson ||--o{ homework : has
  lesson ||--o{ announcement : "moved or canceled"
  paper ||--o{ homework : "shortcut"
  lesson }o--o{ homework : reviews
  homework ||--o{ submission : receives
  user ||--o{ submission : sends
  user ||--o{ notification : receives
```

| Table | Columns that matter |
|---|---|
| `user_role` | `user_id` (key), `role` (`TEACHER` or `STUDENT`). No row means not chosen yet. The API may add a row but not change one |
| `classroom` | `teacher_id`, `name`, `join_code` (8 characters without the hyphen, unique), `join_token` (128 random bits, unique) |
| `classroom_subject` | `classroom_id`, `subject` (key). `lesson` refers to both, so a subject in use cannot be removed |
| `classroom_student` | `classroom_id`, `student_id` (key), `joined_at` |
| `lesson` | `classroom_id`, `subject`, `title`, `objectives`, `content`, `links`, `starts_at`, `ends_at`, `canceled_at` |
| `announcement` | `classroom_id`, `kind` (`POST`, `LESSON_MOVED`, `LESSON_CANCELED`), `body`, `lesson_id`, old and new start and end |
| `homework` | `lesson_id`, `title`, `instructions`, `links`, `paper_id`, `total_marks`, `due_at` |
| `lesson_reviewed_homework` | `lesson_id`, `homework_id` (key) |
| `submission` | `homework_id`, `student_id` (key), `body`, `links`, `version`, `submitted_at`, `marks`, `feedback`, `graded_at` |
| `notification` | `user_id`, `kind`, `classroom_id`, `announcement_id`, `homework_id`, `student_id`, `created_at`, `read_at` |

- Check constraints hold what one row can prove: an end after the start, marks that are not negative, marks and `graded_at` both set or both empty, and the right references for each kind. The API checks the rest.
- `submission` refers to the user, not to `classroom_student`, so that removing a student keeps their work.
- `version` starts at 1 and grows with each resubmission. A grade names the version it is for.
- `notification` has an index on `user_id` for unread rows only, and one on `user_id` and ID for the list.
- The tables are new, so no existing data changes. Use the next free migration number: search may add one first.

### API

| Endpoint | Who |
|---|---|
| `GET` and `PUT /api/v1/me/role`. Sending the same role again is fine, another one gets 409 | Anyone signed in |
| `GET /api/v1/classrooms`, `GET /{id}` | Members |
| `PUT /api/v1/classrooms/{id}`, `PATCH`, `DELETE`, `POST /{id}/invitation` | Teacher |
| `GET /api/v1/invitations/{token}`, `POST /api/v1/me/classrooms` with a code or token | Student |
| `DELETE /api/v1/classrooms/{id}/students/{studentId}` | Teacher, or that student |
| `PUT /api/v1/classrooms/{id}/lessons/{lessonId}`, `GET` and `PATCH` and `DELETE /api/v1/lessons/{id}`, `POST /{id}/cancel` | Teacher writes, members read |
| `PUT /api/v1/classrooms/{id}/announcements/{announcementId}`, `PATCH` and `DELETE /api/v1/announcements/{id}` | Teacher |
| `PUT /api/v1/lessons/{id}/homework/{homeworkId}`, `GET`, `PATCH` and `DELETE /api/v1/homework/{id}` | Teacher writes, members read |
| `PUT` and `DELETE /api/v1/lessons/{id}/reviewed-homework/{homeworkId}` | Teacher |
| `PUT /api/v1/homework/{id}/submission` | Student |
| `PUT` and `DELETE /api/v1/homework/{id}/submissions/{studentId}/grade` | Teacher |
| `GET /api/v1/me/calendar?from=&to=` | Members, at most 100 days |
| `GET /api/v1/me/notifications`, `GET /unread-count`, `POST /{id}/read`, `POST /read?upTo=` | The owner |

- Packages by feature: `classrooms`, `lessons`, `announcements`, `homework`, `notifications`, `calendar`. The others ask `classrooms` whether the user is the teacher or a member, so the rule is written once.
- Something that does not exist and something the user may not see both answer 404. A student trying to do something only teachers can, in a classroom they belong to, gets 403. A closed deadline, graded work or an old version gets 409 with a reason the site can recognize.
- "Mark all as read" sends the newest ID on screen, so a notification that arrives at that moment stays unread.
- Each release adds its contract to `backend/openapi/`.

### Changes at the same moment

| Situation | Protection |
|---|---|
| A student submits while the teacher moves the deadline or deletes the homework | Submitting takes a shared lock on the homework row, the teacher an exclusive one. The time is read after the lock |
| A student resubmits while the teacher grades | Both lock the submission row. The grade names a version, and a submission is refused once graded |
| The first submission is sent twice | The key allows one row. Identical content changes nothing |
| Two tabs choose different roles | The key allows one row. The second gets 409 and shows the saved role |
| Two students take the last place, or one joins while being removed | Joining and removing lock the classroom row |
| Something is posted while a student is removed | Posting locks the classroom row before choosing who is told |

A change and its notifications are one transaction.

### Access to accounts

The API can read nothing about accounts today. It gets `SELECT` on only the `id` and `name` columns of `user`, in `api-role.sql`. Emails, sessions and passwords stay out of reach, and `ApiRoleTest` proves it.

### Site

- Pages are Server Components that call the API through `lib/api.ts`. Changes are Server Actions that check the session and validate every input. New code follows the current layout. Moving to `src/` stays a separate task.
- Times are shown in the browser, because the server does not know the visitor's time zone. Forms turn local times into UTC and name the time zone beside the field.
- The calendar asks for more days than the grid shows, then places items by local date, so nothing at the edges goes missing.
- The bell calls a route handler in Next.js, which calls the API: the browser still never does. Like the account link, it reads the session in the browser, so public pages stay static. If a check fails, the last number stays and the next check is 45 seconds later.
- After signing in from an invitation, the site returns only to a `/join/` address it has validated. Any other value is ignored, so the link cannot send people to another site.
- Text is shown as plain text with its line breaks. Links must be `http` or `https` and open in a new tab without access to this one.
- No new dependency. The month grid is small enough to write.

† Limits: names and titles 200 characters, announcements and lesson messages 2,000, feedback 5,000, other long text 10,000, 10 links of 2,000 characters each, totals from 1 to 1,000.

## Releases

Each release is useful by itself and follows the [usual order](../plans/2027-01-02-roadmap.md): migration and grants, then the API, then the site in a separate pull request.

| | Release | Delivers |
|---|---|---|
| 1 | Classrooms | Roles, classrooms, invitations, joining, leaving, removing |
| 2 | Lessons | Lessons in the classroom, the calendar. Moving and canceling tell nobody yet |
| 3 | Announcements | Posts, automatic lesson messages, notifications and the bell |
| 4 | Homework | Homework, submissions, homework reviewed in a lesson, deadlines in the calendar, their notifications |
| 5 | Grading | Marks, feedback, marks in homework reviewed, locking and their notifications |

This builds on the attempts release, which changed the profile and `api-role.sql`.

## How it is tested

- **Access:** for every endpoint, a signed-out caller, another teacher, a student from another classroom, a removed student and a classmate. Run with the real database permissions, like all API tests.
- **Same moment:** each row of the table above, with two real transactions.
- **Time:** a submission just before and at the deadline, lessons across a clock change, and a teacher and student in different time zones who see the same lesson.
- **Failure:** saving without an answer and trying again creates one lesson, one submission and one set of notifications.
- **Separation:** submitting homework for a paper leaves to-do, completed and attempts unchanged, and the reverse.
- **Bell:** it checks every 45 seconds, not in a hidden tab, and at once on return. Public pages are still static.
- **In the browser:** one test follows a teacher and a student from invitation to feedback. Keyboard use and narrow screens are checked on each page.

## Known consequences

- While anyone has the site open and visible, the 45-second checks keep the API and the database awake, which uses their free hours. Measure this after release 3.
- A student can still edit a linked document after the deadline.
- A teacher cannot open a link that the student did not share. † The submission form reminds them to check.
- Names are whatever people typed when they signed up, so a teacher may have to ask who someone is.

## Left to the implementation

Exact wording, form layout, the order of fields, the color palette for classrooms, and how the code is split into files.
