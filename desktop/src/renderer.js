const $ = selector => document.querySelector(selector);
let state = { accounts: [], pages: [], openWindows: 0, queued: 0, running: false, capacity: 1 };
let toastTimer;
function toast(message) {
  const el = $('#toast'); el.textContent = message; el.classList.add('show');
  clearTimeout(toastTimer); toastTimer = setTimeout(() => el.classList.remove('show'), 3000);
}
function escapeHtml(value) {
  return String(value ?? '').replace(/[&<>"']/g, ch => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[ch]));
}
async function refresh() {
  const data = await window.farming.list();
  state.accounts = data.accounts; state.pages = data.pages;
  renderAccounts(); renderPages(); renderState(await window.farming.windowState());
}
function renderAccounts() {
  const host = $('#accounts-list');
  if (!state.accounts.length) { host.innerHTML = '<div class="empty">No accounts yet. Add an account to create its private browser session.</div>'; return; }
  host.innerHTML = state.accounts.map(a => {
    const count = state.pages.filter(p => p.accountId === a.id).length;
    return '<article class="list-card"><div class="identity"><strong>' + escapeHtml(a.name) + '</strong><p>' + escapeHtml(a.email || 'No email added') + ' · ' + count + ' saved page(s) · ' + (a.disabled ? 'Disabled' : 'Active') + '</p></div><div class="list-actions"><button class="mini" data-action="open-account" data-id="' + a.id + '">Open login</button><button class="mini" data-action="toggle-account" data-id="' + a.id + '">' + (a.disabled ? 'Enable' : 'Disable') + '</button><button class="mini danger" data-action="delete-account" data-id="' + a.id + '">Delete</button></div></article>';
  }).join('');
}
function renderPages() {
  const host = $('#pages-list');
  if (!state.pages.length) { host.innerHTML = '<div class="empty">No saved pages. Add a page and assign it to an account.</div>'; return; }
  host.innerHTML = state.pages.map(p => {
    const account = state.accounts.find(a => a.id === p.accountId);
    return '<article class="list-card"><div class="identity"><strong>' + escapeHtml(p.title) + '</strong><p>' + escapeHtml(account?.name || 'Missing account') + ' · ' + escapeHtml(p.url) + '</p></div><div class="list-actions"><button class="mini" data-action="open-page" data-id="' + p.id + '">Open</button><button class="mini danger" data-action="delete-page" data-id="' + p.id + '">Delete</button></div></article>';
  }).join('');
}
function renderState(info) {
  state.openWindows = info.openWindows || 0; state.queued = info.queued || 0; state.running = !!info.running; state.capacity = info.capacity || state.capacity || 1;
  const capacityLabel = $('#capacity-label'); if (capacityLabel) capacityLabel.textContent = 'Safe PC limit: ' + state.capacity;
  const countInput = $('#run-count'); if (countInput) countInput.max = String(state.capacity);
  $('#open-count').textContent = state.openWindows; $('#queue-count').textContent = state.queued;
  $('#windows-open-alt').textContent = state.openWindows; $('#windows-queued-alt').textContent = state.queued;
  $('#run-status').textContent = state.running ? 'Running · queue active' : 'Idle';
  $('#run-dot').parentElement.classList.toggle('running', state.running);
}
function showView(name) {
  document.querySelectorAll('.view').forEach(el => el.classList.toggle('active', el.id === 'view-' + name));
  document.querySelectorAll('.nav[data-view]').forEach(el => el.classList.toggle('active', el.dataset.view === name));
  const labels = { order:'Order Page', accounts:'Accounts', pages:'Saved Pages', windows:'Browser Windows', settings:'Backup & Settings' };
  $('#page-title').textContent = labels[name] || 'Android Farming';
}
document.querySelectorAll('.nav[data-view]').forEach(button => button.addEventListener('click', () => showView(button.dataset.view)));
$('#add-account').addEventListener('click', async () => {
  const name = prompt('Account display name:'); if (name === null) return;
  const email = prompt('Email (optional):') || '';
  try { await window.farming.createAccount({ name, email }); await refresh(); toast('Account created. Open login to sign in in its private session.'); }
  catch (error) { toast(error.message); }
});
$('#add-page').addEventListener('click', async () => {
  if (!state.accounts.length) return toast('Add an account first.');
  const active = state.accounts.filter(a => !a.disabled);
  if (!active.length) return toast('Enable an account first.');
  const title = prompt('Page name:'); if (title === null) return;
  const url = prompt('Page URL (https://...):'); if (url === null) return;
  const accountName = active.length === 1 ? active[0].name : prompt('Account name to assign this page to:\n' + active.map(a => a.name).join('\n'));
  const account = active.find(a => a.name.toLowerCase() === String(accountName || '').toLowerCase());
  if (!account) return toast('Account not found. Page was not saved.');
  try { await window.farming.createPage({ title, url, accountId: account.id }); await refresh(); toast('Page saved.'); }
  catch (error) { toast(error.message); }
});
document.addEventListener('click', async event => {
  const button = event.target.closest('[data-action]'); if (!button) return;
  const action = button.dataset.action, id = button.dataset.id;
  try {
    if (action === 'open-account') await window.farming.openAccount(id);
    if (action === 'open-page') await window.farming.openPage(id);
    if (action === 'toggle-account') { await window.farming.toggleAccount(id); await refresh(); }
    if (action === 'delete-page') { await window.farming.deletePage(id); await refresh(); }
    if (action === 'delete-account') { const done = await window.farming.deleteAccount(id); if (done) { await refresh(); toast('Account and its local session removed.'); } }
  } catch (error) { toast(error.message); }
});
$('#run-start').addEventListener('click', async () => {
  const urls = $('#run-links').value.split(/\r?\n/).map(x => x.trim()).filter(Boolean);
  try { const result = await window.farming.startRun({ urls, concurrency: $('#run-auto').checked ? 'auto' : Number($('#run-count').value), delayMs: Number($('#run-delay').value) }); toast('Run started: ' + result.concurrency + ' windows active at a time; ' + result.queued + ' links queued.'); renderState(await window.farming.windowState()); }
  catch (error) { toast(error.message); }
});
$('#run-stop').addEventListener('click', async () => { await window.farming.stopRun(); renderState(await window.farming.windowState()); toast('Queue stopped. Existing windows remain open.'); });
$('#run-auto').addEventListener('change', () => { $('#run-count').disabled = $('#run-auto').checked; });
$('#arrange-windows').addEventListener('click', async () => { await window.farming.arrangeWindows(); toast('Windows arranged to fit the display.'); });
$('#quick-open').addEventListener('click', async () => {
  try { await window.farming.openUrl($('#quick-url').value); $('#quick-url').value = ''; }
  catch (error) { toast(error.message); }
});
$('#backup-export').addEventListener('click', async () => {
  try { const pass = $('#backup-password').value; const ok = await window.farming.exportBackup(pass); if (ok) toast('Encrypted backup exported.'); }
  catch (error) { toast(error.message); }
});
$('#backup-import').addEventListener('click', async () => {
  try { const pass = $('#backup-password').value; const ok = await window.farming.importBackup(pass); if (ok) { await refresh(); toast('Backup imported.'); } }
  catch (error) { toast('Backup import failed. Check the password and file.'); }
});

$('#drive-connect').addEventListener('click', async () => {
  try {
    let info = await window.farming.driveStatus();
    if (!info.configured) {
      const clientId = prompt('প্রথমবারের জন্য Google Cloud Console থেকে তৈরি করা OAuth Desktop App Client ID দিন:');
      if (clientId === null) return;
      info = await window.farming.configureDrive(clientId);
    }
    if (!info.connected) {
      toast('Chrome-এ Google sign-in খুলছে…');
      renderDriveStatus(await window.farming.connectDrive());
      toast('Google Drive সংযোগ যাচাই হয়েছে।');
    }
    const pass = prompt('আপনার ব্যাকআপ পাসওয়ার্ড দিন (কমপক্ষে ৮ অক্ষর)। এই পাসওয়ার্ড দিয়ে ডেটা এনক্রিপ্ট হবে:');
    if (pass === null) return;
    if (pass.length < 8) throw new Error('ব্যাকআপ পাসওয়ার্ড কমপক্ষে ৮ অক্ষরের হতে হবে।');
    await window.farming.uploadDriveBackup(pass);
    toast('Google Drive connected. Encrypted backup uploaded successfully.');
    renderDriveStatus(await window.farming.driveStatus());
  } catch (e) { toast(e.message || 'Google Drive connection failed.'); }
});
$('#drive-disconnect').addEventListener('click', async () => { try { renderDriveStatus(await window.farming.disconnectDrive()); toast('Google Drive disconnected.'); } catch (e) { toast(e.message); } });
$('#drive-upload').addEventListener('click', async () => { try { await window.farming.uploadDriveBackup($('#backup-password').value); toast('Encrypted backup uploaded to Google Drive.'); } catch (e) { toast(e.message); } });
$('#drive-restore').addEventListener('click', async () => { try { await window.farming.restoreDriveBackup($('#backup-password').value); await refresh(); toast('Google Drive backup restored.'); } catch (e) { toast('Restore failed: ' + e.message); } });
function renderDriveStatus(info) { $('#drive-status').textContent = info.connected ? 'Connected to Google Drive' : (info.configured ? 'Ready to connect' : 'Not connected — ready for direct setup'); $('#drive-connect').disabled = !!info.connected; $('#drive-disconnect').disabled = !info.connected; $('#drive-upload').disabled = !info.connected; $('#drive-restore').disabled = !info.connected; }
window.farming.driveStatus().then(renderDriveStatus).catch(e => toast(e.message));

window.farming.onState(renderState);
window.farming.onError(toast);
window.farming.systemInfo().then(info => {
  $('#system-meta').textContent = 'Windows · ' + info.arch + ' · ' + info.totalMemoryGb + ' GB RAM';
  $('#about-meta').textContent = 'Version ' + info.version + ' · ' + info.platform + ' · ' + info.arch;
});
refresh().catch(error => toast(error.message));
