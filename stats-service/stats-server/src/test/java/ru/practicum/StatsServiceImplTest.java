package ru.practicum;

import jakarta.transaction.Transactional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import ru.practicum.dto.EndpointHitDto;
import ru.practicum.dto.ViewStatsDto;
import ru.practicum.model.EndpointHit;
import ru.practicum.repository.StatsRepository;
import ru.practicum.service.StatsService;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class StatsServiceImplTest {

    @Autowired
    private StatsService statsService;

    @Autowired
    private StatsRepository statsRepository;

    @Test
    void saveHit_shouldSaveEntity() {
        EndpointHitDto dto = new EndpointHitDto();
        dto.setApp("test-app");
        dto.setUri("/test");
        dto.setIp("192.168.0.1");
        dto.setTimestamp(LocalDateTime.now());

        statsService.save(dto);

        List<EndpointHit> hits = statsRepository.findAll();
        assertThat(hits).hasSize(1);
        assertThat(hits.get(0).getApp()).isEqualTo("test-app");
        assertThat(hits.get(0).getUri()).isEqualTo("/test");
    }

    @Test
    void findStats_withUris_shouldReturnStats() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime start = now.minusDays(1);
        LocalDateTime end = now.plusDays(1);

        statsRepository.save(new EndpointHit(null, "test-app", "/test", "192.168.0.1", now));

        List<ViewStatsDto> stats = statsService.findStats(start, end, List.of("/test"));

        assertThat(stats).hasSize(1);
        assertThat(stats.get(0).getApp()).isEqualTo("test-app");
        assertThat(stats.get(0).getHits()).isEqualTo(1L);
    }

    @Test
    void findUniqueStats_withEmptyUris_shouldReturnUniqueStats() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime start = now.minusDays(1);
        LocalDateTime end = now.plusDays(1);

        statsRepository.save(new EndpointHit(null, "test-app", "/test", "192.168.0.1", now));
        statsRepository.save(new EndpointHit(null, "test-app", "/test", "192.168.0.1", now));
        statsRepository.save(new EndpointHit(null, "test-app", "/test", "192.168.0.2", now));

        List<ViewStatsDto> stats = statsService.findUniqueStats(start, end, List.of());

        assertThat(stats).hasSize(1);
        assertThat(stats.get(0).getHits()).isEqualTo(2L);
    }
}
