# US-07 Delete a vault: interaction design

Design for US-07 Task 1. It covers the "Delete Vault" entry point, the confirmation dialog, error feedback and the no-vault-selected empty state. Tasks 4 (delete flow) and 5 (no-vault-selected state) build from this document.

- **Prototype:** [prototype.html](prototype.html) is interactive and uses the app's tokens from `globals.css`. Serve the repo root over HTTP (for example `npx serve .`) and open `/.wiki/designs/us-07-delete-vault/prototype.html`. The dashed "Prototype controls" panel simulates failures, slow network and a vault deleted in another tab. It is not part of the design.
- **Static screens:** [screens/](screens/). You can also open each state directly with `prototype.html?state=<name>` (see [Screens](#screens)).

## Acceptance criteria

| AC | Covered by |
|---|---|
| AC1: the dialog states how many notes/canvases will be lost | [Confirmation dialog](#confirmation-dialog), screens 02–05, 08 |
| AC2: confirming permanently deletes the vault and its contents | [Deleting and result](#deleting-and-result), screens 06, 09, 10 |
| AC3: cancelling takes no action | [Dismissing](#dismissing) |
| AC4 (reworded, see below): deleting leaves an empty state | [No-vault-selected state](#no-vault-selected-state), screens 10–11 |

AC5 was folded into AC4. The PR that adds this design updates `.wiki/04-user-stories v3.md` with the new wording.

## Entry point: the vault switcher

Screen 01. The native `<select id="vault-picker">` in `Sidebar.tsx` becomes a switcher menu built on the same Popover API and styles as `ButtonDropdown`.

- **Trigger:** the active vault's name with a chevron. A long name is truncated with an ellipsis. With no vault selected, it reads "Select a vault" in muted text.
- **Menu:** a "VAULTS" heading, then one row per vault, a divider, and "New vault" (the existing create-vault flow from US-05).
- **Vault row:** a check mark on the active vault (`menuitemradio`, `aria-checked`). Selecting a row opens that vault. A trailing trash icon button deletes it: `aria-label="Delete vault <name>"`, tooltip "Delete vault". The icon always shows on the active row and on hover or keyboard focus for the others. It turns `--danger` on hover.
- Any vault can be deleted from here, not only the active one.

## Confirmation dialog

Built on `ModalDialog` with the layout of the migration dialogs: a danger mark, the title, a description, an optional field, an inline alert, and stacked full-width actions.

| State | Screen | Body | Delete button | Cancel |
|---|---|---|---|---|
| Counting | 02 | Skeleton line. Screen readers hear "Counting what's in this vault…" | Disabled | Enabled |
| Ready, non-empty vault | 03, 04 | "This permanently deletes **12 notes** and **3 canvases**, along with their folders and links. This can't be undone." Uses singular/plural forms ("1 note", "1 canvas"). | Disabled until the typed name matches | Enabled |
| Ready, empty vault (0 notes, 0 canvases) | 05 | "This vault has no notes or canvases. Deleting it can't be undone." No type-to-confirm field. | Enabled | Enabled |
| Count failed | 08 | "We couldn't check what's in this vault, so it can't be deleted yet." plus a **Try again** link that re-requests the count | Disabled (AC1 requires the count) | Enabled |
| Deleting | 06 | Unchanged. The field is disabled. | Disabled, spinner + "Deleting…" | Disabled |
| Delete failed | 07 | Unchanged, plus a `FormAlert` above the actions: "We couldn't delete this vault. Nothing was removed. Check your connection and try again." | Re-enabled, so the user can retry | Enabled |

- **Title:** `Delete “<vault name>”?` The name wraps rather than truncates (`overflow-wrap: anywhere`).
- **Type-to-confirm (the optional extra):** shown only when the vault holds at least one note or canvas. Label: "Type **<name>** to confirm". The comparison is exact and case-sensitive, ignoring leading and trailing whitespace. Enter submits once it matches. Task 4 can drop this without changing anything else in the design, in which case Delete is enabled as soon as the count loads.
- **Focus:** on open, focus goes to Cancel. Once the count loads, it moves to the type-to-confirm field if there is one. When the dialog closes, focus returns to the switcher trigger.
- **Delete button:** this needs a new `danger` variant on `Button`: fill `#dc2626`, hover `#b91c1c`, weight 600, white text. Disabled keeps the existing disabled style.
- The count is read once when the dialog opens. It is not refreshed live.

### Dismissing

Cancel, Escape and a backdrop click all close the dialog and change nothing (AC3). While the deletion is in progress, all three are blocked: Cancel is disabled, and `ModalDialog` gets no `onClose` for that phase.

### Deleting and result

- **Success, non-active vault (screen 09):** the dialog closes, the switcher list refreshes and the current vault stays open. Toast: **Vault deleted**, "“<name>” and everything in it was permanently deleted."
- **Success, active vault (screens 10, 11):** the dialog closes, no vault is selected, and the app navigates to the no-vault-selected state. It does not switch to another vault. The same toast appears.
- **Failure:** the dialog stays open with the alert (screen 07). The vault and its contents are untouched.

## No-vault-selected state

This replaces the workspace content whenever no vault is selected. It has two variants, built from the existing `Workspace` empty-state layout and illustration.

| Variant | Screen | Heading | Text | Actions |
|---|---|---|---|---|
| Zero vaults | 11 | You don't have any vaults | Create a vault to start capturing notes and canvases. Use separate vaults to keep different areas of work apart. | **Create vault** (primary, large) |
| Other vaults remain | 10 | No vault open | Open one of your vaults to keep working, or create a new one. | A list of vaults, each showing its note and canvas counts, where selecting a row opens it. Then **Create vault** (outline, large). |

The app shell while no vault is selected:

- the switcher reads "Select a vault" and still opens the menu;
- **New** (note, canvas or folder) and **Export vault** are disabled;
- the search placeholder reads "Open a vault to search" and is disabled;
- the tab bar is hidden.

Disabled unfilled (`default`) buttons should only dim their text (`--disabled-text`), with no grey fill. This is a small `Button` CSS change for Task 5.

Reloading in this state lands on the same state, because the stored last-opened pointer has been cleared.

**US-01 coordination:** this is the same screen as "no vault on first load". Build it once in Task 5 and have the US-01 AC2–AC4 work reuse it.

## Vault deleted elsewhere

Screen 12. This covers multi-device and multi-tab use, and only handles the case gracefully. If loading or saving the open vault returns "vault not found", the app clears the selection, shows the no-vault-selected state and shows an info toast: **Vault not found**, "“<name>” no longer exists. It may have been deleted on another device or tab." Deletions are not synced in real time.

## Accessibility

- The dialog uses native `<dialog>` via `ModalDialog`: it traps focus, is labelled by the title and described by the body.
- The count text is in a polite live region, so it is announced once it loads. Errors use `role="alert"` (`FormAlert`). Toasts use `role="status"`.
- Every icon-only button has an `aria-label` that includes the vault name.
- The spinner and skeleton respect `prefers-reduced-motion`.

## Screens

| # | File | `?state=` |
|---|---|---|
| 01 | [Switcher entry point](screens/01-switcher-entry-point.png) | `switcher` |
| 02 | [Dialog: counting](screens/02-dialog-counting.png) | `counting` |
| 03 | [Dialog: type name to confirm](screens/03-dialog-confirm-type-name.png) | `confirm` |
| 04 | [Dialog: ready to delete](screens/04-dialog-confirm-ready.png) | `confirm-typed` |
| 05 | [Dialog: empty vault](screens/05-dialog-confirm-empty-vault.png) | `confirm-empty` |
| 06 | [Dialog: deleting](screens/06-dialog-deleting.png) | `deleting` |
| 07 | [Dialog: delete failed](screens/07-dialog-delete-failed.png) | `error` |
| 08 | [Dialog: count failed](screens/08-dialog-count-failed.png) | `count-error` |
| 09 | [Deleted a non-active vault](screens/09-deleted-non-active-vault.png) | `deleted-other` |
| 10 | [No vault selected, others remain](screens/10-no-vault-selected-others-remain.png) | `empty-others` |
| 11 | [No vault selected, zero vaults](screens/11-no-vault-selected-zero-vaults.png) | `empty-zero` |
| 12 | [Vault not found (deleted elsewhere)](screens/12-vault-not-found-other-tab.png) | `stale` |

## Approval

The design is approved when the PR that adds it is approved and merged. Record each approver below in that PR.

| Approver | Date | Notes |
|---|---|---|
| | | |
