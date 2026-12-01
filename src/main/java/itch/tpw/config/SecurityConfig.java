package itch.tpw.config;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import itch.tpw.client.AuthClient;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(
            HttpSecurity http,
            JwtService jwtService,
            AuthClient authClient,
            @Value("${auth.validar-sesion:true}") boolean validarSesion) throws Exception {

        http
            .cors(Customizer.withDefaults())
            .csrf(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .formLogin(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) -> {
                    Object motivo = req.getAttribute(JwtAuthFilter.ATRIBUTO_ERROR);
                    error(req, res, 401, "NO_AUTENTICADO",
                            motivo != null ? motivo.toString() : "Falta el token de autenticacion");
                })
                .accessDeniedHandler((req, res, ex) -> {
                    var quien = SecurityContextHolder.getContext().getAuthentication();
                    if (quien != null && quien.getPrincipal() instanceof UsuarioAutenticado u && u.faltaDosPasos()) {
                        error(req, res, 403, "DOS_PASOS_REQUERIDO", DosPasosObligatorio.MENSAJE);
                    } else {
                        error(req, res, 403, "SIN_PERMISO", "Tu rol no tiene acceso a esta accion");
                    }
                }))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health", "/actuator/health/**", "/error").permitAll()
                .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()

                // TEMPORAL para pruebas locales sin token (descomentar al volver a proteger):
                // .requestMatchers("/api/v1/reportes/**")
                //     .hasAnyRole("ORGANIZADOR", "ADMINISTRADOR")

                .anyRequest().permitAll())
                // .anyRequest().authenticated())
            .addFilterBefore(new JwtAuthFilter(jwtService, validarSesion ? authClient : null),
                    UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${cors.origenes:https://eventoitch-front.vercel.app,http://localhost:5173}") String origins) {
        CorsConfiguration config = new CorsConfiguration();
        List<String> lista = Arrays.stream(origins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        config.setAllowedOrigins(lista);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    private static void error(HttpServletRequest req, HttpServletResponse res, int status, String error, String mensaje)
            throws IOException {
        res.setStatus(status);
        res.setContentType("application/json; charset=UTF-8");
        res.getWriter().write("{\"timestamp\":\"" + LocalDateTime.now(ZoneId.of("America/Mexico_City")).withNano(0)
                + "\",\"status\":" + status + ",\"error\":\"" + error + "\",\"message\":\"" + mensaje.replace("\"", "'")
                + "\",\"path\":\"" + req.getRequestURI() + "\",\"detalles\":[]}");
    }
}
