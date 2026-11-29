# EduCore LMS — AI Context & Engineering Guide

> **Mandatory reading:** Every team member and AI assistant must read this document before starting any task.

## 1. Project Summary
**EduCore Learning Management System (EduCore LMS)** is a RESTful backend application built with Spring Boot for managing courses, learning materials, enrollments, assignments, submissions, quizzes, notices, discussion forums, notifications, and student learning progress.

## 2. Tech Stack
- **Language:** Java 21
- **Framework:** Spring Boot 3.x (Maven with `./mvnw`)
- **Modules:** `spring-boot-starter-web`, `spring-boot-starter-data-jpa`, `spring-boot-starter-security`, `spring-boot-starter-validation`, `spring-boot-starter-actuator`
- **Database:** PostgreSQL (production/dev), H2 in-memory with `MODE=PostgreSQL` (`test` profile)
- **Authentication:** Stateless JWT via `jjwt` (`jjwt-api`, `jjwt-impl`, `jjwt-jackson`)
- **API Documentation:** Springdoc OpenAPI / Swagger UI (`springdoc-openapi-starter-webmvc-ui`)
- **Boilerplate Reduction:** Lombok
- **Testing:** JUnit 5, Mockito, Spring Boot Test, Spring Security Test (`maven-surefire-plugin` for `*Test.java`, `maven-failsafe-plugin` for `*IT.java`)

## 3. Roles
- `ADMIN` — System administrator with full platform oversight and user/course management.
- `TEACHER` — Course instructor who creates courses, materials, assignments, quizzes, notices, and grades student work.
- `STUDENT` — Learner who enrolls in courses, accesses materials, submits assignments, takes quizzes, participates in forums, and tracks progress.

## 4. Package-by-Feature Layout (`com.educore.lms`)
```text
com.educore.lms
├── common
│   ├── exception      # Shared exceptions & global exception handler
│   ├── dto            # Shared DTO records (e.g., error/page envelopes)
│   └── util           # Shared utilities & enums (e.g., GradeScale)
├── config             # Spring configuration (OpenAPI, CORS, auditing)
├── security           # SecurityConfig (lead only), JWT provider & filter
├── auth               # Login, register, token refresh
├── user               # User entity, profile, roles
├── admin              # Admin-only management endpoints
├── dashboard          # Role-based dashboards (DashboardFactory)
├── course             # Course CRUD and catalog
├── material           # Course materials (MaterialAccessProxy, FileTypeFlyweightFactory)
├── enrollment         # Student enrollments
├── assignment         # Course assignments
├── submission         # Assignment submissions & grading
├── quiz               # Quizzes, questions, attempts (QuestionGraderFactory)
├── notice             # Course & system notices
├── forum              # Discussion threads & replies
├── notification       # Notifications & delivery channels (Bridge)
├── progress           # Learning progress & completion tracking
└── storage            # File storage abstraction & adapters (Adapter)
```

## 5. Design Patterns & Where They Live
| # | Pattern | Classes / Components | Package |
|---|---------|----------------------|---------|
| 1 | **Singleton** | `GradeScale` enum + Spring singleton `@Service` beans | `com.educore.lms.common.util` (and feature services) |
| 2 | **Factory** | `DashboardFactory`, `QuestionGraderFactory` | `com.educore.lms.dashboard`, `com.educore.lms.quiz` |
| 3 | **Adapter** | `StorageService` with `LocalFileStorageAdapter` and `CloudinaryStorageAdapter` | `com.educore.lms.storage` |
| 4 | **Bridge** | `Notification` x `NotificationChannel` | `com.educore.lms.notification` |
| 5 | **Proxy** | `MaterialAccessProxy` | `com.educore.lms.material` |
| 6 | **Flyweight** | `FileTypeFlyweightFactory` | `com.educore.lms.material` |

## 6. Mandatory Coding Rules
1. **DTOs only in controllers:** Controllers never return JPA entities—only DTOs implemented as Java `record`s, mapped via a dedicated `XxxMapper` class.
2. **Constructor injection only:** Use `@RequiredArgsConstructor` (or explicit constructors) with `private final` fields. Never use field `@Autowired`.
3. **REST conventions:** Use plural nouns under `/api` (e.g., `/api/courses`, `/api/assignments`), proper HTTP verbs, and return `ResponseEntity` with accurate status codes: `200`, `201` (with `Location` header), `204`, `400`, `401`, `403`, `404`, `409`.
4. **Shared exceptions only:** Throw only the shared exceptions in `com.educore.lms.common.exception` (`ResourceNotFoundException`, `BadRequestException`, `ConflictException`, `ForbiddenOperationException`). Never catch-and-print (`e.printStackTrace()` or `System.out.println`).
5. **Method-level security:** Protect endpoints with `@PreAuthorize` on controller methods. **Never edit `SecurityConfig`** (lead only).
6. **Design pattern Javadoc:** Every design-pattern class must start with the Javadoc header:
   ```java
   /** Design Pattern: <Name> - <one-line reason> */
   ```
7. **Testing standards:**
   - **Unit tests (services):** JUnit 5 + Mockito (`@ExtendWith(MockitoExtension.class)`), class names end in `Test`, test methods named `methodName_condition_expectedResult`.
   - **Integration tests (controllers):** Class names end in `IT`, annotated with `@SpringBootTest`, `@AutoConfigureMockMvc`, `@ActiveProfiles("test")`, and using `@WithMockUser` or a real JWT.
   - Verify everything passes with `./mvnw clean verify`.
8. **No hardcoded secrets:** No hardcoded credentials, URLs, API keys, or secrets anywhere in code or config.
9. **Lead-only files:** Do **not** modify `pom.xml`, `src/main/resources/application.yml`, `Dockerfile`, `docker-compose.yml`, or `.github/`. If a change is required, list the needed changes in your PR description instead.
10. **Git workflow:** Create a new branch per task from `develop` (e.g., `feature/<task>` or `fix/<task>`). Never push directly to `main` or `develop`.
