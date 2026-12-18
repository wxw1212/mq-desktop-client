import { app, BrowserWindow, dialog, ipcMain } from 'electron';
import { spawn, ChildProcess } from 'node:child_process';
import crypto from 'node:crypto';
import fs from 'node:fs';
import net from 'node:net';
import path from 'node:path';

let mainWindow: BrowserWindow | null = null;
let backendProcess: ChildProcess | null = null;
let backendUrl = 'http://127.0.0.1:18080';
let authToken = '';

const isDev = process.env.ELECTRON_DEV === '1' || !app.isPackaged;

function findFreePort(): Promise<number> {
  return new Promise((resolve, reject) => {
    const server = net.createServer();
    server.listen(0, '127.0.0.1', () => {
      const addr = server.address();
      if (addr && typeof addr === 'object') {
        const port = addr.port;
        server.close(() => resolve(port));
      } else {
        server.close(() => reject(new Error('Failed to allocate free port')));
      }
    });
    server.on('error', reject);
  });
}

async function waitForBackend(url: string, timeoutMs = 30000): Promise<void> {
  const start = Date.now();
  while (Date.now() - start < timeoutMs) {
    try {
      const res = await fetch(`${url}/api/health`);
      if (res.ok) return;
    } catch {
      // retry
    }
    await new Promise((r) => setTimeout(r, 400));
  }
  throw new Error('本地 Java 后端引擎启动超时');
}

function findBackendJar(): string | null {
  const candidates = [
    path.join(process.resourcesPath, 'backend'),
    path.resolve(__dirname, '../../backend/target')
  ];
  for (const dir of candidates) {
    if (fs.existsSync(dir)) {
      const jar = fs.readdirSync(dir).find((f) => f.startsWith('mq-desktop-backend-') && f.endsWith('.jar'));
      if (jar) return path.join(dir, jar);
    }
  }
  return null;
}

function findJavaExecutable(): string {
  const javaBin = process.platform === 'win32' ? 'java.exe' : 'java';
  const candidates = [
    path.join(process.resourcesPath, 'jre', 'bin', javaBin),
    path.resolve(__dirname, '../runtime/jre/bin', javaBin),
    process.env.JAVA_HOME ? path.join(process.env.JAVA_HOME, 'bin', javaBin) : ''
  ].filter(Boolean);

  for (const candidate of candidates) {
    if (fs.existsSync(candidate)) {
      return candidate;
    }
  }
  return javaBin;
}

async function startBackendIfNeeded() {
  if (isDev && process.env.ELECTRON_SPAWN_BACKEND !== '1') {
    backendUrl = process.env.MQ_BACKEND_URL || 'http://127.0.0.1:18080';
    authToken = process.env.MQ_CLIENT_AUTH_TOKEN || '';
    return;
  }
  const jarPath = findBackendJar();
  if (!jarPath) {
    throw new Error('未找到 backend jar 包，请先运行 mvn package');
  }
  const port = await findFreePort();
  authToken = crypto.randomBytes(24).toString('hex');
  backendUrl = `http://127.0.0.1:${port}`;
  const javaExe = findJavaExecutable();

  let stderrBuffer = '';
  backendProcess = spawn(javaExe, ['-Xmx512m', '-jar', jarPath], {
    env: {
      ...process.env,
      MQ_CLIENT_PORT: String(port),
      MQ_CLIENT_AUTH_TOKEN: authToken
    },
    stdio: 'pipe'
  });

  backendProcess.stderr?.on('data', (chunk) => {
    const text = chunk.toString();
    stderrBuffer = (stderrBuffer + text).slice(-2000);
    console.error('[Backend]', text);
  });

  try {
    await waitForBackend(backendUrl);
  } catch (err: any) {
    throw new Error(`${err?.message || err}\nJava: ${javaExe}\n${stderrBuffer}`.trim());
  }
}

function findWindowIcon(): string | undefined {
  const candidates = [
    path.join(process.resourcesPath, 'build', 'icon.png'),
    path.resolve(__dirname, '../build/icon.png')
  ];
  return candidates.find((p) => fs.existsSync(p));
}

function createWindow() {
  mainWindow = new BrowserWindow({
    width: 1440,
    height: 920,
    minWidth: 1120,
    minHeight: 720,
    backgroundColor: '#f8fafc',
    icon: findWindowIcon(),
    title: 'MQ Desktop Client',
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false
    }
  });

  if (isDev) {
    mainWindow.loadURL('http://127.0.0.1:5173');
  } else {
    mainWindow.loadFile(path.join(__dirname, '../dist/index.html'));
  }

  mainWindow.on('closed', () => {
    mainWindow = null;
  });
}

ipcMain.handle('get-backend-config', () => ({
  baseUrl: backendUrl,
  authToken
}));

ipcMain.handle('save-json-file', async (_evt, defaultName: string, content: string) => {
  const res = await dialog.showSaveDialog({
    defaultPath: defaultName,
    filters: [{ name: 'JSON', extensions: ['json'] }]
  });
  if (!res.canceled && res.filePath) {
    fs.writeFileSync(res.filePath, content, 'utf-8');
    return true;
  }
  return false;
});

ipcMain.handle('open-json-file', async () => {
  const res = await dialog.showOpenDialog({
    properties: ['openFile'],
    filters: [{ name: 'JSON', extensions: ['json'] }]
  });
  if (!res.canceled && res.filePaths.length > 0) {
    return fs.readFileSync(res.filePaths[0], 'utf-8');
  }
  return null;
});

app.whenReady().then(async () => {
  try {
    await startBackendIfNeeded();
    createWindow();
  } catch (err: any) {
    dialog.showErrorBox('启动失败', err?.message || String(err));
    app.quit();
  }
});

app.on('before-quit', () => {
  if (backendProcess) {
    backendProcess.kill('SIGTERM');
    backendProcess = null;
  }
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});
