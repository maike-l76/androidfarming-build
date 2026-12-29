const { contextBridge, ipcRenderer } = require('electron');
contextBridge.exposeInMainWorld('farming', {
  list: () => ipcRenderer.invoke('vault:list'),
  createAccount: data => ipcRenderer.invoke('account:create', data),
  toggleAccount: id => ipcRenderer.invoke('account:toggle', id),
  deleteAccount: id => ipcRenderer.invoke('account:delete', id),
  openAccount: id => ipcRenderer.invoke('account:open', id),
  createPage: data => ipcRenderer.invoke('page:create', data),
  deletePage: id => ipcRenderer.invoke('page:delete', id),
  openPage: id => ipcRenderer.invoke('page:open', id),
  openUrl: url => ipcRenderer.invoke('browser:open-url', url),
  startRun: data => ipcRenderer.invoke('run:start', data),
  stopRun: () => ipcRenderer.invoke('run:stop'),
  exportBackup: passphrase => ipcRenderer.invoke('backup:export', passphrase),
  importBackup: passphrase => ipcRenderer.invoke('backup:import', passphrase),
  systemInfo: () => ipcRenderer.invoke('system:info'),
  windowState: () => ipcRenderer.invoke('windows:state'),
  onState: callback => ipcRenderer.on('state:changed', (_event, value) => callback(value)),
  onError: callback => ipcRenderer.on('app:error', (_event, value) => callback(value))
});
