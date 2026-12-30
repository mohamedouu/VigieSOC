package ma.vigiesoc.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;

import ma.vigiesoc.commun.Problemes;
import tools.jackson.databind.json.JsonMapper;

/** Refus par défaut : tout ce qui n'est pas dans la liste publique demande une connexion complète (avec MFA). */
@Configuration
@EnableMethodSecurity
class ConfigurationSecurite {

    /** Les étapes de connexion vérifient elles-mêmes la session partielle. */
    private static final String[] PUBLIC = {"/actuator/health", "/api/auth/connexion", "/api/auth/mot-de-passe",
            "/api/auth/mfa/*", "/api/auth/deconnexion"};

    /** Jeton CSRF dans un cookie lisible par le frontend, qui le renvoie dans l'en-tête X-XSRF-TOKEN (ES-08). */
    @Bean
    CookieCsrfTokenRepository jetonsCsrf() {
        CookieCsrfTokenRepository jetons = CookieCsrfTokenRepository.withHttpOnlyFalse();
        jetons.setCookieCustomizer(cookie -> cookie.secure(true).sameSite("Strict"));
        return jetons;
    }

    @Bean
    SecurityFilterChain chaineSecurite(HttpSecurity http, ContexteSecuriteRepository contexte,
                                       CookieCsrfTokenRepository jetonsCsrf, JsonMapper json) throws Exception {
        return http
                .authorizeHttpRequests(acces -> acces
                        .requestMatchers(PUBLIC).permitAll()
                        .anyRequest().authenticated())
                .securityContext(securite -> securite.securityContextRepository(contexte))
                .csrf(csrf -> csrf.spa().csrfTokenRepository(jetonsCsrf))
                // ES-14. Le backend ne renvoie que du JSON : rien ne doit être chargé ni affiché dans un cadre.
                // S'ajoutent aux en-têtes par défaut : nosniff, X-Frame-Options, Cache-Control et HSTS en HTTPS.
                .headers(entetes -> entetes
                        .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                        .referrerPolicy(origine -> origine.policy(ReferrerPolicy.NO_REFERRER)))
                .requestCache(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .exceptionHandling(erreurs -> erreurs
                        .authenticationEntryPoint((requete, reponse, e) -> Problemes.ecrire(reponse, json,
                                HttpStatus.UNAUTHORIZED, "Connectez-vous pour continuer."))
                        .accessDeniedHandler((requete, reponse, e) -> Problemes.ecrire(reponse, json,
                                HttpStatus.FORBIDDEN, "Requête refusée. Rechargez la page et recommencez.")))
                .build();
    }
}
