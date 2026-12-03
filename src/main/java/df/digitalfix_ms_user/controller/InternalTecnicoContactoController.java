package df.digitalfix_ms_user.controller;

import df.digitalfix_ms_user.repository.UserRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Endpoint interno (no expuesto por BFF) para que ms-workorders obtenga correos de los
 * técnicos de una cuadrilla al asignarla a una OT.
 */
@RestController
@RequestMapping("/api/internal/tecnicos-contacto")
public class InternalTecnicoContactoController {

    private final UserRepository userRepository;

    public InternalTecnicoContactoController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @GetMapping
    public ResponseEntity<List<Map<String, Object>>> obtenerContactos(@RequestParam List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return ResponseEntity.ok(List.of());
        }
        List<Map<String, Object>> resultado = userRepository.findAllById(ids).stream()
                .filter(u -> u.isActivo() && u.getEmail() != null && !u.getEmail().isBlank())
                .map(u -> Map.<String, Object>of(
                        "id", u.getId(),
                        "nombre", (u.getNombre() + " " + u.getApellido()).trim(),
                        "email", u.getEmail().trim()))
                .toList();
        return ResponseEntity.ok(resultado);
    }
}

