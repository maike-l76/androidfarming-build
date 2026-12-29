const { app, BrowserWindow, ipcMain, dialog, session, safeStorage, screen } = require('electron');
const path = require('node:path');
const fs = require('node:fs');
const os = require('node:os');
const crypto = require('node:crypto');
const googleDrive = require('./google-drive');

const APP_ID = 'app.androidfarming.desktop';
const MAX_WINDOWS = 64; // hard safety ceiling; actual selectable capacity is derived from installed RAM
let mainWindow;
let vault = { accounts: [], pages: [] };
let vaultWritable = true;
let run = { active: false, queue: [], concurrency: 1, delayMs: 1000, opening: false };
const browserWindows = new Map();

function dataFile() { return path.join(app.getPath('userData'), 'vault.enc'); }
function saveVault() {
  if (!vaultWritable) throw new Error('Saved data could not be opened safely. Writes are disabled to protect the existing vault.');
  if (!safeStorage.isEncryptionAvailable()) throw new Error('Windows secure storage is unavailable. Your data was not saved.');
  fs.mkdirSync(app.getPath('userData'), { recursive: true });
  fs.writeFileSync(dataFile(), safeStorage.encryptString(JSON.stringify(vault)), { mode: 0o600 });
}
function loadVault() {
  if (!fs.existsSync(dataFile())) return;
  if (!safeStorage.isEncryptionAvailable()) throw new Error('Windows secure storage is unavailable. The saved vault was not opened.');
  const parsed = JSON.parse(safeStorage.decryptString(fs.readFileSync(dataFile())));
  vault = { accounts: Array.isArray(parsed.accounts) ? parsed.accounts : [], pages: Array.isArray(parsed.pages) ? parsed.pages : [] };
  vaultWritable = true;
}
function safeUrl(value) {
  let url;
  try { url = new URL(String(value || '').trim()); } catch { throw new Error('Enter a valid http:// or https:// address.'); }
  if (!['http:', 'https:'].includes(url.protocol)) throw new Error('Only HTTP and HTTPS pages are allowed.');
  return url.href;
}
function accountById(id) {
  const item = vault.accounts.find(x => x.id === id);
  if (!item) throw new Error('Account not found.');
  return item;
}
function partitionFor(id) { return 'persist:af-' + String(id).replace(/[^a-zA-Z0-9_-]/g, '').slice(0, 48); }
function safeWindowCapacity() {
  // Chromium windows are memory-heavy. Capacity is bounded by both RAM and usable
  // display area so every active window can retain a readable tile.
  const ramGb = os.totalmem() / (1024 ** 3);
  const display = screen.getPrimaryDisplay().workArea;
  const screenSlots = Math.max(1, Math.floor(display.width / 260) * Math.floor(display.height / 180));
  const memorySlots = Math.max(1, Math.floor(ramGb / 0.5));
  return Math.max(1, Math.min(MAX_WINDOWS, memorySlots, screenSlots));
}
function arrangeBrowserWindows() {
  const windows = [...browserWindows.values()].filter(w => !w.isDestroyed() && !w.isMinimized());
  if (!windows.length) return;
  const display = screen.getDisplayMatching(mainWindow && !mainWindow.isDestroyed() ? mainWindow.getBounds() : windows[0].getBounds());
  const area = display.workArea;
  const n = windows.length;
  const aspect = area.width / Math.max(1, area.height);
  const cols = Math.max(1, Math.ceil(Math.sqrt(n * aspect)));
  const rows = Math.max(1, Math.ceil(n / cols));
  const tileW = Math.max(260, Math.floor(area.width / cols));
  const tileH = Math.max(180, Math.floor(area.height / rows));
  windows.forEach((win, index) => {
    const col = index % cols, row = Math.floor(index / cols);
    const x = area.x + col * tileW, y = area.y + row * tileH;
    try { win.setBounds({ x, y, width: Math.min(tileW, area.width - col * tileW), height: Math.min(tileH, area.height - row * tileH) }); } catch {}
  });
}
function publishState() {
  if (!mainWindow || mainWindow.isDestroyed()) return;
  mainWindow.webContents.send('state:changed', {
    openWindows: [...browserWindows.values()].filter(w => !w.isDestroyed()).length,
    running: run.active, queued: run.queue.length
  });
}
function createBrowserWindow({ url, accountId = null, title = 'Android Farming Browser' }) {
  const browserSession = accountId ? session.fromPartition(partitionFor(accountId)) : session.defaultSession;
  const win = new BrowserWindow({
    width: 980, height: 720, minWidth: 260, minHeight: 180, show: true,
    title, backgroundColor: '#111111', autoHideMenuBar: true,
    webPreferences: { session: browserSession, contextIsolation: true, nodeIntegration: false, sandbox: true, spellcheck: false }
  });
  const id = crypto.randomUUID();
  win.__afAccountId = accountId;
  browserWindows.set(id, win);
  win.on('closed', () => { browserWindows.delete(id); arrangeBrowserWindows(); publishState(); fillQueue(); });\n  win.on('restore', () => setImmediate(arrangeBrowserWindows));
  win.webContents.setWindowOpenHandler(({ url: target }) => {
    try { const parsed = new URL(target); if (['http:', 'https:'].includes(parsed.protocol)) setImmediate(() => createBrowserWindow({ url: parsed.href, accountId, title: 'Android Farming Browser' })); } catch {}
    return { action: 'deny' };
  });
  win.webContents.on('will-navigate', (event, target) => {
    try { if (!['http:', 'https:'].includes(new URL(target).protocol)) event.preventDefault(); } catch { event.preventDefault(); }
  });
  win.loadURL(safeUrl(url)).catch(() => {});
  publishState();
  return id;
}
function openAccount(id) {
  const account = accountById(id);
  if (account.disabled) throw new Error('This account is disabled.');
  return createBrowserWindow({ url: 'https://www.facebook.com/', accountId: id, title: account.name || 'Account' });
}
function openPage(id) {
  const page = vault.pages.find(x => x.id === id);
  if (!page) throw new Error('Saved page not found.');
  const account = accountById(page.accountId);
  if (account.disabled) throw new Error('The parent account is disabled.');
  return createBrowserWindow({ url: safeUrl(page.url), accountId: account.id, title: page.title || account.name });
}
function fillQueue() {
  if (!run.active || run.opening) return;
  const openCount = [...browserWindows.values()].filter(w => !w.isDestroyed()).length;
  if (!run.queue.length) { if (openCount === 0) run.active = false; publishState(); return; }
  if (openCount >= run.concurrency) { publishState(); return; }
  run.opening = true;
  const item = run.queue.shift();
  try { createBrowserWindow({ url: item.url, accountId: item.accountId || null, title: item.title || 'Run Window' }); }
  catch (error) { if (mainWindow && !mainWindow.isDestroyed()) mainWindow.webContents.send('app:error', error.message); }
  finally {
    run.opening = false; publishState();
    const count = [...browserWindows.values()].filter(w => !w.isDestroyed()).length;
    if (run.active && run.queue.length && count < run.concurrency) setTimeout(fillQueue, run.delayMs);
    if (run.active && !run.queue.length && count === 0) run.active = false;
  }
}
function startRun(input) {
  if (run.active) throw new Error('A run is already active. Stop it before starting another.');
  if (!Array.isArray(input?.urls) || !input.urls.length) throw new Error('Add at least one valid link.');
  const urls = input.urls.map(value => ({ url: safeUrl(value) }));
  const capacity = safeWindowCapacity();\n  const requested = input.concurrency === 'auto' ? capacity : Number(input.concurrency);\n  const concurrency = Math.max(1, Math.min(capacity, Number.isFinite(requested) ? Math.floor(requested) : 1));
  const delayMs = Math.max(250, Math.min(30000, Number(input.delayMs) || 1000));
  run = { active: true, queue: urls, concurrency, delayMs, opening: false };
  fillQueue();
  return { queued: urls.length, concurrency, capacity };
}
function stopRun() { run.active = false; run.queue = []; run.opening = false; publishState(); return { stopped: true, openWindows: browserWindows.size }; }
function backupEncrypt(data, passphrase) {
  if (!passphrase || String(passphrase).length < 8) throw new Error('Backup password must be at least 8 characters.');
  const salt = crypto.randomBytes(16), iv = crypto.randomBytes(12);
  const key = crypto.scryptSync(String(passphrase), salt, 32);
  const cipher = crypto.createCipheriv('aes-256-gcm', key, iv);
  const ciphertext = Buffer.concat([cipher.update(JSON.stringify(data), 'utf8'), cipher.final()]);
  return JSON.stringify({ format: 'android-farming-desktop-backup', version: 1, salt: salt.toString('base64'), iv: iv.toString('base64'), tag: cipher.getAuthTag().toString('base64'), data: ciphertext.toString('base64') }, null, 2);
}
function backupDecrypt(text, passphrase) {
  const box = JSON.parse(text);
  if (box.format !== 'android-farming-desktop-backup' || box.version !== 1) throw new Error('Unsupported backup file.');
  const key = crypto.scryptSync(String(passphrase), Buffer.from(box.salt, 'base64'), 32);
  const decipher = crypto.createDecipheriv('aes-256-gcm', key, Buffer.from(box.iv, 'base64'));
  decipher.setAuthTag(Buffer.from(box.tag, 'base64'));
  const plain = Buffer.concat([decipher.update(Buffer.from(box.data, 'base64')), decipher.final()]);
  const parsed = JSON.parse(plain.toString('utf8'));
  if (!Array.isArray(parsed.accounts) || !Array.isArray(parsed.pages)) throw new Error('Backup data is invalid.');
  return parsed;
}
function registerIpc() {
  ipcMain.handle('vault:list', () => ({ accounts: vault.accounts, pages: vault.pages }));
  ipcMain.handle('account:create', (_e, input) => {
    const name = String(input?.name || '').trim();
    if (!name) throw new Error('Enter an account name.');
    const account = { id: crypto.randomUUID(), name: name.slice(0, 80), email: String(input.email || '').trim().slice(0, 160), platform: 'Facebook', disabled: false, createdAt: Date.now() };
    vault.accounts.push(account); saveVault(); return account;
  });
  ipcMain.handle('account:toggle', (_e, id) => { const a = accountById(id); a.disabled = !a.disabled; saveVault(); return a; });
  ipcMain.handle('account:delete', async (_e, id) => {
    accountById(id);
    const choice = await dialog.showMessageBox(mainWindow, { type: 'warning', buttons: ['Cancel', 'Delete account and local browser session'], defaultId: 0, cancelId: 0, message: 'Delete this account?', detail: 'Saved pages and this account’s local browser cookies will also be deleted.' });
    if (choice.response !== 1) return false;
    for (const win of browserWindows.values()) { if (!win.isDestroyed() && win.__afAccountId === id) win.close(); }
    vault.accounts = vault.accounts.filter(x => x.id !== id);
    vault.pages = vault.pages.filter(x => x.accountId !== id);
    saveVault(); await session.fromPartition(partitionFor(id)).clearStorageData(); return true;
  });
  ipcMain.handle('account:open', (_e, id) => openAccount(id));
  ipcMain.handle('page:create', (_e, input) => {
    const account = accountById(input.accountId);
    if (account.disabled) throw new Error('Enable the account before saving a page.');
    const page = { id: crypto.randomUUID(), accountId: account.id, title: String(input.title || 'Saved page').trim().slice(0, 120), url: safeUrl(input.url), createdAt: Date.now() };
    vault.pages.push(page); saveVault(); return page;
  });
  ipcMain.handle('page:delete', (_e, id) => { vault.pages = vault.pages.filter(x => x.id !== id); saveVault(); return true; });
  ipcMain.handle('page:open', (_e, id) => openPage(id));
  ipcMain.handle('browser:open-url', (_e, value) => createBrowserWindow({ url: safeUrl(value) }));
  ipcMain.handle('run:start', (_e, input) => startRun(input));
  ipcMain.handle('run:stop', () => stopRun());
  ipcMain.handle('backup:export', async (_e, passphrase) => {
    const result = await dialog.showSaveDialog(mainWindow, { title: 'Export encrypted backup', defaultPath: 'Android-Farming-Desktop-Backup.afbackup', filters: [{ name: 'Android Farming Backup', extensions: ['afbackup'] }] });
    if (result.canceled || !result.filePath) return false;
    fs.writeFileSync(result.filePath, backupEncrypt(vault, passphrase), { mode: 0o600 }); return true;
  });
  ipcMain.handle('backup:import', async (_e, passphrase) => {
    const result = await dialog.showOpenDialog(mainWindow, { title: 'Import encrypted backup', properties: ['openFile'], filters: [{ name: 'Android Farming Backup', extensions: ['afbackup', 'json'] }] });
    if (result.canceled || !result.filePaths?.[0]) return false;
    vault = backupDecrypt(fs.readFileSync(result.filePaths[0], 'utf8'), passphrase); saveVault(); return true;
  });
  ipcMain.handle('drive:status', () => googleDrive.status());
  ipcMain.handle('drive:configure', (_e, id) => googleDrive.configure(id));
  ipcMain.handle('drive:connect', async () => { const result = await googleDrive.connect(); if (mainWindow && !mainWindow.isDestroyed()) { if (mainWindow.isMinimized()) mainWindow.restore(); mainWindow.show(); mainWindow.focus(); } return result; });
  ipcMain.handle('drive:disconnect', () => googleDrive.disconnect());
  ipcMain.handle('drive:upload', async (_e, passphrase) => { const encrypted = backupEncrypt(vault, passphrase); return googleDrive.upload(encrypted); });
  ipcMain.handle('drive:restore', async (_e, passphrase) => { vault = backupDecrypt(await googleDrive.downloadLatest(), passphrase); saveVault(); return { restored: true }; });
  ipcMain.handle('system:info', () => ({ platform: process.platform, arch: process.arch, totalMemoryGb: Math.round(os.totalmem() / 1073741824), version: app.getVersion() }));
  ipcMain.handle('windows:state', () => ({ openWindows: [...browserWindows.values()].filter(w => !w.isDestroyed()).length, running: run.active, queued: run.queue.length, capacity: safeWindowCapacity() }));\n  ipcMain.handle('windows:arrange', () => { arrangeBrowserWindows(); return { arranged: true }; });
}
function createMainWindow() {
  mainWindow = new BrowserWindow({
    width: 1280, height: 820, minWidth: 960, minHeight: 640, title: 'Android Farming',
    backgroundColor: '#111111', autoHideMenuBar: true,
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, nodeIntegration: false, sandbox: true }
  });
  mainWindow.loadFile(path.join(__dirname, 'index.html'));
}
app.whenReady().then(() => {
  app.setAppUserModelId(APP_ID);
  googleDrive.load();
  try { loadVault(); } catch (error) { vaultWritable = false; dialog.showErrorBox('Android Farming secure storage', error.message + '\\n\\nThe existing data will not be overwritten.'); }
  registerIpc(); createMainWindow();
  app.on('activate', () => { if (BrowserWindow.getAllWindows().length === 0) createMainWindow(); });
});
app.on('window-all-closed', () => { if (process.platform !== 'darwin') app.quit(); });
