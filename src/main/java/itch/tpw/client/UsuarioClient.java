package itch.tpw.client;

import java.util.List;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Component
public class UsuarioClient {

    private final WebClient webClient;

    public UsuarioClient(WebClient.Builder builder) {
        this.webClient = builder.baseUrl("http://ms-usuarios").build();
    }

    public List<UsuarioResponse> obtenerTodosLosUsuarios(String token) {
        try {
            var request = webClient.get()
                    .uri("/api/v1/usuarios?tipo=&estado=");

            if (token != null && !token.isBlank()) {
                String headerAuth = token.startsWith("Bearer ") ? token : "Bearer " + token;
                request.header("Authorization", headerAuth);
            }

            List<UsuarioResponse> lista = request.retrieve()
                    .bodyToMono(new ParameterizedTypeReference<List<UsuarioResponse>>() {})
                    .block();

            return lista != null ? lista : List.of();
        } catch (Exception e) {
            System.err.println(">>> MS-USUARIOS no disponible en Reportes. Usando datos de prueba: " + e.getMessage());
            
            // DATOS FALSOS PARA PODER PROBAR EL PDF Y LAS GRÁFICAS DE REPORTES
            UsuarioResponse u1 = new UsuarioResponse(); u1.setId(1L); u1.setTipoUsuario("ESTUDIANTE"); u1.setEstado("ACTIVO");
            UsuarioResponse u2 = new UsuarioResponse(); u2.setId(2L); u2.setTipoUsuario("ESTUDIANTE"); u2.setEstado("ACTIVO");
            UsuarioResponse u3 = new UsuarioResponse(); u3.setId(3L); u3.setTipoUsuario("DOCENTE"); u3.setEstado("ACTIVO");
            UsuarioResponse u4 = new UsuarioResponse(); u4.setId(4L); u4.setTipoUsuario("ADMIN"); u4.setEstado("INACTIVO");
            
            return List.of(u1, u2, u3, u4);
        }
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class UsuarioResponse {
        private Long id;
        private String nombre;
        private String apellidos;
        private String email;
        private String tipoUsuario;
        private String estado; // String ("ACTIVO" / "INACTIVO") según Contrato v3
    }
}