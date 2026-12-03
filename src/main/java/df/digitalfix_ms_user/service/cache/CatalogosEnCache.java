package df.digitalfix_ms_user.service.cache;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Copia en memoria de los catálogos que casi no cambian (roles, empresas y áreas). La pantalla de
 * usuarios los pide junto con la lista de usuarios y cada consulta a Oracle Autonomous cruza la red;
 * con la copia solo la lista de usuarios va a la base de datos.
 *
 * <p>Cómo se mantiene al día:
 * <ul>
 *   <li>Cualquier alta, cambio o baja de ROLES, EMPRESAS o AREAS hecha por este servicio la invalida
 *   al confirmarse la transacción ({@link CatalogosCacheListener}); nunca antes del commit.</li>
 *   <li>Una carga que empezó antes de una invalidación no se guarda (contador {@code version}).</li>
 *   <li>Lo leído dentro de una transacción de escritura no se guarda: podría revertirse.</li>
 *   <li>El TTL cubre los cambios hechos fuera del servicio (roles y empresas hoy solo cambian por SQL).</li>
 * </ul>
 * La copia es por instancia: con más de una réplica, las demás se actualizan al vencer el TTL.
 */
@Component
public class CatalogosEnCache {

    public enum Catalogo { ROLES, EMPRESAS, AREAS }

    private record Foto(List<?> datos, Instant venceEn) {
    }

    private final Duration ttl;

    // version y fotos se leen y cambian juntas bajo el candado de esta instancia.
    private long version;
    private final Map<Catalogo, Foto> fotos = new EnumMap<>(Catalogo.class);

    public CatalogosEnCache(@Value("${digitalfix.cache.catalogos.ttl:PT5M}") Duration ttl) {
        this.ttl = ttl;
    }

    /**
     * Devuelve la copia vigente o la carga con {@code cargar}. La lista cargada debe ser inmutable,
     * porque se comparte entre peticiones.
     */
    @SuppressWarnings("unchecked")
    public <T> List<T> obtener(Catalogo catalogo, Supplier<List<T>> cargar) {
        long versionAlCargar;
        synchronized (this) {
            Foto actual = fotos.get(catalogo);
            if (actual != null && Instant.now().isBefore(actual.venceEn())) {
                return (List<T>) actual.datos();
            }
            versionAlCargar = version;
        }

        List<T> cargados = List.copyOf(cargar.get());

        if (!dentroDeTransaccionDeEscritura()) {
            synchronized (this) {
                if (version == versionAlCargar) {
                    fotos.put(catalogo, new Foto(cargados, Instant.now().plus(ttl)));
                }
            }
        }
        return cargados;
    }

    /** Descarta todas las copias: la próxima lectura de cada catálogo vuelve a la base de datos. */
    public synchronized void invalidar() {
        version++;
        fotos.clear();
    }

    private static boolean dentroDeTransaccionDeEscritura() {
        return TransactionSynchronizationManager.isActualTransactionActive()
                && !TransactionSynchronizationManager.isCurrentTransactionReadOnly();
    }
}
