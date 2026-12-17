import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import { mqApi } from '@/api/client';
import { useSettingsStore } from '@/stores/settings';
import type {
  Capability,
  ConsumerGroupInfo,
  MqMessage,
  ResourceDetail,
  ResourceSummary,
  SessionInfo
} from '@/types/mq';

export interface SessionTabState {
  session: SessionInfo;
  resources: ResourceSummary[];
  consumerGroups: ConsumerGroupInfo[];
  selectedResource: ResourceSummary | null;
  resourceDetail: ResourceDetail | null;
  messages: MqMessage[];
  selectedMessage: MqMessage | null;
  resourceFilter: string;
  resourceTypeFilter: string;
  loadingResources: boolean;
  loadingMessages: boolean;
  liveRunning: boolean;
}

export const useWorkbenchStore = defineStore('workbench', () => {
  const tabs = ref<SessionTabState[]>([]);
  const activeSessionId = ref<string | null>(null);
  const darkTheme = ref(true);
  const toastMessage = ref<{ type: 'success' | 'error' | 'info'; text: string } | null>(null);

  const activeTab = computed(() =>
    tabs.value.find((t) => t.session.sessionId === activeSessionId.value) || null
  );

  function notify(type: 'success' | 'error' | 'info', text: string) {
    toastMessage.value = { type, text };
    setTimeout(() => {
      if (toastMessage.value?.text === text) {
        toastMessage.value = null;
      }
    }, 3600);
  }

  function hasCapability(cap: Capability): boolean {
    return !!activeTab.value?.session.capabilities.includes(cap);
  }

  async function openConnection(connectionId: string) {
    const existing = tabs.value.find((t) => t.session.connectionId === connectionId);
    if (existing) {
      activeSessionId.value = existing.session.sessionId;
      return;
    }
    const session = await mqApi.connect(connectionId);
    const tabState: SessionTabState = {
      session,
      resources: [],
      consumerGroups: [],
      selectedResource: null,
      resourceDetail: null,
      messages: [],
      selectedMessage: null,
      resourceFilter: '',
      resourceTypeFilter: '',
      loadingResources: false,
      loadingMessages: false,
      liveRunning: false
    };
    tabs.value.push(tabState);
    activeSessionId.value = session.sessionId;
    await refreshResources(session.sessionId);
  }

  async function closeTab(sessionId: string) {
    try {
      await mqApi.disconnect(sessionId);
    } catch {
      // ignore
    }
    const idx = tabs.value.findIndex((t) => t.session.sessionId === sessionId);
    if (idx !== -1) {
      tabs.value.splice(idx, 1);
      if (activeSessionId.value === sessionId) {
        activeSessionId.value = tabs.value[Math.max(0, idx - 1)]?.session.sessionId || null;
      }
    }
  }

  async function refreshResources(sessionId?: string) {
    const id = sessionId || activeSessionId.value;
    const tab = tabs.value.find((t) => t.session.sessionId === id);
    if (!tab) return;
    tab.loadingResources = true;
    try {
      tab.resources = await mqApi.listResources(tab.session.sessionId, tab.resourceTypeFilter, tab.resourceFilter);
      if (tab.session.capabilities.includes('CONSUMER_GROUPS')) {
        try {
          tab.consumerGroups = await mqApi.listConsumerGroups(tab.session.sessionId);
        } catch {
          // optional
        }
      }
    } finally {
      tab.loadingResources = false;
    }
  }

  async function selectResource(res: ResourceSummary) {
    const tab = activeTab.value;
    if (!tab) return;
    tab.selectedResource = res;
    tab.selectedMessage = null;
    try {
      tab.resourceDetail = await mqApi.getResourceDetail(tab.session.sessionId, res.resourceType, res.name);
    } catch {
      tab.resourceDetail = null;
    }
    if (tab.session.capabilities.includes('PEEK_MESSAGES')) {
      const settings = useSettingsStore();
      await peekCurrent(settings.state.defaultPeekLimit);
    }
  }

  async function peekCurrent(limit = 50, startFrom = 'LATEST') {
    const tab = activeTab.value;
    if (!tab || !tab.selectedResource) return;
    tab.loadingMessages = true;
    try {
      tab.messages = await mqApi.peekMessages(tab.session.sessionId, {
        destination: tab.selectedResource.name,
        resourceType: tab.selectedResource.resourceType,
        limit,
        startFrom
      });
    } finally {
      tab.loadingMessages = false;
    }
  }

  function toggleTheme() {
    darkTheme.value = !darkTheme.value;
    document.documentElement.classList.toggle('dark', darkTheme.value);
  }

  return {
    tabs,
    activeSessionId,
    activeTab,
    darkTheme,
    toastMessage,
    notify,
    hasCapability,
    openConnection,
    closeTab,
    refreshResources,
    selectResource,
    peekCurrent,
    toggleTheme
  };
});
