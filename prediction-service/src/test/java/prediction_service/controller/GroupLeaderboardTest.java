package prediction_service.controller;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import prediction_service.service.LeaderboardService;
import prediction_service.dto.LeaderboardResponse;
import java.util.*;
class GroupLeaderboardTest {
 @Test void outsiderDenied(){var db=mock(JdbcTemplate.class);var service=mock(LeaderboardService.class);var auth=mock(Authentication.class);when(auth.getPrincipal()).thenReturn(9L);when(db.queryForList(anyString(),eq(1L))).thenReturn(List.of(Map.of("id",1L,"username","Owner")));assertEquals(404,new GroupLeaderboardController(db,service).get(1L,auth).getStatusCode().value());verifyNoInteractions(service);}
 @Test void privateRanksIncludeZero(){var db=mock(JdbcTemplate.class);var service=mock(LeaderboardService.class);var auth=mock(Authentication.class);when(auth.getPrincipal()).thenReturn(1L);when(db.queryForList(anyString(),eq(1L))).thenReturn(List.of(Map.of("id",1L,"username","Owner"),Map.of("id",2L,"username","Member")));when(service.getLeaderboard()).thenReturn(List.of(new LeaderboardResponse(1,9L,"Outside",30,10,0,10),new LeaderboardResponse(2,1L,"Owner",3,1,0,1)));var response=new GroupLeaderboardController(db,service).get(1L,auth);assertEquals(200,response.getStatusCode().value());assertEquals("no-store",response.getHeaders().getCacheControl());assertEquals(List.of(new LeaderboardResponse(1,1L,"Owner",3,1,0,1),new LeaderboardResponse(2,2L,"Member",0,0,0,0)),response.getBody());}
}
