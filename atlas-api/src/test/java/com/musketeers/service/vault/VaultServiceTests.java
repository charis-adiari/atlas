package com.musketeers.service.vault;

import com.musketeers.domain.User;
import com.musketeers.domain.vault.FileType;
import com.musketeers.domain.vault.Vault;
import com.musketeers.dto.vault.VaultContentCountsResponse;
import com.musketeers.repository.UserRepository;
import com.musketeers.repository.vault.FileRepository;
import com.musketeers.repository.vault.VaultRepository;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.PersistenceException;
import jakarta.ws.rs.ForbiddenException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class VaultServiceTests {
    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID VAULT_ID = UUID.randomUUID();

    @Mock
    UserRepository userRepository;

    @Mock
    VaultRepository vaultRepository;

    @Mock
    FileRepository fileRepository;

    VaultService vaultService;

    @BeforeEach
    void createService() {
        vaultService = new VaultService(userRepository, vaultRepository, fileRepository);
    }

    @Test
    void getContentCounts_ReturnsTheNoteAndCanvasCountsOfTheVault() {
        // Arrange
        givenVerifiedUser();
        givenOwnedVault();
        when(fileRepository.countInVault(VAULT_ID, FileType.NOTE)).thenReturn(12L);
        when(fileRepository.countInVault(VAULT_ID, FileType.CANVAS)).thenReturn(3L);

        // Act
        VaultContentCountsResponse counts = vaultService.getContentCounts(USER_ID, VAULT_ID);

        // Assert
        assertEquals(new VaultContentCountsResponse(12L, 3L), counts);
    }

    @Test
    void getContentCounts_WhenUserNoLongerExists_ThrowsEntityNotFoundException() {
        // Arrange
        when(userRepository.findById(USER_ID)).thenReturn(null);

        // Act
        Executable action = () -> vaultService.getContentCounts(USER_ID, VAULT_ID);

        // Assert
        assertThrows(EntityNotFoundException.class, action);
        verifyNoInteractions(vaultRepository, fileRepository);
    }

    @Test
    void getContentCounts_WhenEmailIsNotVerified_ThrowsForbiddenException() {
        // Arrange
        when(userRepository.findById(USER_ID)).thenReturn(user(null));

        // Act
        Executable action = () -> vaultService.getContentCounts(USER_ID, VAULT_ID);

        // Assert
        ForbiddenException thrown = assertThrows(ForbiddenException.class, action);
        assertEquals(VaultService.UNVERIFIED_EMAIL_MESSAGE, thrown.getMessage());
        verifyNoInteractions(vaultRepository, fileRepository);
    }

    @Test
    void getContentCounts_WhenVaultIsNotOwnedByTheUser_ThrowsEntityNotFoundExceptionNamingTheVault() {
        // Arrange
        givenVerifiedUser();
        when(vaultRepository.findOwned(VAULT_ID, USER_ID)).thenReturn(Optional.empty());

        // Act
        Executable action = () -> vaultService.getContentCounts(USER_ID, VAULT_ID);

        // Assert
        EntityNotFoundException thrown = assertThrows(EntityNotFoundException.class, action);
        assertTrue(thrown.getMessage().contains(VAULT_ID.toString()));
        verifyNoInteractions(fileRepository);
    }

    @Test
    void deleteVault_DeletesTheOwnedVaultAndFlushesBeforeReturning() {
        // Arrange
        givenVerifiedUser();
        Vault vault = givenOwnedVault();

        // Act
        vaultService.deleteVault(USER_ID, VAULT_ID);

        // Assert
        InOrder order = inOrder(vaultRepository);
        order.verify(vaultRepository).delete(vault);
        order.verify(vaultRepository).flush();
    }

    @Test
    void deleteVault_WhenUserNoLongerExists_ThrowsEntityNotFoundExceptionAndDeletesNothing() {
        // Arrange
        when(userRepository.findById(USER_ID)).thenReturn(null);

        // Act
        Executable action = () -> vaultService.deleteVault(USER_ID, VAULT_ID);

        // Assert
        assertThrows(EntityNotFoundException.class, action);
        verifyNoInteractions(vaultRepository);
    }

    @Test
    void deleteVault_WhenEmailIsNotVerified_ThrowsForbiddenExceptionAndDeletesNothing() {
        // Arrange
        when(userRepository.findById(USER_ID)).thenReturn(user(null));

        // Act
        Executable action = () -> vaultService.deleteVault(USER_ID, VAULT_ID);

        // Assert
        assertThrows(ForbiddenException.class, action);
        verifyNoInteractions(vaultRepository);
    }

    @Test
    void deleteVault_WhenVaultIsNotOwnedByTheUser_ThrowsEntityNotFoundExceptionAndDeletesNothing() {
        // Arrange
        givenVerifiedUser();
        when(vaultRepository.findOwned(VAULT_ID, USER_ID)).thenReturn(Optional.empty());

        // Act
        Executable action = () -> vaultService.deleteVault(USER_ID, VAULT_ID);

        // Assert
        assertThrows(EntityNotFoundException.class, action);
        verify(vaultRepository, never()).delete(any(Vault.class));
    }

    @Test
    void deleteVault_WhenTheDatabaseRejectsTheDelete_PropagatesTheFailure() {
        // Arrange
        givenVerifiedUser();
        givenOwnedVault();
        PersistenceException failure = new PersistenceException("Delete rejected");
        doThrow(failure).when(vaultRepository).flush();

        // Act
        Executable action = () -> vaultService.deleteVault(USER_ID, VAULT_ID);

        // Assert
        assertSame(failure, assertThrows(PersistenceException.class, action));
    }

    /**
     * Makes the user repository return a user who has verified their email address.
     */
    private void givenVerifiedUser() {
        when(userRepository.findById(USER_ID)).thenReturn(user(Instant.now()));
    }

    /**
     * Makes the vault repository return a vault owned by the user.
     *
     * @return the vault it returns
     */
    private Vault givenOwnedVault() {
        Vault vault = new Vault();
        vault.id = VAULT_ID;
        vault.userId = USER_ID;
        vault.name = "Personal";
        when(vaultRepository.findOwned(VAULT_ID, USER_ID)).thenReturn(Optional.of(vault));
        return vault;
    }

    /**
     * Builds the signed-in user.
     *
     * @param emailVerifiedAt when the email address was verified, or null if it has not been
     */
    private static User user(Instant emailVerifiedAt) {
        User user = new User();
        user.id = USER_ID;
        user.email = "ada@example.com";
        user.emailVerifiedAt = emailVerifiedAt;
        return user;
    }
}
