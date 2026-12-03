package prediction_service.controller;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import org.springframework.http.*;
import prediction_service.service.LeaderboardService;
import prediction_service.dto.LeaderboardResponse;
@RestController
public class GroupLeaderboardController {
 private final JdbcTemplate db; private final LeaderboardService leaderboard;
 public GroupLeaderboardController(JdbcTemplate db,LeaderboardService leaderboard){this.db=db;this.leaderboard=leaderboard;}
 @GetMapping("/api/groups/{id}/leaderboard")
 @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
 public ResponseEntity<?> get(@PathVariable long id,Authentication auth){
  var members=db.queryForList("SELECT u.id,u.username FROM group_members m JOIN users u ON u.id=m.user_id WHERE m.group_id=?",id);
  if(members.stream().noneMatch(m->((Number)m.get("id")).longValue()==(Long)auth.getPrincipal()))return ResponseEntity.status(404).cacheControl(CacheControl.noStore()).body(Map.of("error","Groupe introuvable."));
  Map<Long,LeaderboardResponse> all=new HashMap<>();for(var r:leaderboard.getLeaderboard())all.put(r.userId(),r);
  List<LeaderboardResponse> rows=new ArrayList<>();for(var m:members){long uid=((Number)m.get("id")).longValue();rows.add(all.getOrDefault(uid,new LeaderboardResponse(0,uid,(String)m.get("username"),0,0,0,0)));}
  rows.sort(Comparator.comparingInt(LeaderboardResponse::totalPoints).reversed().thenComparing(Comparator.comparingInt(LeaderboardResponse::exactScores).reversed()).thenComparingLong(LeaderboardResponse::userId));
  List<LeaderboardResponse> result=new ArrayList<>();for(var r:rows)result.add(new LeaderboardResponse(result.size()+1,r.userId(),r.username(),r.totalPoints(),r.exactScores(),r.correctResults(),r.predictionsCount()));
  return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(result);
 }
}
