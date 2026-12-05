# EduCore Learning Management System (EduCore LMS)

[![CI](https://github.com/failuresoul/Educore-LMS/actions/workflows/ci.yml/badge.svg)](https://github.com/failuresoul/Educore-LMS/actions/workflows/ci.yml)
[![CD - Deploy to Render](https://github.com/failuresoul/Educore-LMS/actions/workflows/deploy.yml/badge.svg)](https://github.com/failuresoul/Educore-LMS/actions/workflows/deploy.yml)
[![Java 21](https://img.shields.io/badge/Java-21-orange.svg)](https://adoptium.net/)
[![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5-brightgreen.svg)](https://spring.io/projects/spring-boot)

**EduCore LMS** is a production-ready, role-based Learning Management System built with Java 21, Spring Boot 3.5, PostgreSQL, and a Bootstrap 5 web interface. It provides end-to-end academic workflows—including stateless JWT authentication, course and module authoring, student enrollments, protected study material downloads, assignments with late-penalty grading, timed quizzes with automated grading, global and course notices, Q&A discussion forums, multi-channel notifications, and KUET-scale student progress tracking—engineered around six GoF design patterns and backed by automated CI/CD deployment to Render.

- **Live Production URL:** `https://educore-lms-vmf2.onrender.com` *(replace if redeployed to another host)*
- **Live Swagger UI:** `https://educore-lms-vmf2.onrender.com/swagger-ui.html`
- **Live Health Check:** `https://educore-lms-vmf2.onrender.com/actuator/health`

### Team Members & Responsibilities

| Member | Role | Key Responsibilities |
|---|---|---|
| **Nurul Absar Shadik** | Team Lead | Project architecture, `SecurityConfig` & JWT auth, Global Exception Handling, Admin User Management, `GradeScale` (Singleton), Role Dashboards (`DashboardFactory`), Static Frontend Shell, Docker & Compose, CI/CD (`build-test.yml`, `ci.yml`, `deploy.yml`), Render production config, Security Audit & Documentation |
| **Sufian** | Backend & Frontend Developer | Courses & Modules, Student Enrollments, File Storage (`StorageService` Adapter), Study Materials (`MaterialAccessProxy`, `FileTypeFlyweightFactory`), Assignments, Submissions & Grading, Student Progress & CGPA Analytics |
| **Farhad** | Backend & Frontend Developer | Quizzes & Question Bank, Quiz Attempts & Auto-Grading (`QuestionGraderFactory`), Notice Board, Discussion Forum (Threads, Posts, Q&A Accepted Answers), Notifications (`Notification` × `NotificationChannel` Bridge) |

---

## 2. Features by Role

| Role | Capabilities |
|---|---|
| **ADMIN** | Platform-wide dashboard (users per role, total courses, total enrollments, latest 5 users); full user CRUD (`GET`, `POST`, `PUT`, `PATCH` roles/status, `DELETE` with self-delete protection); global & course notices; full oversight across courses, materials, assignments, submissions, quizzes, forums, and student progress. |
| **TEACHER** | Teacher dashboard (owned courses, active enrollment counts, pending submissions); create/update/publish/delete courses and reorder modules; upload/manage study materials; create/publish assignments and grade student submissions (with automatic late penalty & KUET letter grade); author quizzes/questions and view all attempts; post/pin course notices; moderate & lock forum threads; view course student progress. |
| **STUDENT** | Student dashboard (enrolled courses, upcoming deadlines, overall grade); browse published courses and enroll/drop; download course materials (protected by enrollment proxy); view upcoming assignments, submit/resubmit work, and check grades/feedback; take timed quizzes (with 30s grace period and auto-grading); read notices and in-app notifications; participate in Q&A forums and accept answers on own questions; track per-course progress, CGPA, and pending tasks. |

---

## 3. Tech Stack

| Layer | Technology |
|---|---|
| **Language & Runtime** | Java 21 (Eclipse Temurin) |
| **Framework** | Spring Boot 3.5.16 (`web`, `data-jpa`, `security`, `validation`, `actuator`) |
| **Authentication** | Stateless JWT via `jjwt` 0.13.0 + BCrypt (`strength=12`) + Token Denylist |
| **Database** | PostgreSQL 16 (production & Docker dev), H2 in-memory `MODE=PostgreSQL` (`test` profile) |
| **File Storage** | Local Filesystem (`LocalFileStorageAdapter`) & Cloudinary (`CloudinaryStorageAdapter`, SDK 2.6.0) |
| **API Docs** | Springdoc OpenAPI / Swagger UI 2.10.1 (`/swagger-ui.html`, `/v3/api-docs`) |
| **Frontend** | Static HTML5 + Bootstrap 5 CDN + Vanilla JS (`src/main/resources/static/`, zero build step) |
| **Testing & Coverage** | JUnit 5, Mockito, Spring Boot Test, MockMvc, Spring Security Test, Surefire (`*Test`), Failsafe (`*IT`), JaCoCo 0.8.13 |
| **Containerization & CI/CD** | Multi-stage `Dockerfile`, `docker-compose.yml`, GitHub Actions, Render (`render.yaml`) |

---

## 4. Architecture Diagram

```mermaid
flowchart LR
    Browser["Browser / API Client<br/>(Bootstrap 5 + Vanilla JS)"] -->|"HTTPS / REST + JWT"| SecFilter

    subgraph SpringBoot["Spring Boot Application (Java 21)"]
        SecFilter["JWT Security Filter<br/>& Method @PreAuthorize"] --> Controllers["REST Controllers<br/>(DTO records only)"]
        Controllers --> Services["Domain Services<br/>(Ownership & Business Logic)"]
        Services --> Repositories["Spring Data JPA<br/>Repositories"]
        Services --> StorageAdapter["StorageService<br/>(Adapter Interface)"]
    end

    Repositories -->|"JDBC / HikariCP"| Postgres[("PostgreSQL 16<br/>(educore-db)")]
    StorageAdapter -->|"FILE_STORAGE_TYPE=local"| LocalDisk[("Local Disk<br/>/app/uploads")]
    StorageAdapter -->|"FILE_STORAGE_TYPE=cloudinary"| Cloudinary["Cloudinary Cloud Storage<br/>(Production)"]

    subgraph CICD["CI/CD Pipeline"]
        GHA["GitHub Actions<br/>(ci.yml & deploy.yml)"] -->|"Deploy Hook POST<br/>+ /actuator/health Poll"| Render["Render Docker Web Service<br/>(educore-lms)"]
    end

    Render -.-> SpringBoot
```

---

## 5. Entity-Relationship (ER) Diagram

Generated directly from the JPA `@Entity` classes under `com.educore.lms`:

```mermaid
erDiagram
    users {
        bigint id PK
        string full_name
        string email UK
        string password
        boolean enabled
        timestamp created_at
        timestamp updated_at
    }
    roles {
        bigint id PK
        string name UK
    }
    user_roles {
        bigint user_id FK
        bigint role_id FK
    }
    courses {
        bigint id PK
        string code UK
        string title
        text description
        double credit
        boolean published
        bigint teacher_id FK
    }
    course_modules {
        bigint id PK
        string title
        text description
        int position
        bigint course_id FK
    }
    enrollments {
        bigint id PK
        bigint student_id FK
        bigint course_id FK
        timestamp enrolled_at
        string status
    }
    materials {
        bigint id PK
        string title
        text description
        bigint module_id FK
        string type
        string storage_key
        string original_file_name
        string content_type
        bigint size_bytes
        string file_extension
        string external_url
        bigint uploaded_by_id FK
    }
    assignments {
        bigint id PK
        string title
        text instructions
        bigint course_id FK
        timestamp due_at
        double max_marks
        boolean allow_late_submission
        double late_penalty_percent
        boolean published
        string storage_key
    }
    submissions {
        bigint id PK
        bigint assignment_id FK
        bigint student_id FK
        string storage_key
        string original_file_name
        timestamp submitted_at
        boolean late
        string status
        double marks_obtained
        double final_marks
        string letter_grade
        text feedback
        bigint graded_by_id FK
    }
    quizzes {
        bigint id PK
        string title
        text instructions
        bigint course_id FK
        timestamp opens_at
        timestamp closes_at
        int time_limit_minutes
        int max_attempts
        boolean shuffle_questions
        boolean published
    }
    questions {
        bigint id PK
        bigint quiz_id FK
        text text
        string type
        double marks
        int position
    }
    question_options {
        bigint id PK
        bigint question_id FK
        string text
        boolean correct
        int position
    }
    quiz_attempts {
        bigint id PK
        bigint quiz_id FK
        bigint student_id FK
        int attempt_number
        timestamp started_at
        timestamp submitted_at
        double score
        double percentage
        string letter_grade
        string status
    }
    attempt_answers {
        bigint id PK
        bigint attempt_id FK
        bigint question_id
        double marks_awarded
    }
    notices {
        bigint id PK
        string title
        text content
        bigint course_id FK
        bigint author_id FK
        boolean pinned
        string priority
        timestamp published_at
        timestamp expires_at
    }
    forum_threads {
        bigint id PK
        bigint course_id FK
        bigint author_id FK
        string title
        text body
        string type
        boolean resolved
        boolean locked
        timestamp last_activity_at
    }
    forum_posts {
        bigint id PK
        bigint thread_id FK
        bigint author_id FK
        text body
        boolean accepted_answer
        timestamp edited_at
    }
    notifications {
        bigint id PK
        bigint recipient_id FK
        string title
        text body
        string link
        string type
        boolean read
        timestamp created_at
    }

    users ||--o{ user_roles : "has"
    roles ||--o{ user_roles : "assigned_to"
    users ||--o{ courses : "teaches"
    users ||--o{ enrollments : "enrolls"
    courses ||--o{ enrollments : "has"
    courses ||--o{ course_modules : "contains"
    course_modules ||--o{ materials : "holds"
    users ||--o{ materials : "uploads"
    courses ||--o{ assignments : "defines"
    assignments ||--o{ submissions : "receives"
    users ||--o{ submissions : "submits"
    users ||--o{ submissions : "grades"
    courses ||--o{ quizzes : "includes"
    quizzes ||--o{ questions : "contains"
    questions ||--o{ question_options : "offers"
    quizzes ||--o{ quiz_attempts : "attempted_in"
    users ||--o{ quiz_attempts : "takes"
    quiz_attempts ||--o{ attempt_answers : "records"
    courses |o--o{ notices : "announces"
    users ||--o{ notices : "authors"
    courses ||--o{ forum_threads : "hosts"
    users ||--o{ forum_threads : "starts"
    forum_threads ||--o{ forum_posts : "contains"
    users ||--o{ forum_posts : "writes"
    users ||--o{ notifications : "receives"
```

---

## 6. Design Patterns

Six GoF design patterns are implemented across EduCore LMS (see also [docs/patterns/adapter-proxy-flyweight.md](docs/patterns/adapter-proxy-flyweight.md) and [docs/patterns/bridge-factory.md](docs/patterns/bridge-factory.md)):

| # | Pattern | Primary Class(es) | Problem It Solves |
|---|---|---|---|
| 1 | **Singleton** | [`GradeScale`](src/main/java/com/educore/lms/common/util/GradeScale.java) (+ Spring `@Service` beans) | Guarantees a single, thread-safe, serialization-safe KUET grading table shared consistently by quizzes, assignments, and progress. |
| 2 | **Factory** | [`DashboardFactory`](src/main/java/com/educore/lms/dashboard/DashboardFactory.java), [`QuestionGraderFactory`](src/main/java/com/educore/lms/quiz/QuestionGraderFactory.java) | Eliminates `if/else` or `switch` chains when dispatching role-specific dashboard builders (`EnumMap<RoleName, DashboardBuilder>`) and question graders (`EnumMap<QuestionType, QuestionGrader>`). |
| 3 | **Adapter** | [`StorageService`](src/main/java/com/educore/lms/storage/StorageService.java), [`LocalFileStorageAdapter`](src/main/java/com/educore/lms/storage/LocalFileStorageAdapter.java), [`CloudinaryStorageAdapter`](src/main/java/com/educore/lms/storage/CloudinaryStorageAdapter.java) | Decouples material/assignment/submission services from storage backends so local dev writes to disk while Render production uploads persistently to Cloudinary via one env switch (`FILE_STORAGE_TYPE`). |
| 4 | **Bridge** | [`Notification`](src/main/java/com/educore/lms/notification/Notification.java) × [`NotificationChannel`](src/main/java/com/educore/lms/notification/NotificationChannel.java) ([`InAppChannel`](src/main/java/com/educore/lms/notification/InAppChannel.java), [`EmailChannel`](src/main/java/com/educore/lms/notification/EmailChannel.java)) | Decouples notification categories (`Notice`, `Deadline`, `Grade`, `QuizPublished`, `ForumReply`) from delivery channels (`InApp`, `Email`), avoiding an $N \times M$ class explosion. |
| 5 | **Proxy** | [`MaterialAccessProxy`](src/main/java/com/educore/lms/material/MaterialAccessProxy.java) → [`RealMaterialService`](src/main/java/com/educore/lms/material/RealMaterialService.java) | Acts as a `@Primary` protection proxy that enforces role, course ownership, and active student enrollment checks and logs material downloads before delegating to the real service. |
| 6 | **Flyweight** | [`FileTypeFlyweightFactory`](src/main/java/com/educore/lms/material/FileTypeFlyweightFactory.java), [`FileTypeInfo`](src/main/java/com/educore/lms/material/FileTypeInfo.java) | Caches and reuses immutable intrinsic file-type metadata (`extension`, `icon`, `badgeColor`, `category`, `previewable`) in a `ConcurrentHashMap` instead of allocating duplicate metadata per material. |

### Pattern Code Snippets

<details>
<summary><strong>1. Singleton — <code>GradeScale</code> (Enum Singleton)</strong></summary>

```java
public enum GradeScale {
    INSTANCE;

    public String letterFor(double percent) {
        return bandFor(percent).letter();
    }

    public double gradePointFor(double percent) {
        return bandFor(percent).gradePoint();
    }
}
```
</details>

<details>
<summary><strong>2. Factory — <code>DashboardFactory</code> &amp; <code>QuestionGraderFactory</code></strong></summary>

```java
@Component
public class DashboardFactory {
    private final Map<RoleName, DashboardBuilder> builders;

    public DashboardFactory(List<DashboardBuilder> builderList) {
        EnumMap<RoleName, DashboardBuilder> map = new EnumMap<>(RoleName.class);
        builderList.forEach(b -> map.put(b.supports(), b));
        this.builders = map;
    }

    public DashboardBuilder getBuilder(RoleName role) {
        DashboardBuilder builder = builders.get(role);
        if (builder == null) throw new ResourceNotFoundException("No dashboard builder for: " + role);
        return builder;
    }
}
```
</details>

<details>
<summary><strong>3. Adapter — <code>StorageService</code> / <code>CloudinaryStorageAdapter</code></strong></summary>

```java
public class CloudinaryStorageAdapter implements StorageService {
    private final Cloudinary cloudinary;

    @Override
    public StoredFile store(MultipartFile file, String folder) {
        Map<?, ?> result = cloudinary.uploader().upload(file.getBytes(), options);
        return new StoredFile(storageKey, originalName, contentType, file.getSize(), secureUrl);
    }
}
```
</details>

<details>
<summary><strong>4. Bridge — <code>Notification</code> × <code>NotificationChannel</code></strong></summary>

```java
public abstract class Notification {
    protected final NotificationChannel channel;
    protected Notification(NotificationChannel channel) { this.channel = channel; }
    public abstract void sendTo(User recipient);
}
```
</details>

<details>
<summary><strong>5. Proxy — <code>MaterialAccessProxy</code></strong></summary>

```java
@Service
@Primary
public class MaterialAccessProxy implements MaterialService {
    @Override
    public MaterialDownload download(Long materialId, String currentUserEmail) {
        authorizeRead(material.getModule().getCourse(), currentUser);
        MaterialDownload download = realMaterialService.download(materialId, currentUserEmail);
        log.info("Material download: userEmail={}, materialId={}", currentUser.getEmail(), material.getId());
        return download;
    }
}
```
</details>

<details>
<summary><strong>6. Flyweight — <code>FileTypeFlyweightFactory</code></strong></summary>

```java
@Component
public class FileTypeFlyweightFactory {
    private final Map<String, FileTypeInfo> cache = new ConcurrentHashMap<>();

    public FileTypeInfo get(String extension) {
        return cache.computeIfAbsent(normalize(extension), FileTypeFlyweightFactory::createDefault);
    }
}
```
</details>

---

## 7. API Endpoints

Interactive API documentation is available via **Swagger UI** at **`/swagger-ui.html`** (OpenAPI spec at `/v3/api-docs`).

### Auth (`AuthController` — `/api/auth`)
| Method | Path | Required Role | Description | Success |
|---|---|---|---|---|
| `POST` | `/api/auth/register` | Public | Register a new `STUDENT` or `TEACHER` account | `201` |
| `POST` | `/api/auth/login` | Public | Authenticate and receive JWT (rejects disabled users with `403`) | `200` |
| `POST` | `/api/auth/logout` | Authenticated | Revoke current bearer JWT in token denylist | `204` |
| `GET` | `/api/auth/me` | Authenticated | Get currently authenticated user summary | `200` |

### Admin Users (`AdminUserController` — `/api/admin/users`)
| Method | Path | Required Role | Description | Success |
|---|---|---|---|---|
| `GET` | `/api/admin/users` | `ADMIN` | Paginated user list with optional `role` filter & `search` | `200` |
| `GET` | `/api/admin/users/{id}` | `ADMIN` | Get user by ID | `200` |
| `POST` | `/api/admin/users` | `ADMIN` | Create `ADMIN`, `TEACHER`, or `STUDENT` user | `201` |
| `PUT` | `/api/admin/users/{id}` | `ADMIN` | Update user full name and email | `200` |
| `PATCH` | `/api/admin/users/{id}/roles` | `ADMIN` | Replace user roles | `200` |
| `PATCH` | `/api/admin/users/{id}/status` | `ADMIN` | Enable or disable user account | `200` |
| `DELETE` | `/api/admin/users/{id}` | `ADMIN` | Delete user (blocks self-deletion with `400`) | `204` |

### Dashboard (`DashboardController` — `/api/dashboard`)
| Method | Path | Required Role | Description | Success |
|---|---|---|---|---|
| `GET` | `/api/dashboard/me` | Authenticated | Role-specific dashboard (`ADMIN > TEACHER > STUDENT`) via `DashboardFactory` | `200` |

### Courses & Modules (`CourseController` — `/api/courses`)
| Method | Path | Required Role | Description | Success |
|---|---|---|---|---|
| `GET` | `/api/courses` | Authenticated | Paginated published course catalog with optional `search` | `200` |
| `GET` | `/api/courses/my` | Authenticated | Current teacher's owned courses or student's enrolled courses | `200` |
| `GET` | `/api/courses/{id}` | Authenticated | Get course details (unpublished restricted to owner/admin) | `200` |
| `POST` | `/api/courses` | `TEACHER`, `ADMIN` | Create a new course | `201` |
| `PUT` | `/api/courses/{id}` | `TEACHER` (owner), `ADMIN` | Update course details | `200` |
| `DELETE` | `/api/courses/{id}` | `TEACHER` (owner), `ADMIN` | Delete course | `204` |
| `PATCH` | `/api/courses/{id}/publish` | `TEACHER` (owner), `ADMIN` | Publish or unpublish course | `200` |
| `GET` | `/api/courses/{courseId}/modules` | `TEACHER` (owner), `ADMIN` | List modules ordered by position | `200` |
| `POST` | `/api/courses/{courseId}/modules` | `TEACHER` (owner), `ADMIN` | Create module in course | `201` |
| `PUT` | `/api/courses/{courseId}/modules/{moduleId}` | `TEACHER` (owner), `ADMIN` | Update module | `200` |
| `DELETE` | `/api/courses/{courseId}/modules/{moduleId}` | `TEACHER` (owner), `ADMIN` | Delete module | `204` |
| `PATCH` | `/api/courses/{courseId}/modules/reorder` | `TEACHER` (owner), `ADMIN` | Reorder course modules | `200` |

### Enrollments (`EnrollmentController` — `/api/courses`)
| Method | Path | Required Role | Description | Success |
|---|---|---|---|---|
| `POST` | `/api/courses/{courseId}/enroll` | `STUDENT` | Enroll in a published course | `201` |
| `DELETE` | `/api/courses/{courseId}/enroll` | `STUDENT` | Drop course enrollment | `204` |
| `GET` | `/api/courses/{courseId}/students` | `TEACHER` (owner), `ADMIN` | List enrolled students for a course | `200` |

### Materials (`MaterialController` — `/api`)
| Method | Path | Required Role | Description | Success |
|---|---|---|---|---|
| `GET` | `/api/modules/{moduleId}/materials` | Authenticated (enrolled / owner / admin) | List materials in a module (with Flyweight metadata) | `200` |
| `POST` | `/api/modules/{moduleId}/materials` | `TEACHER` (owner), `ADMIN` | Upload file or add external link material | `201` |
| `GET` | `/api/materials/{id}` | Authenticated (enrolled / owner / admin) | Get material metadata | `200` |
| `GET` | `/api/materials/{id}/download` | Authenticated (enrolled / owner / admin) | Download material via `MaterialAccessProxy` | `200` |
| `DELETE` | `/api/materials/{id}` | `TEACHER` (owner), `ADMIN` | Delete material and stored file | `204` |

### Assignments (`AssignmentController` — `/api`)
| Method | Path | Required Role | Description | Success |
|---|---|---|---|---|
| `GET` | `/api/courses/{courseId}/assignments` | Authenticated (enrolled / owner / admin) | List assignments for a course | `200` |
| `GET` | `/api/assignments/{id}` | Authenticated (enrolled / owner / admin) | Get assignment details | `200` |
| `POST` | `/api/courses/{courseId}/assignments` | `TEACHER` (owner), `ADMIN` | Create assignment (JSON or multipart with attachment) | `201` |
| `PUT` | `/api/assignments/{id}` | `TEACHER` (owner), `ADMIN` | Update assignment (JSON or multipart) | `200` |
| `DELETE` | `/api/assignments/{id}` | `TEACHER` (owner), `ADMIN` | Delete assignment | `204` |
| `PATCH` | `/api/assignments/{id}/publish` | `TEACHER` (owner), `ADMIN` | Publish assignment and notify enrolled students | `200` |
| `GET` | `/api/assignments/upcoming` | `STUDENT` | Upcoming published assignments (next 14 days) | `200` |

### Submissions (`SubmissionController` — `/api`)
| Method | Path | Required Role | Description | Success |
|---|---|---|---|---|
| `POST` | `/api/assignments/{id}/submissions` | `STUDENT` (enrolled) | Submit or resubmit assignment file | `201` |
| `GET` | `/api/assignments/{id}/submissions` | Authenticated (own / owner / admin) | List submissions (student sees only own; teacher/admin sees all) | `200` |
| `GET` | `/api/submissions/{id}/download` | Authenticated (owner student / teacher / admin) | Download submitted file | `200` |
| `PATCH` | `/api/submissions/{id}/grade` | `TEACHER` (owner), `ADMIN` | Grade submission (applies late penalty + KUET letter grade + notification) | `200` |
| `GET` | `/api/submissions/pending` | `TEACHER`, `ADMIN` | List ungraded submissions for teacher's courses (or all for admin) | `200` |

### Quizzes & Attempts (`QuizController`, `QuizAttemptController` — `/api`)
| Method | Path | Required Role | Description | Success |
|---|---|---|---|---|
| `GET` | `/api/courses/{courseId}/quizzes` | Authenticated (enrolled / owner / admin) | List quizzes (`QuizTeacherView` vs `QuizStudentView`) | `200` |
| `POST` | `/api/courses/{courseId}/quizzes` | `TEACHER` (owner), `ADMIN` | Create quiz | `201` |
| `GET` | `/api/quizzes/{id}` | Authenticated (enrolled / owner / admin) | Get quiz details (hides answer key from students) | `200` |
| `PUT` | `/api/quizzes/{id}` | `TEACHER` (owner), `ADMIN` | Update quiz | `200` |
| `DELETE` | `/api/quizzes/{id}` | `TEACHER` (owner), `ADMIN` | Delete quiz | `204` |
| `PATCH` | `/api/quizzes/{id}/publish` | `TEACHER` (owner), `ADMIN` | Publish quiz and notify enrolled students | `200` |
| `POST` | `/api/quizzes/{id}/questions` | `TEACHER` (owner), `ADMIN` | Add question (`SINGLE_CHOICE`, `MULTIPLE_CHOICE`, `TRUE_FALSE`) | `201` |
| `PUT` | `/api/questions/{qid}` | `TEACHER` (owner), `ADMIN` | Update question | `200` |
| `DELETE` | `/api/questions/{qid}` | `TEACHER` (owner), `ADMIN` | Delete question | `204` |
| `POST` | `/api/quizzes/{id}/attempts` | `STUDENT` (enrolled) | Start a new quiz attempt | `201` |
| `POST` | `/api/attempts/{attemptId}/submit` | `STUDENT` (owner) | Submit answers and auto-grade via `QuestionGraderFactory` | `200` |
| `GET` | `/api/attempts/{attemptId}` | Authenticated (owner student / teacher / admin) | View attempt result | `200` |
| `GET` | `/api/quizzes/{id}/attempts/me` | `STUDENT` (enrolled) | View current student's attempts for a quiz | `200` |
| `GET` | `/api/quizzes/{id}/attempts` | `TEACHER` (owner), `ADMIN` | View all attempts for a quiz | `200` |

### Notices (`NoticeController` — `/api`)
| Method | Path | Required Role | Description | Success |
|---|---|---|---|---|
| `GET` | `/api/notices` | Authenticated | List active global + user's course notices (pinned first) | `200` |
| `GET` | `/api/courses/{courseId}/notices` | Authenticated (enrolled / owner / admin) | List active notices for a course | `200` |
| `GET` | `/api/notices/{id}` | Authenticated (read access) | Get notice by ID | `200` |
| `POST` | `/api/notices` | `ADMIN` | Create global notice and notify all users | `201` |
| `POST` | `/api/courses/{courseId}/notices` | `TEACHER` (owner), `ADMIN` | Create course notice and notify enrolled students | `201` |
| `PUT` | `/api/notices/{id}` | `TEACHER` (author), `ADMIN` | Update notice | `200` |
| `DELETE` | `/api/notices/{id}` | `TEACHER` (author), `ADMIN` | Delete notice | `204` |
| `PATCH` | `/api/notices/{id}/pin` | `TEACHER` (author/owner), `ADMIN` | Toggle pin state | `200` |

### Discussion Forum (`ForumController` — `/api`)
| Method | Path | Required Role | Description | Success |
|---|---|---|---|---|
| `GET` | `/api/courses/{courseId}/threads` | Authenticated (enrolled / owner / admin) | Paginated threads (optional `unresolvedOnly`) | `200` |
| `POST` | `/api/courses/{courseId}/threads` | Authenticated (enrolled / owner / admin) | Create discussion or Q&A thread | `201` |
| `GET` | `/api/threads/{id}` | Authenticated (enrolled / owner / admin) | View thread and its replies | `200` |
| `PUT` | `/api/threads/{id}` | Authenticated (author / moderator) | Update thread | `200` |
| `DELETE` | `/api/threads/{id}` | Authenticated (author / moderator) | Delete thread | `204` |
| `PATCH` | `/api/threads/{id}/lock` | `TEACHER` (owner), `ADMIN` | Lock or unlock thread | `200` |
| `POST` | `/api/threads/{id}/posts` | Authenticated (enrolled / owner / admin) | Reply to thread (notifies thread author) | `201` |
| `PUT` | `/api/posts/{id}` | Authenticated (author / moderator) | Edit reply | `200` |
| `DELETE` | `/api/posts/{id}` | Authenticated (author / moderator) | Delete reply | `204` |
| `PATCH` | `/api/posts/{id}/accept` | Authenticated (thread author / course teacher) | Mark reply as accepted answer on `QUESTION` thread | `200` |

### Notifications (`NotificationController` — `/api/notifications`)
| Method | Path | Required Role | Description | Success |
|---|---|---|---|---|
| `GET` | `/api/notifications/me` | Authenticated | Paginated notifications for current user | `200` |
| `GET` | `/api/notifications/me/unread-count` | Authenticated | Count of unread notifications | `200` |
| `PATCH` | `/api/notifications/{id}/read` | Authenticated (recipient only) | Mark single notification as read | `200` |
| `PATCH` | `/api/notifications/me/read-all` | Authenticated | Mark all notifications as read | `204` |

### Progress (`ProgressController` — `/api/progress`)
| Method | Path | Required Role | Description | Success |
|---|---|---|---|---|
| `GET` | `/api/progress/me` | `STUDENT` | Overall CGPA, average percent, letter grade, per-course progress & pending tasks | `200` |
| `GET` | `/api/progress/me/courses/{courseId}` | `STUDENT` (enrolled) | Detailed progress for one enrolled course | `200` |
| `GET` | `/api/progress/courses/{courseId}/students` | `TEACHER` (owner), `ADMIN` | Progress summary for all active students in a course | `200` |

---

## 8. Run Locally

### Option A: Run with Docker (Recommended — Zero Config Edits)
```bash
cp .env.example .env
docker compose up --build
```
- Verify health: `curl http://localhost:8080/actuator/health` → `{"status":"UP"}`
- Open Web UI: `http://localhost:8080/`
- Open Swagger UI: `http://localhost:8080/swagger-ui.html`
- Stop containers: `docker compose down` (or `docker compose down -v` to wipe volumes)

### Option B: Run Without Docker (Maven + Local PostgreSQL)
1. Ensure **JDK 21+** and a local **PostgreSQL 16** database (`educore_lms`) are running.
2. Export the environment variables from `.env.example` (matching your local PostgreSQL credentials).
3. Start the application:
   ```bash
   ./mvnw spring-boot:run
   ```

### Environment Variables

| Variable | Purpose | Example Value *(non-secret)* |
|---|---|---|
| `PORT` | HTTP server port | `8080` |
| `SPRING_PROFILES_ACTIVE` | Active Spring profile (`default`, `test`, `prod`) | `prod` |
| `POSTGRES_DB` | PostgreSQL database name (Docker Compose) | `educore_lms` |
| `POSTGRES_USER` | PostgreSQL username (Docker Compose) | `educore` |
| `POSTGRES_PASSWORD` | PostgreSQL password (Docker Compose) | `<change-me-local-password>` |
| `SPRING_DATASOURCE_URL` | JDBC URL (optional in `prod` if `DATABASE_URL` is set) | `jdbc:postgresql://localhost:5432/educore_lms` |
| `SPRING_DATASOURCE_USERNAME` | JDBC username | `educore` |
| `SPRING_DATASOURCE_PASSWORD` | JDBC password | `<change-me-db-password>` |
| `DATABASE_URL` | Render PostgreSQL URI parsed by `DataSourceConfig` (`prod`) | `postgres://user:pass@host:5432/educore_lms` |
| `JPA_DDL_AUTO` | Hibernate schema strategy (`update`, `validate`) | `update` |
| `JWT_SECRET` | Base64-encoded 256-bit (32+ byte) HMAC signing key | `<base64-encoded-32-byte-secret>` |
| `JWT_EXPIRATION_MS` | JWT lifetime in milliseconds | `86400000` |
| `ADMIN_EMAIL` | Initial seeded `ADMIN` email | `admin@educore.local` |
| `ADMIN_PASSWORD` | Initial seeded `ADMIN` password | `<strong-admin-password>` |
| `FILE_STORAGE_TYPE` | Storage adapter (`local` or `cloudinary`) | `local` |
| `UPLOAD_DIR` | Local upload directory when `FILE_STORAGE_TYPE=local` | `./uploads` |
| `CLOUDINARY_URL` | Cloudinary URI when `FILE_STORAGE_TYPE=cloudinary` | `cloudinary://<api_key>:<api_secret>@<cloud_name>` |
| `PROMETHEUS_USER` | Basic Auth username for Prometheus scraper on `/actuator/prometheus` | `prometheus` |
| `PROMETHEUS_PASSWORD` | Basic Auth password for Prometheus scraper | `<change-me-prometheus-password>` |
| `GRAFANA_ADMIN_USER` | Grafana admin username (Docker Compose) | `admin` |
| `GRAFANA_ADMIN_PASSWORD` | Grafana admin password (Docker Compose) | `<change-me-grafana-password>` |

---

## 9. Testing & Coverage

Run the full unit (`*Test`) + integration (`*IT`) suite and generate the combined JaCoCo report:
```bash
./mvnw -B clean verify
```

| Suite | Maven Plugin | Count | Examiner Target | Status |
|---|---|---:|---|---|
| **Unit Tests (`*Test.java`)** | `maven-surefire-plugin` | **121** | `>= 20` | PASS |
| **Integration Tests (`*IT.java`)** | `maven-failsafe-plugin` | **57** | `>= 10` | PASS |
| **Total Automated Tests** | Surefire + Failsafe | **178** | `>= 30` | PASS |

- **Highlights:** Includes `RoleAccessMatrixIT` (14 parameterized endpoints × 4 roles using real JWTs + 4 cross-ownership tests), `GlobalExceptionHandlerIT`, `AdminUserControllerIT`, `DashboardControllerIT`, `CourseControllerIT`, `EnrollmentControllerIT`, `MaterialControllerIT`, `AssignmentSubmissionIT`, `SubmissionControllerIT`, `QuizControllerIT`, and `NoticeControllerIT`.
- **Coverage Report:** Generated at `target/site/jacoco/index.html` and uploaded as the `jacoco-coverage-report` artifact on every CI run.

![JaCoCo Coverage Report](docs/images/jacoco-coverage.png)

---

## 10. Git Workflow & Branch Protection

### Branch Strategy
- **`main`** — Production release branch (deployed automatically to Render via `deploy.yml`).
- **`develop`** — Integration branch for completed features.
- **`feature/<task>` / `fix/<task>`** — Short-lived task branches cut from `develop`.

### Pull Request Process
1. Create a branch from `develop`: `git checkout -b feature/<task>`.
2. Implement changes + unit/integration tests and verify `./mvnw -B clean verify` passes locally.
3. Open a Pull Request into `develop` using [.github/pull_request_template.md](.github/pull_request_template.md).
4. Require green CI (`build-and-test` + `docker-build`) and **at least 1 peer approval** before merging (`Squash and merge`).
5. For releases, open a PR `develop → main` (e.g., `release: v0.1`), get approval, and merge with **Create a merge commit**.

### Branch Protection Rules (`main` & `develop`)
- Require a pull request before merging (minimum 1 approval).
- Require status checks to pass (`build-and-test`) before merging.
- Block direct pushes and force pushes.

![Branch Protection — main](docs/images/branch-protection-main.png)
![Branch Protection — develop](docs/images/branch-protection-develop.png)

---

## 11. CI/CD Pipeline

```mermaid
flowchart LR
    A["Feature Branch"] --> B["PR to develop (CI)"]
    B --> C["Review + Merge"]
    C --> D["PR develop to main (CI)"]
    D --> E["Merge to main"]
    E --> F["deploy.yml"]
    F --> G["Tests (build-test.yml)"]
    G --> H["Render Deploy Hook"]
    H --> I["Health Check (/actuator/health)"]
```

| Workflow File | Trigger | Jobs & Purpose |
|---|---|---|
| [`.github/workflows/build-test.yml`](.github/workflows/build-test.yml) | `workflow_call` | Shared reusable workflow: sets up JDK 21 + Maven/wrapper caches, runs `./mvnw -B clean verify` (`SPRING_PROFILES_ACTIVE=test`), publishes JUnit PR check via `dorny/test-reporter@v1` (both Surefire `*Test` and Failsafe `*IT`), writes unit/IT counts & JaCoCo line coverage to `$GITHUB_STEP_SUMMARY`, and uploads `target/site/jacoco`. |
| [`.github/workflows/ci.yml`](.github/workflows/ci.yml) | Push to `feature/**`, `fix/**`, `develop`; PR to `develop`, `main` | **`run-tests`** calls `build-test.yml`; **`build-and-test`** exposes the exact required branch-protection check; **`docker-build`** (`needs: build-and-test`) verifies `docker build .` succeeds (no push) using the cached Maven repository. |
| [`.github/workflows/deploy.yml`](.github/workflows/deploy.yml) | Push to `main` only (+ `workflow_dispatch`) | **`test`** calls `build-test.yml`; **`deploy`** (`needs: test`, `environment: production`) triggers `RENDER_DEPLOY_HOOK_URL` without printing secrets and polls `${RENDER_APP_URL}/actuator/health` every 15s for up to 10 minutes until `status` is `UP`. |

![CD Deploy to Render Green](docs/images/cd-deploy-green.png)

---

## 12. Deployment (Render) & Production Operations

Full click-by-click instructions are documented in [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md).

- **Infrastructure as Code:** [render.yaml](render.yaml) defines the `educore-db` PostgreSQL database and `educore-lms` Docker web service (`healthCheckPath: /actuator/health`, `autoDeploy: false`).
- **Database URL Compatibility:** [`DataSourceConfig`](src/main/java/com/educore/lms/config/DataSourceConfig.java) (`@Profile("prod")`) automatically parses Render's `DATABASE_URL` (`postgres://user:pass@host:5432/db`) into a PostgreSQL JDBC URL and decoded credentials.
- **Persistent File Storage:** Because Render's local disk is ephemeral, production runs with `FILE_STORAGE_TYPE=cloudinary` so all uploaded course materials and assignment submissions persist in Cloudinary via `CloudinaryStorageAdapter`.
- **Monitoring & Health:** Spring Boot Actuator exposes only `/actuator/health` and `/actuator/info` in [application-prod.yml](src/main/resources/application-prod.yml) (`show-details: never`, `server.forward-headers-strategy: framework`).

![Live Application on Render](docs/images/live-app.png)

---

## 13. Monitoring (Prometheus & Grafana)

EduCore LMS exposes Micrometer metrics in Prometheus format via `micrometer-registry-prometheus` and ships with a pre-provisioned Prometheus + Grafana stack in [docker-compose.yml](docker-compose.yml).

### Actuator Endpoint Security
| Endpoint | Access |
|---|---|
| `/actuator/health`, `/actuator/info` | Public (`permitAll`) |
| `/actuator/metrics/**`, `/actuator/prometheus` | `ADMIN` JWT **or** Prometheus Basic Auth (`PROMETHEUS_USER` / `PROMETHEUS_PASSWORD`) |

### Custom Application Metrics (`MeterRegistry`)
| Metric Name | Type | Description |
|---|---|---|
| `educore.logins.success` | Counter | Total successful user logins |
| `educore.logins.failed` | Counter | Total failed login attempts (bad credentials or disabled account) |
| `educore.quiz.attempts` | Counter | Total quiz attempts started |
| `educore.submissions.created` | Counter | Total new assignment submissions created |
| `educore.enrollments.active` | Gauge | Current number of `ACTIVE` student enrollments |

### How to Open Each Monitoring Tool (Docker Compose)
Start the full stack (`cp .env.example .env && docker compose up --build`):
1. **Prometheus (`http://localhost:9090`):**
   - Open `http://localhost:9090/targets` to confirm the `educore-lms` (`app:8080/actuator/prometheus`) target is **UP** (scraped every 15s).
   - Query any metric in **Graph**, e.g., `educore_logins_success_total` or `educore_enrollments_active`.
2. **Grafana (`http://localhost:3000`):**
   - Sign in with `GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD` from `.env`.
   - Open **Dashboards → EduCore LMS → EduCore LMS — Application & Business Metrics** (auto-provisioned from [monitoring/grafana/dashboards/educore.json](monitoring/grafana/dashboards/educore.json)).
   - Includes panels for **HTTP requests/sec by URI**, **HTTP p95 latency**, **4xx/5xx error rate**, **JVM heap memory**, **DB connection pool (HikariCP)**, **Logins: success vs failed**, and **Quiz attempts, submissions & active enrollments**.
3. **Raw Prometheus Scrape Endpoint (`http://localhost:8080/actuator/prometheus`):**
   ```bash
   curl -u "$PROMETHEUS_USER:$PROMETHEUS_PASSWORD" http://localhost:8080/actuator/prometheus | grep educore_
   ```

![Prometheus Targets](docs/images/prometheus-targets.png)
![Grafana Dashboard](docs/images/grafana-dashboard.png)

---

## 14. Additional Deployment (Railway)

To demonstrate cloud portability with zero application code changes, EduCore LMS also includes a secondary deployment configuration for **Railway** using the exact same multi-stage [Dockerfile](Dockerfile), `prod` Spring profile, `DataSourceConfig` (`DATABASE_URL` parser), and Cloudinary `StorageService` adapter:

- **Platform Config:** [railway.json](railway.json) configures Railway to build via `Dockerfile`, check `/actuator/health` (120s timeout), and restart on failure.
- **Secondary CD Workflow:** [.github/workflows/deploy-secondary.yml](.github/workflows/deploy-secondary.yml) (`CD - Deploy to Railway (Secondary)`) runs on pushes to `main` (and `workflow_dispatch`), reuses `.github/workflows/build-test.yml`, deploys via `@railway/cli` using `secrets.RAILWAY_TOKEN`, and polls `${RAILWAY_APP_URL}/actuator/health` until `UP`.
- **Secondary Live URL:** `https://educore-lms-production-b55cc05b.up.railway.app` *(setup steps and env vars in [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md#secondary-deployment-railway-railwayjson))*
