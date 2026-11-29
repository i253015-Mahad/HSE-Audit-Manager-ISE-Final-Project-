// In-page confirmation dialog for closing a report (replaces the browser confirm()).
document.addEventListener('DOMContentLoaded', () => {
    const dialog = document.getElementById('closeDialog');
    const open = document.getElementById('openCloseDialog');
    if (!dialog || !open) return;
    open.addEventListener('click', () => dialog.showModal());
    dialog.querySelector('[data-cancel]').addEventListener('click', () => dialog.close());
    dialog.addEventListener('click', e => { if (e.target === dialog) dialog.close(); });
});
