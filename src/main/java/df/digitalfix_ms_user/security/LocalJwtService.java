package df.digitalfix_ms_user.security;

import df.digitalfix_ms_user.model.UserEntity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Emite JWT HS256 de mínimo privilegio para técnicos colaboradores (sin Entra ID).
 */
@Service
public class LocalJwtService {

    private static final long EXPIRATION_SECONDS = 8 * 3600L;
    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final byte[] secretBytes;

    public LocalJwtService(
            @Value("${LOCAL_JWT_SECRET:DigitalFixLocalSecretKey2026ParaTecnicosYClientesMin32Chars!}") String secret
    ) {
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
    }

    public String generateTechnicianToken(UserEntity user) {
        try {
            long now = Instant.now().getEpochSecond();
            Map<String, Object> header = Map.of("alg", "HS256", "typ", "JWT");

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("iss", "digitalfix-local");
            payload.put("sub", user.getEmail());
            payload.put("userId", user.getId());
            payload.put("name", (user.getNombre() + " " + user.getApellido()).trim());
            payload.put("roles", List.of(user.getRol().getCodigo()));
            payload.put("scp", "access_as_user");
            payload.put("iat", now);
            payload.put("exp", now + EXPIRATION_SECONDS);

            String encodedHeader = URL_ENCODER.encodeToString(objectMapper.writeValueAsBytes(header));
            String encodedPayload = URL_ENCODER.encodeToString(objectMapper.writeValueAsBytes(payload));
            String signingInput = encodedHeader + "." + encodedPayload;

            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secretBytes, "HmacSHA256"));
            String signature = URL_ENCODER.encodeToString(mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8)));

            return signingInput + "." + signature;
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo generar el token JWT local", e);
        }
    }
}

