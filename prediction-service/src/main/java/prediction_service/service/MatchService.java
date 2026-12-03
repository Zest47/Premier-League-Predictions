package prediction_service.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import prediction_service.dto.MatchResponse;
import prediction_service.repository.MatchRepository;
import prediction_service.dto.UpdateMatchResultRequest;
import prediction_service.entity.Match;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class MatchService {

    private final MatchRepository matchRepository;

    public MatchService(MatchRepository matchRepository) {
        this.matchRepository = matchRepository;
    }

    @Transactional(readOnly = true)
    public List<MatchResponse> findAll() {
        return matchRepository.findAll()
                .stream()
                .map(MatchResponse::new)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<MatchResponse> findById(Long id) {
        return matchRepository.findById(id)
                .map(MatchResponse::new);
    }

    @Transactional(readOnly = true)
    public List<MatchResponse> findByGameweek(Integer gameweek) {

        if (gameweek == null || gameweek < 1) {
            throw new IllegalArgumentException("Invalid gameweek");
        }

        return matchRepository
                .findByGameweekOrderByStartDateAsc(gameweek)
                .stream()
                .map(MatchResponse::new)
                .toList();
    }

    @Transactional
    public MatchResponse updateMatchResult(
            Long matchId,
            UpdateMatchResultRequest request
    ) {
        Match match = matchRepository.findById(matchId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Match not found")
                );

        matchRepository.lockWeek(match.getGameweek());
        entityManager.refresh(match);
        if (match.getStartDate().isAfter(OffsetDateTime.now())) {
            throw new IllegalStateException(
                    "Match result cannot be updated before kickoff"
            );
        }
        if (!"SCHEDULED".equals(match.getStatus())
                && !"LIVE".equals(match.getStatus()) && !"FINISHED".equals(match.getStatus())) {
            throw new IllegalStateException(
                    "Match result cannot be updated in its current status"
            );
        }

        match.setHomeScore(request.homeScore());
        match.setAwayScore(request.awayScore());
        match.setStatus("FINISHED");

        Match updatedMatch = matchRepository.save(match);

        return new MatchResponse(updatedMatch);
    }

    @Transactional(readOnly = true)
    public List<MatchResponse> findUpcomingMatches() {

        return matchRepository
                .findByStartDateAfterAndStatusOrderByStartDateAsc(
                        OffsetDateTime.now(),
                        "SCHEDULED"
                )
                .stream()
                .map(MatchResponse::new)
                .toList();
    }

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entityManager;

    @Transactional
    public List<MatchResponse> saveWeek(Integer week, prediction_service.dto.WeekScores request) {
        var byId = new java.util.HashMap<Long, Match>();
        matchRepository.lockWeek(week).forEach(m -> byId.put(m.getId(), m));
        var seen = new java.util.HashSet<Long>();
        var result = new java.util.ArrayList<MatchResponse>();
        for (var score : request.scores()) {
            var match = byId.get(score.matchId());
            if (match == null || !seen.add(score.matchId())) throw new IllegalArgumentException("Invalid or duplicate match");
            if (!java.util.Set.of("SCHEDULED", "LIVE", "FINISHED").contains(match.getStatus()) || match.getStartDate().isAfter(OffsetDateTime.now()))
                throw new IllegalStateException("Match result cannot be updated in its current status");
            match.setHomeScore(score.homeScore()); match.setAwayScore(score.awayScore()); match.setStatus("FINISHED");
            result.add(new MatchResponse(matchRepository.save(match)));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public java.util.Map<String, Object> gameweeks() {
        var grouped = new java.util.TreeMap<Integer, List<Match>>();
        for (var match : matchRepository.findAll()) grouped.computeIfAbsent(match.getGameweek(), k -> new java.util.ArrayList<>()).add(match);
        var now = OffsetDateTime.now();
        Integer current = null;
        for (var entry : grouped.entrySet()) {
            if (entry.getValue().stream().anyMatch(m -> "LIVE".equals(m.getStatus()) || ("SCHEDULED".equals(m.getStatus()) && m.getStartDate().isAfter(now)))) { current = entry.getKey(); break; }
        }
        if (current == null && !grouped.isEmpty()) current = grouped.lastKey();
        var weeks = new java.util.ArrayList<java.util.Map<String,Object>>();
        for (var entry : grouped.entrySet()) {
            var deadline = entry.getValue().stream().map(Match::getStartDate).min(OffsetDateTime::compareTo).orElseThrow().minusHours(1);
            weeks.add(java.util.Map.of("gameweek", entry.getKey(), "deadline", deadline, "locked", !now.isBefore(deadline)));
        }
        var response = new java.util.HashMap<String,Object>();
        response.put("currentGameweek", current); response.put("weeks", weeks); response.put("serverTime", now);
        return response;
    }
}
