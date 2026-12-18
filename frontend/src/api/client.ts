import type {
  ConnectionConfig,
  ConsumerGroupInfo,
  MqMessage,
  ResourceDetail,
  ResourceSummary,
  SessionInfo,
  TestConnectionResult
} from '@/types/mq';

declare global {
  interface Window {
    mqDesktop?: {
      getBackendConfig: () => Promise<{ baseUrl: string; authToken: string }>;
      saveJsonFile: (defaultName: string, content: string) => Promise<boolean>;
      openJsonFile: () => Promise<string | null>;
    };
  }
}

const WEB_TOKEN_KEY = 'mq-web-auth-token';

let cachedBaseUrl = import.meta.env.DEV ? 'http://127.0.0.1:18080' : window.location.origin;
let cachedToken = '';
let configLoaded = false;

export function isDesktopMode(): boolean {
  return !!window.mqDesktop;
}

export function setWebAuthToken(token: string) {
  cachedToken = token.trim();
  try {
    if (cachedToken) localStorage.setItem(WEB_TOKEN_KEY, cachedToken);
    else localStorage.removeItem(WEB_TOKEN_KEY);
  } catch {
    // ignore
  }
}

export function clearWebAuthToken() {
  setWebAuthToken('');
}

export async function initBackendConfig() {
  if (configLoaded) return;
  if (window.mqDesktop) {
    const cfg = await window.mqDesktop.getBackendConfig();
    cachedBaseUrl = cfg.baseUrl || cachedBaseUrl;
    cachedToken = cfg.authToken || '';
  } else {
    try {
      cachedToken = localStorage.getItem(WEB_TOKEN_KEY) || '';
    } catch {
      cachedToken = '';
    }
  }
  configLoaded = true;
}

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  await initBackendConfig();
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    ...(options.headers as Record<string, string> | undefined)
  };
  if (cachedToken) {
    headers['X-Auth-Token'] = cachedToken;
  }
  const res = await fetch(`${cachedBaseUrl}${path}`, {
    ...options,
    headers
  });
  if (!res.ok) {
    if (res.status === 401 && !window.mqDesktop) {
      window.dispatchEvent(new CustomEvent('mq-auth-required'));
    }
    let errMsg = `HTTP ${res.status}`;
    try {
      const body = await res.json();
      errMsg = body.message || body.detail || errMsg;
    } catch {
      // ignore
    }
    throw new Error(errMsg);
  }
  if (res.status === 204) return undefined as T;
  const text = await res.text();
  return text ? (JSON.parse(text) as T) : (undefined as T);
}

export const mqApi = {
  health: () => request<{ status: string; version?: string; authRequired?: boolean }>('/api/health'),
  listConnections: () => request<ConnectionConfig[]>('/api/connections'),
  createConnection: (cfg: ConnectionConfig) =>
    request<ConnectionConfig>('/api/connections', { method: 'POST', body: JSON.stringify(cfg) }),
  updateConnection: (id: string, cfg: ConnectionConfig) =>
    request<ConnectionConfig>(`/api/connections/${id}`, { method: 'PUT', body: JSON.stringify(cfg) }),
  deleteConnection: (id: string) =>
    request<void>(`/api/connections/${id}`, { method: 'DELETE' }),
  testConnection: (cfg: ConnectionConfig) =>
    request<TestConnectionResult>('/api/connections/test', { method: 'POST', body: JSON.stringify(cfg) }),
  exportConnections: (includeSecrets = false) =>
    request<ConnectionConfig[]>(`/api/connections/export?includeSecrets=${includeSecrets}`),
  importConnections: (configs: ConnectionConfig[]) =>
    request<ConnectionConfig[]>('/api/connections/import', { method: 'POST', body: JSON.stringify(configs) }),

  connect: (id: string) =>
    request<SessionInfo>(`/api/connections/${id}/connect`, { method: 'POST' }),
  disconnect: (sessionId: string) =>
    request<void>(`/api/sessions/${sessionId}/disconnect`, { method: 'POST' }),
  listSessions: () => request<SessionInfo[]>('/api/sessions'),

  listResources: (sessionId: string, type = '', keyword = '') =>
    request<ResourceSummary[]>(
      `/api/sessions/${sessionId}/resources?type=${encodeURIComponent(type)}&keyword=${encodeURIComponent(keyword)}`
    ),
  getResourceDetail: (sessionId: string, resourceType: string, name: string) =>
    request<ResourceDetail>(
      `/api/sessions/${sessionId}/resources/detail?resourceType=${encodeURIComponent(resourceType)}&name=${encodeURIComponent(name)}`
    ),
  listConsumerGroups: (sessionId: string, topic = '') =>
    request<ConsumerGroupInfo[]>(
      `/api/sessions/${sessionId}/consumer-groups?topic=${encodeURIComponent(topic)}`
    ),

  publishMessage: (sessionId: string, payload: Record<string, any>) =>
    request<{ messageId: string }>(`/api/sessions/${sessionId}/messages/publish`, {
      method: 'POST',
      body: JSON.stringify(payload)
    }),
  peekMessages: (sessionId: string, payload: Record<string, any>) =>
    request<MqMessage[]>(`/api/sessions/${sessionId}/messages/peek`, {
      method: 'POST',
      body: JSON.stringify(payload)
    }),
  searchMessages: (sessionId: string, payload: Record<string, any>) =>
    request<MqMessage[]>(`/api/sessions/${sessionId}/messages/search`, {
      method: 'POST',
      body: JSON.stringify(payload)
    }),

  createResource: (sessionId: string, payload: Record<string, any>) =>
    request<{ status: string }>(`/api/sessions/${sessionId}/ops/resources`, {
      method: 'POST',
      body: JSON.stringify(payload)
    }),
  deleteResource: (sessionId: string, resourceType: string, name: string) =>
    request<{ status: string }>(
      `/api/sessions/${sessionId}/ops/resources?resourceType=${encodeURIComponent(resourceType)}&name=${encodeURIComponent(name)}`,
      { method: 'DELETE' }
    ),
  purgeResource: (sessionId: string, resourceType: string, name: string) =>
    request<{ status: string }>(
      `/api/sessions/${sessionId}/ops/purge?resourceType=${encodeURIComponent(resourceType)}&name=${encodeURIComponent(name)}`,
      { method: 'POST' }
    ),
  manageBinding: (sessionId: string, payload: Record<string, any>) =>
    request<{ status: string }>(`/api/sessions/${sessionId}/ops/bindings`, {
      method: 'POST',
      body: JSON.stringify(payload)
    }),
  resetOffset: (sessionId: string, payload: Record<string, any>) =>
    request<{ status: string }>(`/api/sessions/${sessionId}/ops/reset-offset`, {
      method: 'POST',
      body: JSON.stringify(payload)
    }),
  listDlq: (sessionId: string, payload: Record<string, any>) =>
    request<MqMessage[]>(`/api/sessions/${sessionId}/ops/dlq/list`, {
      method: 'POST',
      body: JSON.stringify(payload)
    }),
  resendDlq: (sessionId: string, payload: Record<string, any>) =>
    request<{ status: string }>(`/api/sessions/${sessionId}/ops/dlq/resend`, {
      method: 'POST',
      body: JSON.stringify(payload)
    })
};

export class LiveConsumeSocket {
  private ws: WebSocket | null = null;

  async start(
    sessionId: string,
    consumeRequest: Record<string, any>,
    handlers: {
      onMessage: (msg: MqMessage) => void;
      onStatus: (status: string) => void;
      onError: (err: string) => void;
    }
  ) {
    await initBackendConfig();
    this.stop();
    const wsBase = cachedBaseUrl.replace(/^http/, 'ws');
    const tokenParam = cachedToken ? `?token=${encodeURIComponent(cachedToken)}` : '';
    this.ws = new WebSocket(`${wsBase}/ws/consume${tokenParam}`);

    this.ws.onopen = () => {
      this.ws?.send(
        JSON.stringify({
          action: 'start',
          sessionId,
          request: consumeRequest
        })
      );
    };
    this.ws.onmessage = (evt) => {
      try {
        const frame = JSON.parse(evt.data);
        if (frame.type === 'message') handlers.onMessage(frame.data);
        else if (frame.type === 'status') handlers.onStatus(frame.status);
        else if (frame.type === 'error') handlers.onError(frame.message);
      } catch {
        // ignore malformed frame
      }
    };
    this.ws.onerror = () => handlers.onError('WebSocket 连接失败');
    this.ws.onclose = () => handlers.onStatus('stopped');
  }

  stop() {
    if (this.ws) {
      try {
        if (this.ws.readyState === WebSocket.OPEN) {
          this.ws.send(JSON.stringify({ action: 'stop' }));
        }
        this.ws.close();
      } catch {
        // ignore
      }
      this.ws = null;
    }
  }
}
