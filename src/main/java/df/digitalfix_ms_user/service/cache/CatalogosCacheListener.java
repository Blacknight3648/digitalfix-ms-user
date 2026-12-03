package df.digitalfix_ms_user.service.cache;

import jakarta.persistence.PostPersist;
import jakarta.persistence.PostRemove;
import jakarta.persistence.PostUpdate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Invalida {@link CatalogosEnCache} cuando Hibernate escribe un rol, una empresa o un área. Va en la
 * entidad y no en cada servicio, así un camino de escritura nuevo no puede olvidarse de limpiar la
 * copia. Spring crea el listener (SpringBeanContainer de Hibernate) y le inyecta la caché.
 */
public class CatalogosCacheListener {

    private final CatalogosEnCache cache;

    public CatalogosCacheListener(CatalogosEnCache cache) {
        this.cache = cache;
    }

    @PostPersist
    @PostUpdate
    @PostRemove
    void alEscribir(Object entidad) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            cache.invalidar();
            return;
        }
        // Si la transacción se revierte, la base no cambió y la copia sigue siendo válida.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                cache.invalidar();
            }
        });
    }
}
