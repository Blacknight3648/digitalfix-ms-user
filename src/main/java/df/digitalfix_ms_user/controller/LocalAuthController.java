package df.digitalfix_ms_user.controller;

import df.digitalfix_ms_user.service.LocalAuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth/tecnico")
public class LocalAuthController {

    private final LocalAuthService localAuthService;

    public LocalAuthController(LocalAuthService localAuthService) {
        this.localAuthService = localAuthService;
    }

    public record LoginRequest(String email, String password) {}
    public record EstablecerClaveRequest(String token, String password) {}
    public record ReenviarRequest(String email) {}

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@RequestBody LoginRequest request) {
        return ResponseEntity.ok(localAuthService.loginTecnico(request.email(), request.password()));
    }

    @PostMapping("/establecer-clave")
    public ResponseEntity<Map<String, Object>> establecerClave(@RequestBody EstablecerClaveRequest request) {
        return ResponseEntity.ok(localAuthService.establecerClave(request.token(), request.password()));
    }

    @PostMapping("/reenviar-clave")
    public ResponseEntity<Map<String, String>> reenviar(@RequestBody ReenviarRequest request) {
        localAuthService.reenviarInvitacion(request.email());
        return ResponseEntity.ok(Map.of("status", "ENVIADO"));
    }
}

