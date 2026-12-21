package ru.practicum.compilation;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import ru.practicum.compilation.model.Compilation;

import java.util.List;

@Repository
public interface CompilationRepository extends JpaRepository<Compilation, Long> {

    Page<Compilation> findAllByPinned(Boolean pinned, Pageable pageable);

    @Modifying
    @Query(value = "DELETE FROM compilation_events WHERE event_id IN (:eventIds)",
            nativeQuery = true)
    void deleteEventLinksByEventIds(@Param("eventIds") List<Long> eventIds);

    @Query(value = "SELECT * FROM compilations ORDER BY id LIMIT :size OFFSET :from",
            nativeQuery = true)
    List<Compilation> findAllWithOffset(@Param("from") int from, @Param("size") int size);

    @Query(value = "SELECT * FROM compilations WHERE pinned = :pinned ORDER BY id LIMIT :size OFFSET :from",
            nativeQuery = true)
    List<Compilation> findAllByPinnedWithOffset(@Param("pinned") boolean pinned,
                                                @Param("from") int from,
                                                @Param("size") int size);
}
