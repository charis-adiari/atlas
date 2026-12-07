package com.musketeers.repository.vault;

import com.musketeers.domain.vault.FileType;
import com.musketeers.domain.vault.VaultFile;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

@ApplicationScoped
public class FileRepository implements PanacheRepositoryBase<VaultFile, UUID> {
    /**
     * Counts the files of one type in a vault, in every folder and at the top level.
     *
     * @param vaultId id of the vault
     * @param type the kind of file to count
     * @return the number of matching files, zero if there are none
     */
    public long countInVault(UUID vaultId, FileType type) {
        return count("vaultId = ?1 and type = ?2", vaultId, type);
    }
}
