package ru.practicum.comment;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CommentRepository extends JpaRepository<Comment, Long> {

    @Query("SELECT c FROM Comment c " +
            "JOIN FETCH c.event e " +
            "JOIN FETCH e.category " +
            "JOIN FETCH e.initiator " +
            "JOIN FETCH c.author " +
            "WHERE c.id = :id")
    Optional<Comment> findByIdWithDetails(@Param("id") Long id);

    @Query("SELECT c FROM Comment c " +
            "JOIN FETCH c.event e " +
            "JOIN FETCH e.category " +
            "JOIN FETCH e.initiator " +
            "JOIN FETCH c.author " +
            "WHERE c.id = :id AND c.author.id = :authorId")
    Optional<Comment> findByIdAndAuthorIdWithDetails(@Param("id") Long id,
                                                     @Param("authorId") Long authorId);

    Optional<Comment> findByIdAndAuthorId(Long id, Long authorId);

    @Query(value = "SELECT c FROM Comment c " +
            "JOIN FETCH c.event e " +
            "JOIN FETCH e.category " +
            "JOIN FETCH e.initiator " +
            "JOIN FETCH c.author " +
            "WHERE c.event.id = :eventId",
            countQuery = "SELECT COUNT(c) FROM Comment c WHERE c.event.id = :eventId")
    Page<Comment> findAllByEventId(@Param("eventId") Long eventId, Pageable pageable);

    @Query(value = "SELECT c FROM Comment c " +
            "JOIN FETCH c.event e " +
            "JOIN FETCH e.category " +
            "JOIN FETCH e.initiator " +
            "JOIN FETCH c.author " +
            "WHERE c.author.id = :authorId",
            countQuery = "SELECT COUNT(c) FROM Comment c WHERE c.author.id = :authorId")
    Page<Comment> findAllByAuthorId(@Param("authorId") Long authorId, Pageable pageable);

    @Query("DELETE FROM Comment c WHERE c.event.id IN :eventIds")
    void deleteAllByEventIdIn(@Param("eventIds") List<Long> eventIds);

    @Query("DELETE FROM Comment c WHERE c.author.id = :userId")
    void deleteAllByAuthorId(@Param("userId") Long userId);
}
