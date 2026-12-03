package prediction_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import prediction_service.entity.Match;

import java.time.OffsetDateTime;
import java.util.List;

public interface MatchRepository extends JpaRepository<Match, Long> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select m from Match m where m.gameweek = :week order by m.id")
    List<Match> lockWeek(@org.springframework.data.repository.query.Param("week") Integer week);

    // Matchs d'une journée
    List<Match> findByGameweekOrderByStartDateAsc(Integer gameweek);

    // Matchs à venir
    List<Match> findByStartDateAfterAndStatusOrderByStartDateAsc(
            OffsetDateTime date,
            String status
    );

}
