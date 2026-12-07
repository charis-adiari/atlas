package com.musketeers.service.vault;

import com.musketeers.domain.User;
import com.musketeers.domain.vault.FileType;
import com.musketeers.domain.vault.Vault;
import com.musketeers.dto.vault.VaultContentCountsResponse;
import com.musketeers.repository.UserRepository;
import com.musketeers.repository.vault.FileRepository;
import com.musketeers.repository.vault.VaultRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.ForbiddenException;

import java.util.UUID;

/**
 * Reads and removes the signed-in user's vaults in cloud storage. Every operation acts only on a vault the user owns,
 * and only once the user has verified their email address.
 */
@ApplicationScoped
public class VaultService {
    public static final String UNVERIFIED_EMAIL_MESSAGE = "Verify your email address before managing vaults.";

    private final UserRepository userRepository;
    private final VaultRepository vaultRepository;
    private final FileRepository fileRepository;

    public VaultService(UserRepository userRepository, VaultRepository vaultRepository, FileRepository fileRepository) {
        this.userRepository = userRepository;
        this.vaultRepository = vaultRepository;
        this.fileRepository = fileRepository;
    }

    /**
     * Counts the notes and canvases in one of the user's vaults, so the user can see what deleting it would remove.
     *
     * @param userId id of the signed-in user, taken from the verified token
     * @param vaultId id of the vault
     * @return the number of notes and of canvases in the vault
     * @throws EntityNotFoundException if the user no longer exists, or the vault does not exist or belongs to another
     *                                 user
     * @throws ForbiddenException if the user has not verified their email address
     */
    @Transactional
    public VaultContentCountsResponse getContentCounts(UUID userId, UUID vaultId) {
        Vault vault = findOwnedVault(userId, vaultId);

        return new VaultContentCountsResponse(
                fileRepository.countInVault(vault.id, FileType.NOTE),
                fileRepository.countInVault(vault.id, FileType.CANVAS)
        );
    }

    /**
     * Permanently deletes one of the user's vaults with all its folders, files and backlinks. The database cascades the
     * delete to everything inside the vault and clears any last-opened pointer to it, all in this one transaction, so a
     * failure leaves the vault and its contents untouched.
     *
     * @param userId id of the signed-in user, taken from the verified token
     * @param vaultId id of the vault to delete
     * @throws EntityNotFoundException if the user no longer exists, or the vault does not exist or belongs to another
     *                                 user
     * @throws ForbiddenException if the user has not verified their email address
     */
    @Transactional
    public void deleteVault(UUID userId, UUID vaultId) {
        Vault vault = findOwnedVault(userId, vaultId);
        vaultRepository.delete(vault);
        vaultRepository.flush();
    }

    /**
     * Loads a vault after checking that the user still exists, has verified their email address and owns it.
     *
     * @throws EntityNotFoundException if the user no longer exists, or the vault does not exist or belongs to another
     *                                 user
     * @throws ForbiddenException if the user has not verified their email address
     */
    private Vault findOwnedVault(UUID userId, UUID vaultId) {
        User user = userRepository.findById(userId);
        if (user == null) {
            throw new EntityNotFoundException("User not found");
        }
        if (user.emailVerifiedAt == null) {
            throw new ForbiddenException(UNVERIFIED_EMAIL_MESSAGE);
        }

        return vaultRepository.findOwned(vaultId, userId)
                .orElseThrow(() -> new EntityNotFoundException("Vault " + vaultId + " not found"));
    }
}
