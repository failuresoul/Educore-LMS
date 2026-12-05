# Bridge and Factory Patterns in EduCore LMS

This document explains two Gang of Four patterns in EduCore LMS: the structural **Bridge** (notifications) and the creational **Factory** (`QuestionGraderFactory` for quiz grading).

---

## 1. Bridge Pattern (`com.educore.lms.notification`)

### Problem
EduCore sends five kinds of notification (deadline, grade, notice, forum reply, quiz published) and can deliver each one in-app and by email. A class per combination (`GradeEmailNotification`, `GradeInAppNotification`, and so on) would need *N × M* classes, and every new channel would touch every notification type. The Bridge separates **what** is said (the notification) from **how** it is delivered (the channel), so the two sides vary independently: *N + M* classes.

### Class Diagram
```mermaid
classDiagram
    class Notification {
        <<abstract>>
        #channel: NotificationChannel
        #Notification(channel: NotificationChannel)
        ~title() String
        ~body() String
        ~link() String
        +sendTo(user: User) void
    }
    class DeadlineNotification
    class GradeNotification
    class NoticeNotification
    class ForumReplyNotification
    class QuizPublishedNotification

    class NotificationChannel {
        <<interface>>
        +type() ChannelType
        +deliver(recipient: User, title: String, body: String, link: String) void
    }
    class InAppChannel {
        -notificationRepository: AppNotificationRepository
        +deliver(...) void
    }
    class EmailChannel {
        +deliver(...) void
    }

    class NotificationService {
        -channelRegistry: Map~ChannelType, NotificationChannel~
        +notifyUsers(recipients, factory: Function~NotificationChannel, Notification~, channels: Set~ChannelType~) void
    }
    class FeatureServices {
        <<client>>
        AssignmentService, SubmissionService, QuizService,
        QuizAttemptService, NoticeService, ForumService
    }

    Notification <|-- DeadlineNotification
    Notification <|-- GradeNotification
    Notification <|-- NoticeNotification
    Notification <|-- ForumReplyNotification
    Notification <|-- QuizPublishedNotification
    Notification o--> NotificationChannel : bridge
    NotificationChannel <|.. InAppChannel
    NotificationChannel <|.. EmailChannel
    FeatureServices --> NotificationService
    NotificationService ..> Notification : creates per channel
    NotificationService o--> NotificationChannel : registry by ChannelType
```

### Participants Mapped to EduCore Classes
| GoF Participant | EduCore Class | Role |
|---|---|---|
| **Abstraction** | `Notification` | Holds a `NotificationChannel` reference; `sendTo(user)` passes its `title()`, `body()` and `link()` to `channel.deliver(...)`. |
| **Refined Abstraction** | `DeadlineNotification`, `GradeNotification`, `NoticeNotification`, `ForumReplyNotification`, `QuizPublishedNotification` | Each builds its own message text and deep link (for example `/grades`, `/threads/{id}`). |
| **Implementor** | `NotificationChannel` | Delivery interface: `type()` and `deliver(recipient, title, body, link)`. |
| **Concrete Implementor** | `InAppChannel`, `EmailChannel` | `InAppChannel` saves an unread `AppNotification` row; `EmailChannel` logs the email it would send. |
| **Client** | `NotificationService` (used by the feature services) | Keeps an `EnumMap<ChannelType, NotificationChannel>` of all channel beans and, for each requested channel, pairs it with a new notification through `Function<NotificationChannel, Notification>`. |

### 3-Sentence Demo Explanation
> "EduCore has five notification types and two delivery channels, and building a class for every combination would mean ten classes that all change whenever a channel is added. With the **Bridge** pattern, the abstract `Notification` (refined by `GradeNotification`, `NoticeNotification`, `ForumReplyNotification` and the others) only decides the title, body and link, then hands them to whichever `NotificationChannel` it holds: `InAppChannel` saves an unread in-app notification and `EmailChannel` delivers it as an email (logged for now). For example, when a teacher posts an urgent notice, `NoticeService` asks `NotificationService` for `IN_APP` and `EMAIL`, and the same `NoticeNotification` is bridged to both channels; adding SMS later would take a single new `SmsChannel` class."

---

## 2. Factory Pattern: `QuestionGraderFactory` (`com.educore.lms.quiz`)

### Problem
A quiz mixes question types that are graded differently. Single choice and true/false questions give full marks only for exactly the right option. Multiple choice gives partial credit: (correct picks − wrong picks) ÷ number of correct options, never below zero. Putting an `if/else` or `switch` on the question type inside `QuizAttemptService` would mix grading rules with attempt handling, and every new question type would mean editing that service.

### Class Diagram
```mermaid
classDiagram
    class QuizAttemptService {
        <<client>>
        +submitAttempt(attemptId, answers, studentEmail) AttemptResultResponse
    }
    class QuestionGraderFactory {
        -graders: Map~QuestionType, QuestionGrader~
        +QuestionGraderFactory(graderList: List~QuestionGrader~)
        +getGrader(type: QuestionType) QuestionGrader
    }
    class QuestionGrader {
        <<interface>>
        +supports() QuestionType
        +grade(question: Question, selectedOptionIds: Set~Long~) double
    }
    class SingleChoiceGrader {
        +supports() SINGLE_CHOICE
        +grade(...) double
    }
    class MultipleChoiceGrader {
        +supports() MULTIPLE_CHOICE
        +grade(...) double
    }
    class TrueFalseGrader {
        +supports() TRUE_FALSE
        +grade(...) double
    }
    class QuestionGraderSupport {
        <<utility>>
        ~correctOptionIds(question) Set~Long~
        ~gradeExactSingle(question, selected) double
    }
    class QuestionType {
        <<enumeration>>
        SINGLE_CHOICE
        MULTIPLE_CHOICE
        TRUE_FALSE
    }

    QuizAttemptService --> QuestionGraderFactory : getGrader(question.type)
    QuestionGraderFactory o--> QuestionGrader : EnumMap by supports()
    QuestionGrader <|.. SingleChoiceGrader
    QuestionGrader <|.. MultipleChoiceGrader
    QuestionGrader <|.. TrueFalseGrader
    SingleChoiceGrader ..> QuestionGraderSupport
    TrueFalseGrader ..> QuestionGraderSupport
    MultipleChoiceGrader ..> QuestionGraderSupport
    QuestionGrader ..> QuestionType
```

### Participants Mapped to EduCore Classes
| Participant | EduCore Class | Role |
|---|---|---|
| **Factory** | `QuestionGraderFactory` | Receives every `QuestionGrader` bean from Spring, indexes them in an `EnumMap` by `supports()`, and returns the grader for a `QuestionType` (an unknown type raises `IllegalStateException`). |
| **Product** | `QuestionGrader` | Common grading interface: `supports()` and `grade(question, selectedOptionIds)`. |
| **Concrete Products** | `SingleChoiceGrader`, `MultipleChoiceGrader`, `TrueFalseGrader` | One grading rule per question type: exact match, or partial credit with a penalty for wrong picks. |
| **Client** | `QuizAttemptService` | For each question in `submitAttempt`, calls `getGrader(question.getType()).grade(...)`, adds up the marks and maps the percentage to a letter with `GradeScale`. |

### 3-Sentence Demo Explanation
> "A quiz can mix single choice, multiple choice and true/false questions, and each type needs its own scoring rule. With the **Factory** pattern, `QuizAttemptService` never checks the question type: it asks `QuestionGraderFactory.getGrader(type)` and calls `grade(...)` on whatever it gets back, so `MultipleChoiceGrader` gives partial credit (two correct answers out of two earns full marks, one right and one wrong pick earns zero) while `SingleChoiceGrader` and `TrueFalseGrader` need an exact match. The factory builds its `EnumMap` from every `QuestionGrader` bean Spring finds, so adding a new question type means adding one `@Component` grader, without changing the attempt service or the factory."

---

## README Design Patterns Table Rows (For Team Lead)

```markdown
| **Bridge** | `Notification` (Deadline/Grade/Notice/ForumReply/QuizPublished) x `NotificationChannel` (`InAppChannel`, `EmailChannel`) | `com.educore.lms.notification` | Separates what a notification says from how it is delivered, so N types and M channels need N + M classes instead of N x M; `NotificationService` pairs them per requested `ChannelType`. |
| **Factory** | `QuestionGraderFactory` producing `QuestionGrader` (`SingleChoiceGrader`, `MultipleChoiceGrader`, `TrueFalseGrader`) | `com.educore.lms.quiz` | Returns the grading strategy for each `QuestionType` from an `EnumMap` built from Spring beans, so `QuizAttemptService` grades with no if/else on question type and new types plug in as one new `@Component`. |
```
