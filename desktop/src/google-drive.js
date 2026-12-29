const { shell, safeStorage, app } = require('electron');
const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');

let clientId = '';
let token = null;
let server = null;
const configPath = () => path.join(app.getPath('userData'), 'google-drive-client.json');
const tokenPath = () => path.join(app.getPath('userData'), 'google-drive-token.enc');

function load() {
  try { clientId = JSON.parse(fs.readFileSync(configPath(), 'utf8')).clientId || ''; } catch { clientId = ''; }
  try { if (fs.existsSync(tokenPath()) && safeStorage.isEncryptionAvailable()) token = JSON.parse(safeStorage.decryptString(fs.readFileSync(tokenPath()))); } catch { token = null; }
}
function status() { return { configured: Boolean(clientId), connected: Boolean(token && (token.refresh_token || token.access_token)) }; }
function configure(value) {
  const id = String(value || '').trim();
  if (!/^[0-9]+-[A-Za-z0-9_-]+\.apps\.googleusercontent\.com$/.test(id)) throw new Error('Enter a valid Google OAuth Desktop App Client ID.');
  clientId = id;
  fs.mkdirSync(app.getPath('userData'), { recursive: true });
  fs.writeFileSync(configPath(), JSON.stringify({ clientId }), { mode: 0o600 });
  return status();
}
function persistToken() {
  if (!safeStorage.isEncryptionAvailable()) throw new Error('Windows secure storage is unavailable; Google token was not saved.');
  fs.writeFileSync(tokenPath(), safeStorage.encryptString(JSON.stringify(token)), { mode: 0o600 });
}
function connect() {
  if (!clientId) throw new Error('Enter and save your Google OAuth Desktop App Client ID first.');
  if (server) throw new Error('Google authorization is already open.');
  const verifier = crypto.randomBytes(48).toString('base64url');
  const challenge = crypto.createHash('sha256').update(verifier).digest('base64url');
  return new Promise((resolve, reject) => {
    const callback = http.createServer(async (req, res) => {
      const u = new URL(req.url, 'http://127.0.0.1');
      if (u.pathname !== '/oauth2callback') { res.writeHead(404).end(); return; }
      res.writeHead(200, { 'content-type': 'text/html; charset=utf-8' }).end('<h2>Google Drive authorization received.</h2><p>Return to Android Farming.</p>');
      const callbackPort = callback.address().port;
      callback.close(); server = null;
      const code = u.searchParams.get('code');
      if (!code || u.searchParams.has('error')) { reject(new Error('Google authorization was cancelled or denied.')); return; }
      try {
        const redirect = 'http://127.0.0.1:' + callbackPort + '/oauth2callback';
        const body = new URLSearchParams({ client_id: clientId, code, code_verifier: verifier, grant_type: 'authorization_code', redirect_uri: redirect });
        const response = await fetch('https://oauth2.googleapis.com/token', { method: 'POST', headers: { 'content-type': 'application/x-www-form-urlencoded' }, body });
        const data = await response.json();
        if (!response.ok) throw new Error(data.error_description || data.error || 'Google authorization failed.');
        token = { ...data, expires_at: Date.now() + Number(data.expires_in || 3600) * 1000 };
        persistToken(); resolve(status());
      } catch (error) { reject(error); }
    });
    server = callback;
    callback.on('error', error => { server = null; reject(error); });
    callback.listen(0, '127.0.0.1', async () => {
      const redirect = 'http://127.0.0.1:' + callback.address().port + '/oauth2callback';
      const params = new URLSearchParams({ client_id: clientId, redirect_uri: redirect, response_type: 'code', scope: 'https://www.googleapis.com/auth/drive.file', access_type: 'offline', prompt: 'consent', code_challenge: challenge, code_challenge_method: 'S256' });
      try { await shell.openExternal('https://accounts.google.com/o/oauth2/v2/auth?' + params.toString()); }
      catch (error) { callback.close(); server = null; reject(error); }
    });
  });
}
async function accessToken() {
  if (!token) throw new Error('Connect Google Drive first.');
  if (token.access_token && token.expires_at > Date.now() + 60000) return token.access_token;
  if (!token.refresh_token) throw new Error('Google session expired. Connect again.');
  const body = new URLSearchParams({ client_id: clientId, grant_type: 'refresh_token', refresh_token: token.refresh_token });
  const response = await fetch('https://oauth2.googleapis.com/token', { method: 'POST', headers: { 'content-type': 'application/x-www-form-urlencoded' }, body });
  const data = await response.json();
  if (!response.ok) throw new Error(data.error_description || data.error || 'Google token refresh failed.');
  token = { ...token, ...data, refresh_token: data.refresh_token || token.refresh_token, expires_at: Date.now() + Number(data.expires_in || 3600) * 1000 };
  persistToken(); return token.access_token;
}
async function upload(encryptedBackup) {
  const bearer = await accessToken();
  const boundary = '----AndroidFarming' + crypto.randomBytes(12).toString('hex');
  const metadata = JSON.stringify({ name: 'Android-Farming-Desktop-Backup.afbackup', mimeType: 'application/octet-stream' });
  const body = Buffer.concat([Buffer.from('--' + boundary + '\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n' + metadata + '\r\n--' + boundary + '\r\nContent-Type: application/octet-stream\r\n\r\n'), Buffer.from(encryptedBackup), Buffer.from('\r\n--' + boundary + '--')]);
  const response = await fetch('https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name', { method: 'POST', headers: { authorization: 'Bearer ' + bearer, 'content-type': 'multipart/related; boundary=' + boundary }, body });
  const data = await response.json(); if (!response.ok) throw new Error(data.error?.message || 'Google Drive upload failed.'); return data;
}
async function downloadLatest() {
  const bearer = await accessToken();
  const q = encodeURIComponent("name='Android-Farming-Desktop-Backup.afbackup' and trashed=false");
  const response = await fetch('https://www.googleapis.com/drive/v3/files?q=' + q + '&orderBy=modifiedTime desc&pageSize=1&fields=files(id,name)', { headers: { authorization: 'Bearer ' + bearer } });
  const list = await response.json(); if (!response.ok) throw new Error(list.error?.message || 'Could not list Drive backups.');
  if (!list.files || !list.files.length) throw new Error('No Android Farming backup found in Google Drive.');
  const file = await fetch('https://www.googleapis.com/drive/v3/files/' + encodeURIComponent(list.files[0].id) + '?alt=media', { headers: { authorization: 'Bearer ' + bearer } });
  if (!file.ok) throw new Error('Could not download the Drive backup.');
  return await file.text();
}
function disconnect() { token = null; try { fs.unlinkSync(tokenPath()); } catch {} return status(); }
module.exports = { load, status, configure, connect, upload, downloadLatest, disconnect };
