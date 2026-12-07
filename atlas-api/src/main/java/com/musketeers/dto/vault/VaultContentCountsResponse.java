package com.musketeers.dto.vault;

/**
 * How many notes and canvases a vault holds, shown before the vault is deleted so the user knows what will be lost.
 * Folders are not counted.
 * @param noteCount Number of notes in the vault, at any depth
 * @param canvasCount Number of canvases in the vault, at any depth
 */
public record VaultContentCountsResponse(
        long noteCount,
        long canvasCount
) {
}
