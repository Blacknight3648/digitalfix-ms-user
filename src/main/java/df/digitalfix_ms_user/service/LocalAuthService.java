package df.digitalfix_ms_user.service;

import df.digitalfix_ms_user.model.UserEntity;
import df.digitalfix_ms_user.model.enums.EntityStatus;
import df.digitalfix_ms_user.repository.UserRepository;
import df.digitalfix_ms_user.security.LocalJwtService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class LocalAuthService {

    private static final Logger log = LoggerFactory.getLogger(LocalAuthService.class);

    private final UserRepository userRepository;
    private final LocalJwtService jwtService;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final RestClient restClient = RestClient.create();

    @Value("${MS_NOTIFY_URL:http://localhost:8083}")
    private String notifyUrl;

    @Value("${FRONTEND_PUBLIC_URL:http://localhost:4200}")
    private String frontendPublicUrl;

    public LocalAuthService(UserRepository userRepository, LocalJwtService jwtService) {
        this.userRepository = userRepository;
        this.jwtService = jwtService;
    }

    @Transactional
    public void enviarInvitacionClaveSiEsTecnico(UserEntity user) {
        if (user == null || user.getRol() == null || !"TECNICO".equalsIgnoreCase(user.getRol().getCodigo())) {
            return;
        }
        String token = UUID.randomUUID().toString();
        user.setPasswordResetToken(token);
        user.setPasswordResetExpires(LocalDateTime.now().plusHours(48));
        userRepository.save(user);

        String base = frontendPublicUrl.split(",")[0].trim();
        String setupUrl = base + "/establecer-clave?token=" + token;
        String nombreCompleto = (user.getNombre() + " " + user.getApellido()).trim();

        Map<String, Object> emailBody = new LinkedHashMap<>();
        emailBody.put("emailTo", user.getEmail());
        emailBody.put("subject", "DigitalFix — Configura tu contraseña de acceso técnico");
        emailBody.put("templateName", "technician-password-setup");
        emailBody.put("workOrderId", user.getId());
        emailBody.put("clientName", nombreCompleto);
        emailBody.put("templateAttributes", Map.of("setupUrl", setupUrl));

        try {
            restClient.post()
                    .uri(notifyUrl + "/api/v1/public/notificaciones/email")
                    .body(emailBody)
                    .retrieve()
                    .toBodilessEntity();
            log.info("[TECNICO] Correo de activación de contraseña enviado a {}", user.getEmail());
        } catch (Exception e) {
            log.warn("[TECNICO] No se pudo enviar el correo de activación a {}: {}", user.getEmail(), e.getMessage());
        }
    }

    @Transactional
    public Map<String, Object> establecerClave(String token, String password) {
        if (token == null || token.isBlank() || password == null || password.length() < 6) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Token inválido o contraseña menor a 6 caracteres");
        }
        UserEntity user = userRepository.findByPasswordResetToken(token.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "El enlace no es válido o ya fue usado"));

        if (user.getPasswordResetExpires() != null && user.getPasswordResetExpires().isBefore(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El enlace ha expirado. Solicita uno nuevo.");
        }

        user.setPasswordHash(passwordEncoder.encode(password));
        user.setPasswordResetToken(null);
        user.setPasswordResetExpires(null);
        userRepository.save(user);

        return buildAuthResponse(user);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> loginTecnico(String email, String password) {
        if (email == null || password == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Credenciales inválidas");
        }
        UserEntity user = userRepository.findByEmailAndEstado(email.trim().toLowerCase(), EntityStatus.ACTIVO)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Credenciales inválidas"));

        if (!"TECNICO".equalsIgnoreCase(user.getRol().getCodigo())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Este acceso es exclusivo para técnicos colaboradores");
        }
        if (user.getPasswordHash() == null || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Correo o contraseña incorrectos");
        }

        return buildAuthResponse(user);
    }

    @Transactional
    public void reenviarInvitacion(String email) {
        UserEntity user = userRepository.findByEmailAndEstado(email.trim().toLowerCase(), EntityStatus.ACTIVO)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Técnico no encontrado"));
        enviarInvitacionClaveSiEsTecnico(user);
    }

    private Map<String, Object> buildAuthResponse(UserEntity user) {
        String token = jwtService.generateTechnicianToken(user);
        Map<String, Object> usuario = new LinkedHashMap<>();
        usuario.put("id", user.getId());
        usuario.put("email", user.getEmail());
        usuario.put("nombre", user.getNombre());
        usuario.put("apellido", user.getApellido());
        usuario.put("nombreCompleto", (user.getNombre() + " " + user.getApellido()).trim());
        usuario.put("rol", user.getRol().getCodigo());

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("accessToken", token);
        resp.put("usuario", usuario);
        return resp;
    }
}

