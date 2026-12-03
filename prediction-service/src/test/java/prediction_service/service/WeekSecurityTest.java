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
@org.springframework.boot.test.context.SpringBootTest(properties={"spring.datasource.url=jdbc:postgresql://127.0.0.1:5432/plp_bloc_b_test","spring.datasource.username=plp_user","spring.datasource.password=${PLP_TEST_DB_PASSWORD}","spring.flyway.enabled=false","spring.jpa.hibernate.ddl-auto=validate","jwt.secret=bloc-b-test-only-key-012345678901234567890123456789"})
@org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named="PLP_RUN_BLOCK_B_INTEGRATION",matches="true")
class WeekSecurityTest {
 @org.springframework.beans.factory.annotation.Autowired org.springframework.web.context.WebApplicationContext context;
 org.springframework.test.web.servlet.MockMvc mvc;
 @BeforeEach void setup(){mvc=org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(context).apply(org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity()).build();}
 String token(String role){return io.jsonwebtoken.Jwts.builder().subject("test").claim("userId",1L).claim("role",role).expiration(new Date(System.currentTimeMillis()+60000)).signWith(io.jsonwebtoken.security.Keys.hmacShaKeyFor("bloc-b-test-only-key-012345678901234567890123456789".getBytes(java.nio.charset.StandardCharsets.UTF_8))).compact();}
 void check(String path,String bearer,int status)throws Exception{var req=org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(path).contentType("application/json").content("{\"scores\":[]}");if(bearer!=null)req.header("Authorization","Bearer "+bearer);mvc.perform(req).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().is(status));}
 @Test void noJwt()throws Exception{check("/api/predictions/gameweek/37",null,401);}
 @Test void invalidJwt()throws Exception{check("/api/predictions/gameweek/37","invalid",401);}
 @Test void userCannotAdmin()throws Exception{check("/api/admin/matches/gameweek/37/results",token("USER"),403);}
 @Test void adminReachesValidation()throws Exception{check("/api/admin/matches/gameweek/37/results",token("ADMIN"),400);}
 @Test void userReachesValidation()throws Exception{check("/api/predictions/gameweek/37",token("USER"),400);}
}
