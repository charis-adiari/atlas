package com.musketeers.api.vaults;

import com.musketeers.api.middleware.ApiProblemDetail;
import com.musketeers.dto.migration.MigrationRequest;
import com.musketeers.dto.vault.VaultContentCountsResponse;
import com.musketeers.service.migration.MigrationService;
import com.musketeers.service.vault.VaultService;
import io.quarkus.security.Authenticated;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponses;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.util.UUID;

@Path("/vaults")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@Tag(name = "Vaults", description = "Operations on the signed-in user's vaults")
public class VaultController {
    private final MigrationService migrationService;
    private final VaultService vaultService;
    private final JsonWebToken jwt;

    public VaultController(MigrationService migrationService, VaultService vaultService, JsonWebToken jwt) {
        this.migrationService = migrationService;
        this.vaultService = vaultService;
        this.jwt = jwt;
    }

    @GET
    @Path("/{vaultId}/content-counts")
    @Operation(
            summary = "Count the notes and canvases in a vault",
            description = "Returns how many notes and canvases the vault holds, at any depth, so the user can see what "
                    + "deleting it would remove. Folders are not counted. The vault must belong to the signed-in user, "
                    + "who must have verified their email address."
    )
    @APIResponses({
            @APIResponse(
                    responseCode = "200", description = "The counts",
                    content = @Content(schema = @Schema(implementation = VaultContentCountsResponse.class))
            ),
            @APIResponse(responseCode = "401", description = "Missing or invalid access token"),
            @APIResponse(
                    responseCode = "403", description = "The email address has not been verified yet",
                    content = @Content(schema = @Schema(implementation = ApiProblemDetail.class))
            ),
            @APIResponse(
                    responseCode = "404",
                    description = "The vault does not exist or belongs to another user, or the account no longer "
                            + "exists",
                    content = @Content(schema = @Schema(implementation = ApiProblemDetail.class))
            )
    })
    public VaultContentCountsResponse getContentCounts(@PathParam("vaultId") UUID vaultId) {
        return vaultService.getContentCounts(currentUserId(), vaultId);
    }

    @DELETE
    @Path("/{vaultId}")
    @Operation(
            summary = "Permanently delete a vault",
            description = "Deletes the vault with all its folders, notes, canvases and links in one transaction, so "
                    + "either everything is removed or nothing is. If it was the user's last opened vault, that is "
                    + "cleared too. There is no undo. The vault must belong to the signed-in user, who must have "
                    + "verified their email address."
    )
    @APIResponses({
            @APIResponse(responseCode = "204", description = "The vault and everything in it were deleted"),
            @APIResponse(responseCode = "401", description = "Missing or invalid access token"),
            @APIResponse(
                    responseCode = "403", description = "The email address has not been verified yet. Nothing was "
                            + "deleted",
                    content = @Content(schema = @Schema(implementation = ApiProblemDetail.class))
            ),
            @APIResponse(
                    responseCode = "404",
                    description = "The vault does not exist or belongs to another user, or the account no longer "
                            + "exists. Nothing was deleted",
                    content = @Content(schema = @Schema(implementation = ApiProblemDetail.class))
            )
    })
    public void deleteVault(@PathParam("vaultId") UUID vaultId) {
        vaultService.deleteVault(currentUserId(), vaultId);
    }

    @POST
    @Path("/migrate")
    @Operation(
            summary = "Migrate local data into the account",
            description = "Uploads the full local payload (vaults, folders, files and backlinks) in one transaction, so "
                    + "either all of it is saved or none of it is. Everything is owned by the signed-in user and keeps "
                    + "the id and creation time it had locally, while its last updated time is the time of the "
                    + "migration. Creation times are ISO-8601 strings and are required. The lists are flat and may be "
                    + "in any order, a folder can be listed before its parent. The user must have verified their email "
                    + "address."
    )
    @APIResponses({
            @APIResponse(responseCode = "201", description = "Everything was stored"),
            @APIResponse(
                    responseCode = "400",
                    description = "Invalid fields, records that contradict each other, or some of this data has "
                            + "already been migrated. Nothing was stored",
                    content = @Content(schema = @Schema(implementation = ApiProblemDetail.class))
            ),
            @APIResponse(responseCode = "401", description = "Missing or invalid access token"),
            @APIResponse(
                    responseCode = "403", description = "The email address has not been verified yet",
                    content = @Content(schema = @Schema(implementation = ApiProblemDetail.class))
            ),
            @APIResponse(
                    responseCode = "404", description = "The account no longer exists",
                    content = @Content(schema = @Schema(implementation = ApiProblemDetail.class))
            )
    })
    public Response migrate(@NotNull(message = "Request body is required") @Valid MigrationRequest request) {
        migrationService.migrate(currentUserId(), request);

        return Response.status(Response.Status.CREATED).build();
    }

    private UUID currentUserId() {
        return UUID.fromString(jwt.getSubject());
    }
}
