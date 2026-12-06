package com.educore.lms.forum;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ForumPostRepository extends JpaRepository<ForumPost, Long> {

    Optional<ForumPost> findFirstByThreadIdAndAcceptedAnswerTrue(Long threadId);

    java.util.List<ForumPost> findByAuthorId(Long authorId);
}
