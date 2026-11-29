// In-page confirmation dialog for restoring a deleted report (FR-27).
document.addEventListener('DOMContentLoaded', () => {
    const dialog = document.getElementById('restoreDialog');
    const open = document.getElementById('openRestoreDialog');
    if (!dialog || !open) return;
    open.addEventListener('click', () => dialog.showModal());
    dialog.querySelector('[data-cancel]').addEventListener('click', () => dialog.close());
    dialog.addEventListener('click', e => { if (e.target === dialog) dialog.close(); });
});
