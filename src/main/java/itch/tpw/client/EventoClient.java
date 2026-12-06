package itch.tpw.client;

import java.util.List;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Component
public class EventoClient {

    private final WebClient webClient;

    public EventoClient(WebClient.Builder builder) {
        this.webClient = builder.baseUrl("http://ms-eventos").build();
    }

    public List<EventoResponse> obtenerTodosLosEventos(String token) {
        try {
            var request = webClient.get()
                    .uri("/api/v1/eventos");

            if (token != null && !token.isBlank()) {
                String headerAuth = token.startsWith("Bearer ") ? token : "Bearer " + token;
                request.header("Authorization", headerAuth);
            }

            List<EventoResponse> lista = request.retrieve()
                    .bodyToMono(new ParameterizedTypeReference<List<EventoResponse>>() {})
                    .block();

            return lista != null ? lista : List.of();
        } catch (Exception e) {
            System.err.println(">>> MS-EVENTOS no disponible en Reportes. Usando datos de prueba: " + e.getMessage());

            EventoResponse e1 = new EventoResponse(); e1.setId(1L); e1.setEstado("PROGRAMADO"); e1.setEsAlAireLibre(true);
            EventoResponse e2 = new EventoResponse(); e2.setId(2L); e2.setEstado("PROGRAMADO"); e2.setEsAlAireLibre(false);
            EventoResponse e3 = new EventoResponse(); e3.setId(3L); e3.setEstado("FINALIZADO"); e3.setEsAlAireLibre(true);
            EventoResponse e4 = new EventoResponse(); e4.setId(4L); e4.setEstado("EN CURSO"); e4.setEsAlAireLibre(false);

            return List.of(e1, e2, e3, e4);
        }
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class EventoResponse {
        private Long id;
        private String titulo;
        private String estado;
        private Integer cupoMaximo;
        private Boolean esAlAireLibre;
        private String categoriaNombre;
        private String organizadorNombre;
        private String fecha;    // "2026-12-04" (null si aun no tiene reserva)
        private String fechaFin; // ultimo dia si dura varios dias
    }
}