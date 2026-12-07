package com.musketeers.repository.vault;

import com.musketeers.domain.vault.Vault;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class VaultRepository implements PanacheRepositoryBase<Vault, UUID> {
    /**
     * Finds a vault only if it belongs to the given user, so a vault owned by someone else looks the same as one that
     * does not exist.
     *
     * @param vaultId id of the vault
     * @param userId id of the user who must own it
     * @return the vault, or empty if it does not exist or belongs to another user
     */
    public Optional<Vault> findOwned(UUID vaultId, UUID userId) {
        return find("id = ?1 and userId = ?2", vaultId, userId).firstResultOptional();
    }
}
