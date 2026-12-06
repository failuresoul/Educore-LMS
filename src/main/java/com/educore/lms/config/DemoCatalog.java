package com.educore.lms.config;

import com.educore.lms.quiz.QuestionType;
import java.util.List;

/** The courses, assignments, quizzes and forum threads of the demo semester. */
final class DemoCatalog {

    private DemoCatalog() {
    }

    record OptionSeed(String text, boolean correct) {
    }

    record QuestionSeed(String text, QuestionType type, double marks, List<OptionSeed> options) {
    }

    record QuizSeed(String title, List<QuestionSeed> questions) {
    }

    record AssignmentSeed(String title, String instructions) {
    }

    record CourseSeed(
            String code,
            String title,
            String description,
            double credit,
            int teacherIndex,
            List<String> modules,
            String linkTitle,
            String linkUrl,
            List<AssignmentSeed> assignments,
            QuizSeed quiz,
            String forumQuestion,
            String forumQuestionBody,
            String forumAnswer
    ) {
    }

    private static OptionSeed yes(String text) {
        return new OptionSeed(text, true);
    }

    private static OptionSeed no(String text) {
        return new OptionSeed(text, false);
    }

    private static QuestionSeed single(String text, OptionSeed... options) {
        return new QuestionSeed(text, QuestionType.SINGLE_CHOICE, 2.0, List.of(options));
    }

    private static QuestionSeed multiple(String text, OptionSeed... options) {
        return new QuestionSeed(text, QuestionType.MULTIPLE_CHOICE, 3.0, List.of(options));
    }

    private static QuestionSeed trueFalse(String text, boolean answer) {
        return new QuestionSeed(text, QuestionType.TRUE_FALSE, 1.0,
                List.of(new OptionSeed("True", answer), new OptionSeed("False", !answer)));
    }

    static final List<CourseSeed> COURSES = List.of(
            new CourseSeed(
                    "CSE 3201", "Operating Systems",
                    "Processes, threads, CPU scheduling, synchronization, memory management and file systems, "
                            + "with hands-on labs in C on Linux.",
                    3.0, 0,
                    List.of("Processes and Threads", "CPU Scheduling", "Memory Management"),
                    "Operating Systems: Three Easy Pieces (free textbook)", "https://pages.cs.wisc.edu/~remzi/OSTEP/",
                    List.of(
                            new AssignmentSeed("Process Scheduling Simulation",
                                    "Simulate FCFS, SJF and Round Robin scheduling for the given workload. "
                                            + "Report average waiting and turnaround time for each and explain the differences."),
                            new AssignmentSeed("Page Replacement Algorithms",
                                    "Implement FIFO, LRU and Optimal page replacement and compare their page-fault counts "
                                            + "for the reference strings in the attached brief."),
                            new AssignmentSeed("Deadlock Detection Mini Project",
                                    "Build a small resource-allocation simulator that detects deadlock using the "
                                            + "Banker's algorithm.")),
                    new QuizSeed("Quiz 1: Processes and Scheduling", List.of(
                            single("Which scheduling algorithm can starve long processes?",
                                    yes("Shortest Job First"), no("Round Robin"), no("First Come, First Served"), no("None of these")),
                            trueFalse("Threads of the same process share its address space.", true),
                            multiple("Which of these are valid process states?",
                                    yes("Ready"), yes("Running"), yes("Waiting"), no("Compiling")))),
                    "Why does Round Robin need a good time quantum?",
                    "If the quantum is very small the CPU keeps switching. If it is large it behaves like FCFS. "
                            + "How do we choose a good value?",
                    "Good question. The quantum should be large compared with the context-switch time (so overhead stays "
                            + "low) but small enough that interactive jobs respond quickly. A common rule of thumb is that "
                            + "about 80% of CPU bursts should finish within one quantum."
            ),
            new CourseSeed(
                    "CSE 3207", "Database Systems",
                    "Relational model, SQL, ER modelling, normalization, transactions, concurrency control and indexing "
                            + "using PostgreSQL.",
                    3.0, 1,
                    List.of("Relational Model and SQL", "ER Modelling and Normalization", "Transactions and Indexing"),
                    "PostgreSQL Tutorial (official documentation)", "https://www.postgresql.org/docs/current/tutorial.html",
                    List.of(
                            new AssignmentSeed("ER Diagram for a Library System",
                                    "Design an ER diagram for a university library (books, members, loans, fines) and "
                                            + "convert it into relational tables with primary and foreign keys."),
                            new AssignmentSeed("SQL Query Lab",
                                    "Write SQL queries for the ten questions in the brief using joins, grouping and "
                                            + "subqueries. Include the output of each query."),
                            new AssignmentSeed("Normalization Case Study",
                                    "Normalize the given hospital records table to 3NF and justify each step.")),
                    new QuizSeed("Quiz 1: SQL and Keys", List.of(
                            single("Which SQL clause filters groups after aggregation?",
                                    yes("HAVING"), no("WHERE"), no("ORDER BY"), no("LIMIT")),
                            trueFalse("A primary key column may contain NULL values.", false),
                            multiple("Which of these are ACID properties?",
                                    yes("Atomicity"), yes("Isolation"), yes("Durability"), no("Availability")))),
                    "When should I use LEFT JOIN instead of INNER JOIN?",
                    "My query drops some students who have no enrollments. Which join keeps them?",
                    "Use LEFT JOIN when you need every row from the left table even if there is no match on the right. "
                            + "INNER JOIN only keeps matching rows, so students without enrollments disappear. With LEFT "
                            + "JOIN they stay, and the enrollment columns are NULL."
            )
    );
}
