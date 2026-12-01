
package user_service.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    // Identifiant ou mot de passe incorrect
    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<Map<String, String>> handleInvalidCredentials(
            InvalidCredentialsException exception
    ) {
        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(Map.of(
                        "error", exception.getMessage()
                ));
    }

    // Identifiant ou email déjà utilisé
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleDuplicateUser(
            IllegalArgumentException exception
    ) {
        String message = exception.getMessage();

        if ("Username already exists".equals(message)
                || "Email already exists".equals(message)) {

            return ResponseEntity
                    .status(HttpStatus.CONFLICT)
                    .body(Map.of(
                            "error",
                            "Cet identifiant ou cette adresse email est déjà utilisé."
                    ));
        }

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(Map.of(
                        "error", "Requête invalide."
                ));
    }

    // Validation des champs du formulaire
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidation(
            MethodArgumentNotValidException exception
    ) {
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(Map.of(
                        "error",
                        "Veuillez vérifier les informations saisies."
                ));
    }
    @ExceptionHandler(ResponseStatusException.class)
        public ResponseEntity<Map<String, String>> handleResponseStatus(
                ResponseStatusException exception
        ) {
        String code = exception.getReason();

        if ("TURNSTILE_INVALID".equals(code)) {
                return ResponseEntity.badRequest()
                        .body(Map.of(
                                "code", "TURNSTILE_INVALID",
                                "error",
                                "Veuillez renouveler la vérification de sécurité."
                        ));
        }

        if ("TURNSTILE_UNAVAILABLE".equals(code)) {
                return ResponseEntity.status(
                                HttpStatus.SERVICE_UNAVAILABLE
                        )
                        .body(Map.of(
                                "code", "TURNSTILE_UNAVAILABLE",
                                "error",
                                "La vérification de sécurité est temporairement indisponible."
                        ));
        }

        return ResponseEntity
                .status(exception.getStatusCode())
                .body(Map.of(
                        "error", "Impossible de traiter la requête."
                ));
        }
}
