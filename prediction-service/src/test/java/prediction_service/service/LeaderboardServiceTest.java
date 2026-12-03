package prediction_service.service;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import org.springframework.test.util.ReflectionTestUtils;
import prediction_service.dto.*;
import prediction_service.entity.*;
import prediction_service.repository.*;
import java.time.*;
import java.util.*;
class LeaderboardServiceTest {
 @Test void ranksAndNames(){var repo=mock(PredictionRepository.class);var em=mock(jakarta.persistence.EntityManager.class);var query=mock(jakarta.persistence.Query.class);var service=new LeaderboardService(repo,new PredictionScoringService());ReflectionTestUtils.setField(service,"entityManager",em);when(em.createNativeQuery("SELECT id, username FROM users")).thenReturn(query);when(query.getResultList()).thenReturn(Arrays.asList(new Object[]{1L,"Alpha"},new Object[]{2L,"Beta"},new Object[]{3L,"Gamma"}));var m=PredictionWeekServiceTest.match(1,1,OffsetDateTime.now().minusDays(1),"FINISHED");m.setHomeScore(2);m.setAwayScore(1);var list=new ArrayList<Prediction>();for(long id:new long[]{3,2,1}){var p=new Prediction();p.setUserId(id);p.setMatch(m);p.setPredictedHomeScore(id==3?3:2);p.setPredictedAwayScore(1);list.add(p);}when(repo.findByMatch_StatusAndMatch_HomeScoreIsNotNullAndMatch_AwayScoreIsNotNull("FINISHED")).thenReturn(list);var r=service.getLeaderboard();assertEquals(List.of("Alpha","Beta","Gamma"),r.stream().map(LeaderboardResponse::username).toList());assertEquals(List.of(3,3,1),r.stream().map(LeaderboardResponse::totalPoints).toList());assertEquals(List.of(1,2,3),r.stream().map(LeaderboardResponse::rank).toList());}
}
