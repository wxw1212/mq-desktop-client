import { contextBridge, ipcRenderer } from 'electron';

contextBridge.exposeInMainWorld('mqDesktop', {
  getBackendConfig: (): Promise<{ baseUrl: string; authToken: string }> =>
    ipcRenderer.invoke('get-backend-config'),
  saveJsonFile: (defaultName: string, content: string): Promise<boolean> =>
    ipcRenderer.invoke('save-json-file', defaultName, content),
  openJsonFile: (): Promise<string | null> =>
    ipcRenderer.invoke('open-json-file')
});
