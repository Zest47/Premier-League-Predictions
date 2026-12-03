
package user_service.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.RejectedExecutionException;

import jakarta.annotation.PreDestroy;

@Service
public class AccountEmailService {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(
                    AccountEmailService.class
            );

    private final AccountTokenService accountTokenService;
    private final EmailService emailService;
    private final String frontendUrl;
    private final boolean passwordResetEnabled;
    private final boolean emailVerificationEnabled;

    private final ThreadPoolExecutor executor =
            new ThreadPoolExecutor(
                    1,
                    2,
                    30,
                    TimeUnit.SECONDS,
                    new ArrayBlockingQueue<>(100),
                    new ThreadPoolExecutor.AbortPolicy()
            );

    public AccountEmailService(
            AccountTokenService accountTokenService,
            EmailService emailService,

            @Value("${plp.frontend.url:http://localhost:5173}")
            String frontendUrl,

            @Value("${plp.password-reset.enabled:false}")
            boolean passwordResetEnabled,

            @Value("${plp.email-verification.enabled:false}")
            boolean emailVerificationEnabled
    ) {
        this.accountTokenService = accountTokenService;
        this.emailService = emailService;
        this.frontendUrl =
                frontendUrl.replaceAll("/+$", "");

        this.passwordResetEnabled =
                passwordResetEnabled;

        this.emailVerificationEnabled =
                emailVerificationEnabled;

        if (passwordResetEnabled
                || emailVerificationEnabled) {

            if (!emailService.isEnabled()) {
                throw new IllegalStateException(
                        "Email service must be enabled"
                );
            }

            URI uri = URI.create(this.frontendUrl);

            boolean validScheme =
                    "https".equals(uri.getScheme())
                    || (
                        "http".equals(uri.getScheme())
                        && "localhost".equals(uri.getHost())
                    );

            if (!validScheme
                    || uri.getHost() == null
                    || uri.getUserInfo() != null
                    || uri.getQuery() != null
                    || uri.getFragment() != null
                    || !uri.getPath().isEmpty()) {
                throw new IllegalStateException(
                        "Invalid frontend URL"
                );
            }
        }
    }

    public boolean isPasswordResetEnabled() {
        return passwordResetEnabled;
    }

    public boolean isEmailVerificationEnabled() {
        return emailVerificationEnabled;
    }

    public void requestPasswordReset(String email) {

        if (!passwordResetEnabled) {
            return;
        }

        submit(() ->
            accountTokenService
                    .createPasswordReset(email)
                    .ifPresent(data -> {

                        String link = frontendUrl
                                + "/reset-password#token="
                                + data.token();

                        emailService.sendEmail(
                                data.email(),
                                "Reinitialisation du mot de passe - PLP",
                                """
                                Bonjour,

                                Une demande de reinitialisation
                                de votre mot de passe a ete effectuee.

                                Utilisez ce lien :

                                %s

                                Ce lien expire dans 15 minutes.

                                Si vous n'etes pas a l'origine
                                de cette demande, ignorez cet email.

                                Premier League Predictions
                                """.formatted(link)
                        );
                    })
        );
    }

    public void requestEmailVerification(
            String username,
            String currentPassword
    ) {
        if (!emailVerificationEnabled) {
            return;
        }

        accountTokenService
                .createEmailVerification(
                        username,
                        currentPassword
                )
                .ifPresent(data -> submit(() -> {

                    String link = frontendUrl
                            + "/verify-email#token="
                            + data.token();

                    emailService.sendEmail(
                            data.email(),
                            "Verification de votre email - PLP",
                            """
                            Bonjour,

                            Confirmez votre adresse email
                            en utilisant ce lien :

                            %s

                            Ce lien expire dans 24 heures.

                            Si vous n'etes pas a l'origine
                            de cette demande, ignorez cet email.

                            Premier League Predictions
                            """.formatted(link)
                    );
                }));
    }

    private void submit(Runnable task) {
        try {
            executor.execute(() -> {
                try {
                    task.run();
                } catch (Exception exception) {
                    LOGGER.warn(
                            "Account email operation failed"
                    );
                }
            });
        } catch (RejectedExecutionException exception) {
            LOGGER.warn("Account email queue unavailable");

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "ACCOUNT_EMAIL_UNAVAILABLE"
            );
        }
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdown();

        try {
            if (!executor.awaitTermination(
                    20, TimeUnit.SECONDS
            )) {
                executor.shutdownNow();
            }
        } catch (InterruptedException exception) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
