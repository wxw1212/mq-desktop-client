import { defineStore } from 'pinia';
import { ref, computed } from 'vue';
import { mqApi } from '@/api/client';
import type { ConnectionConfig, MqType } from '@/types/mq';

export const useConnectionStore = defineStore('connections', () => {
  const items = ref<ConnectionConfig[]>([]);
  const loading = ref(false);
  const searchQuery = ref('');
  const filterType = ref<MqType | 'ALL'>('ALL');
  const filterEnv = ref<string>('ALL');

  const filteredItems = computed(() => {
    const q = searchQuery.value.trim().toLowerCase();
    return items.value.filter((c) => {
      if (filterType.value !== 'ALL' && c.type !== filterType.value) return false;
      if (filterEnv.value !== 'ALL' && c.env !== filterEnv.value) return false;
      if (q && !c.name.toLowerCase().includes(q) && !c.host.toLowerCase().includes(q)) return false;
      return true;
    });
  });

  const groupedConnections = computed(() => {
    const groups: Record<string, ConnectionConfig[]> = {};
    for (const c of filteredItems.value) {
      const g = c.groupName || '默认分组';
      if (!groups[g]) groups[g] = [];
      groups[g].push(c);
    }
    return groups;
  });

  async function fetchAll() {
    loading.value = true;
    try {
      items.value = await mqApi.listConnections();
    } finally {
      loading.value = false;
    }
  }

  async function save(cfg: ConnectionConfig) {
    if (cfg.id) {
      await mqApi.updateConnection(cfg.id, cfg);
    } else {
      await mqApi.createConnection(cfg);
    }
    await fetchAll();
  }

  async function remove(id: string) {
    await mqApi.deleteConnection(id);
    await fetchAll();
  }

  return {
    items,
    loading,
    searchQuery,
    filterType,
    filterEnv,
    filteredItems,
    groupedConnections,
    fetchAll,
    save,
    remove
  };
});
