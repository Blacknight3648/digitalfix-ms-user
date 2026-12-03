package df.digitalfix_ms_user.service.cache;

import df.digitalfix_ms_user.service.cache.CatalogosEnCache.Catalogo;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/** Cuándo la copia de roles, empresas y áreas se reutiliza y cuándo se descarta. */
class CatalogosEnCacheTest {

    private final CatalogosEnCache cache = new CatalogosEnCache(Duration.ofMinutes(5));
    private final CatalogosCacheListener listener = new CatalogosCacheListener(cache);
    private final AtomicInteger cargas = new AtomicInteger();

    @AfterEach
    void limpiarTransaccionSimulada() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        TransactionSynchronizationManager.setActualTransactionActive(false);
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(false);
    }

    @Test
    void segundaLecturaNoVuelveALaBaseDeDatos() {
        cache.obtener(Catalogo.ROLES, contar(List.of("ADMIN")));
        cache.obtener(Catalogo.ROLES, contar(List.of("ADMIN")));

        assertThat(cargas).hasValue(1);
    }

    @Test
    void cadaCatalogoTieneSuPropiaCopia() {
        assertThat(cache.obtener(Catalogo.ROLES, contar(List.of("ADMIN")))).containsExactly("ADMIN");
        assertThat(cache.obtener(Catalogo.AREAS, contar(List.of("Operaciones")))).containsExactly("Operaciones");

        assertThat(cargas).hasValue(2);
    }

    @Test
    void escrituraConfirmadaDescartaLaCopia() {
        cache.obtener(Catalogo.AREAS, contar(List.of("Operaciones")));

        TransactionSynchronizationManager.initSynchronization();
        listener.alEscribir(new Object());
        List<TransactionSynchronization> pendientes = TransactionSynchronizationManager.getSynchronizations();
        TransactionSynchronizationManager.clearSynchronization();
        pendientes.forEach(TransactionSynchronization::afterCommit);

        assertThat(cache.obtener(Catalogo.AREAS, contar(List.of("Operaciones", "Ventas"))))
                .containsExactly("Operaciones", "Ventas");
        assertThat(cargas).hasValue(2);
    }

    @Test
    void escrituraSinConfirmarNoDescartaLaCopia() {
        cache.obtener(Catalogo.AREAS, contar(List.of("Operaciones")));

        TransactionSynchronizationManager.initSynchronization();
        listener.alEscribir(new Object());
        cache.obtener(Catalogo.AREAS, contar(List.of("Operaciones", "Ventas")));

        assertThat(cargas).hasValue(1);
    }

    @Test
    void cargaQueTerminaDespuesDeUnaInvalidacionNoSeGuarda() {
        cache.obtener(Catalogo.ROLES, () -> {
            cache.invalidar(); // otra petición confirma un cambio mientras se lee la tabla
            return List.of("VIEJO");
        });

        assertThat(cache.obtener(Catalogo.ROLES, contar(List.of("NUEVO")))).containsExactly("NUEVO");
    }

    @Test
    void lecturaDentroDeUnaTransaccionDeEscrituraNoSeGuarda() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        cache.obtener(Catalogo.AREAS, contar(List.of("Sin confirmar")));
        TransactionSynchronizationManager.setActualTransactionActive(false);

        assertThat(cache.obtener(Catalogo.AREAS, contar(List.of("Operaciones")))).containsExactly("Operaciones");
    }

    @Test
    void copiaVencidaSeVuelveACargar() {
        CatalogosEnCache sinTtl = new CatalogosEnCache(Duration.ZERO);

        sinTtl.obtener(Catalogo.EMPRESAS, contar(List.of("DigitalFix")));
        sinTtl.obtener(Catalogo.EMPRESAS, contar(List.of("DigitalFix")));

        assertThat(cargas).hasValue(2);
    }

    private <T> Supplier<List<T>> contar(List<T> datos) {
        return () -> {
            cargas.incrementAndGet();
            return datos;
        };
    }
}
