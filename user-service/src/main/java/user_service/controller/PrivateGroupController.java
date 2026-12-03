package user_service.controller;
import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import org.springframework.http.*;
import user_service.service.PrivateGroupService;
@RestController @RequestMapping("/api/groups")
public class PrivateGroupController {
 private final PrivateGroupService service;
 public PrivateGroupController(PrivateGroupService service){this.service=service;}
 record Name(@NotBlank @Size(min=3,max=100) String name){}
 record Code(@NotBlank @Size(max=100) String code){}
 record Member(@NotNull @Positive Long userId){}
 private long user(Authentication a){return (Long)a.getPrincipal();}
 private ResponseEntity<?> ok(Object body){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);}
 private ResponseEntity<?> done(){return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();}
 @GetMapping public ResponseEntity<?> list(Authentication a){return ok(service.list(user(a)));}
 @PostMapping public ResponseEntity<?> create(Authentication a,@Valid @RequestBody Name n){return ok(Map.of("id",service.create(user(a),n.name())));}
 @PostMapping("/join") public ResponseEntity<?> join(Authentication a,@Valid @RequestBody Code c){return ok(Map.of("id",service.join(user(a),c.code())));}
 @GetMapping("/{id}") public ResponseEntity<?> detail(Authentication a,@PathVariable long id){return ok(service.detail(id,user(a)));}
 @PatchMapping("/{id}") public ResponseEntity<?> rename(Authentication a,@PathVariable long id,@Valid @RequestBody Name n){service.rename(id,user(a),n.name());return done();}
 @DeleteMapping("/{id}") public ResponseEntity<?> delete(Authentication a,@PathVariable long id){service.delete(id,user(a));return done();}
 @PostMapping("/{id}/leave") public ResponseEntity<?> leave(Authentication a,@PathVariable long id){service.leave(id,user(a));return done();}
 @PostMapping("/{id}/regenerate-code") public ResponseEntity<?> regenerate(Authentication a,@PathVariable long id){service.regenerate(id,user(a));return done();}
 @DeleteMapping("/{id}/members/{target}") public ResponseEntity<?> kick(Authentication a,@PathVariable long id,@PathVariable long target){service.kick(id,user(a),target);return done();}
 @PutMapping("/{id}/moderator") public ResponseEntity<?> moderator(Authentication a,@PathVariable long id,@Valid @RequestBody Member m){service.moderator(id,user(a),m.userId());return done();}
 @DeleteMapping("/{id}/moderator") public ResponseEntity<?> revoke(Authentication a,@PathVariable long id){service.moderator(id,user(a),null);return done();}
}
