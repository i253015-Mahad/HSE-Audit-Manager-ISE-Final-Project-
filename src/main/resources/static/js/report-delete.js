// In-page confirmation dialog for deleting a report (replaces the browser confirm()).
document.addEventListener('DOMContentLoaded', () => {
    const dialog = document.getElementById('deleteDialog');
    const open = document.getElementById('openDeleteDialog');
    if (!dialog || !open) return;
    open.addEventListener('click', () => dialog.showModal());
    dialog.querySelector('[data-cancel]').addEventListener('click', () => dialog.close());
    dialog.addEventListener('click', e => { if (e.target === dialog) dialog.close(); });
});
