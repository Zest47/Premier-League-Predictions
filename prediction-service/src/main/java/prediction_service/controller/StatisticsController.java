package prediction_service.controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import org.springframework.http.*;
import prediction_service.dto.StatisticsResponse;
import prediction_service.service.StatisticsService;
@RestController
@RequestMapping("/api/statistics")
public class StatisticsController {
 private final StatisticsService service;
 public StatisticsController(StatisticsService service){this.service=service;}
 @GetMapping("/me") public ResponseEntity<StatisticsResponse> me(Authentication auth){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.get((Long)auth.getPrincipal()));}
}
