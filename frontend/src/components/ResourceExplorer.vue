<template>
  <section class="w-80 shrink-0 border-r border-slate-800 bg-slate-900/40 flex flex-col h-full">
    <div class="p-3 border-b border-slate-800 space-y-2.5">
      <div class="flex items-center justify-between">
        <div class="flex items-center gap-1.5">
          <button
            @click="viewTab = 'resources'"
            class="px-2.5 py-1 rounded text-xs font-medium transition"
            :class="viewTab === 'resources' ? 'bg-indigo-600/25 text-indigo-300 border border-indigo-500/40' : 'text-slate-400 hover:text-slate-200'"
          >
            {{ resourceTabLabel }}
          </button>
          <button
            v-if="workbench.hasCapability('CONSUMER_GROUPS')"
            @click="viewTab = 'groups'"
            class="px-2.5 py-1 rounded text-xs font-medium transition"
            :class="viewTab === 'groups' ? 'bg-indigo-600/25 text-indigo-300 border border-indigo-500/40' : 'text-slate-400 hover:text-slate-200'"
          >
            消费组 ({{ tab?.consumerGroups.length || 0 }})
          </button>
        </div>

        <div class="flex items-center gap-1">
          <button
            v-if="workbench.hasCapability('CREATE_RESOURCE')"
            @click="$emit('open-create')"
            title="新建资源"
            class="p-1.5 rounded hover:bg-slate-800 text-indigo-400"
          >
            <Plus class="w-3.5 h-3.5" />
          </button>
          <button
            @click="workbench.refreshResources()"
            title="刷新"
            class="p-1.5 rounded hover:bg-slate-800 text-slate-400 hover:text-slate-200"
          >
            <RefreshCw class="w-3.5 h-3.5" :class="{ 'animate-spin': tab?.loadingResources }" />
          </button>
        </div>
      </div>

      <!-- 资源过滤 -->
      <div v-if="viewTab === 'resources'" class="flex gap-1.5">
        <div class="relative flex-1">
          <Search class="w-3.5 h-3.5 text-slate-500 absolute left-2.5 top-2" />
          <input
            v-if="tab"
            v-model="tab.resourceFilter"
            @keyup.enter="workbench.refreshResources()"
            type="text"
            placeholder="过滤名称..."
            class="w-full pl-8 pr-2 py-1 rounded bg-slate-950 border border-slate-800 text-xs text-slate-200 placeholder-slate-500 focus:outline-none focus:border-indigo-500"
          />
        </div>
        <select
          v-if="tab && typeOptions.length > 1"
          v-model="tab.resourceTypeFilter"
          @change="workbench.refreshResources()"
          class="px-2 py-1 rounded bg-slate-950 border border-slate-800 text-[11px] text-slate-300"
        >
          <option value="">全部</option>
          <option v-for="opt in typeOptions" :key="opt.value" :value="opt.value">{{ opt.label }}</option>
        </select>
      </div>

      <!-- 快捷运维按钮栏 -->
      <div class="flex flex-wrap gap-1.5">
        <button
          v-if="workbench.hasCapability('BINDINGS')"
          @click="$emit('open-binding')"
          class="px-2 py-1 rounded bg-slate-800/80 hover:bg-slate-800 text-[11px] text-slate-300 border border-slate-700/60"
        >
          绑定管理
        </button>
        <button
          v-if="workbench.hasCapability('DLQ_MANAGEMENT')"
          @click="$emit('open-dlq')"
          class="px-2 py-1 rounded bg-amber-950/40 hover:bg-amber-950/70 text-[11px] text-amber-300 border border-amber-500/30"
        >
          死信队列 (DLQ)
        </button>
        <button
          v-if="workbench.hasCapability('RESET_OFFSET')"
          @click="$emit('open-reset-offset')"
          class="px-2 py-1 rounded bg-slate-800/80 hover:bg-slate-800 text-[11px] text-slate-300 border border-slate-700/60"
        >
          重置位点
        </button>
      </div>
    </div>

    <!-- 资源列表 -->
    <div v-if="viewTab === 'resources'" class="flex-1 overflow-y-auto p-2 space-y-1">
      <div v-if="tab?.loadingResources" class="text-xs text-slate-500 text-center py-8">正在加载资源...</div>
      <div v-else-if="!tab?.resources.length" class="text-xs text-slate-500 text-center py-10 px-4">
        <template v-if="tab?.session.type === 'MQTT'">
          MQTT 暂未捕获到消息。请在右侧点击「开始实时订阅」监听 `#` 或指定 Topic。
        </template>
        <template v-else>未发现匹配的资源</template>
      </div>

      <div
        v-for="res in tab?.resources"
        :key="res.resourceType + ':' + res.name"
        @click="workbench.selectResource(res)"
        class="group rounded-lg px-2.5 py-2 border cursor-pointer transition"
        :class="
          tab?.selectedResource?.name === res.name && tab?.selectedResource?.resourceType === res.resourceType
            ? 'bg-indigo-950/40 border-indigo-500/50'
            : 'bg-slate-950/30 border-slate-800/70 hover:border-slate-700'
        "
      >
        <div class="flex items-center justify-between gap-2">
          <div class="flex items-center gap-1.5 min-w-0">
            <span class="px-1.5 py-0.5 rounded text-[9px] font-semibold bg-slate-800 text-slate-300 shrink-0">
              {{ res.resourceType }}
            </span>
            <span class="text-xs font-medium text-slate-200 truncate font-mono">{{ res.name }}</span>
          </div>
          <span
            class="px-1.5 py-0.5 rounded-full text-[10px] font-mono shrink-0"
            :class="res.messageCount > 0 ? 'bg-amber-500/15 text-amber-300' : 'bg-slate-800/70 text-slate-500'"
          >
            {{ res.messageCount }}
          </span>
        </div>

        <div class="mt-1 flex items-center justify-between text-[10px] text-slate-500">
          <span>
            <template v-if="res.partitionCount > 0">Partitions: {{ res.partitionCount }}</template>
            <template v-if="res.consumerCount > 0"> · Consumers: {{ res.consumerCount }}</template>
          </span>
          <div class="flex items-center gap-1 opacity-0 group-hover:opacity-100 transition-opacity">
            <button
              v-if="workbench.hasCapability('PURGE_RESOURCE') && res.resourceType !== 'EXCHANGE'"
              @click.stop="handlePurge(res)"
              title="清空消息"
              class="p-1 rounded hover:bg-slate-800 text-amber-400"
            >
              <Eraser class="w-3 h-3" />
            </button>
            <button
              v-if="workbench.hasCapability('DELETE_RESOURCE')"
              @click.stop="handleDelete(res)"
              title="删除资源"
              class="p-1 rounded hover:bg-slate-800 text-rose-400"
            >
              <Trash2 class="w-3 h-3" />
            </button>
          </div>
        </div>
      </div>
    </div>

    <!-- 消费组堆积监控列表 -->
    <div v-else class="flex-1 overflow-y-auto p-2 space-y-2">
      <div v-if="!tab?.consumerGroups.length" class="text-xs text-slate-500 text-center py-8">暂无消费组信息</div>
      <div
        v-for="cg in tab?.consumerGroups"
        :key="cg.groupId"
        class="rounded-lg p-2.5 bg-slate-950/50 border border-slate-800/80 space-y-1.5"
      >
        <div class="flex items-center justify-between gap-2">
          <span class="text-xs font-mono font-medium text-slate-200 truncate">{{ cg.groupId }}</span>
          <span
            class="px-1.5 py-0.5 rounded text-[10px] font-mono font-semibold"
            :class="cg.totalLag > 0 ? 'bg-rose-500/20 text-rose-300' : 'bg-emerald-500/15 text-emerald-400'"
          >
            Lag: {{ cg.totalLag }}
          </span>
        </div>
        <div class="flex items-center justify-between text-[10px] text-slate-500">
          <span>状态: {{ cg.state }}</span>
          <span>成员: {{ cg.memberCount }}</span>
        </div>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue';
import { Plus, RefreshCw, Search, Eraser, Trash2 } from 'lucide-vue-next';
import { mqApi } from '@/api/client';
import { useWorkbenchStore } from '@/stores/workbench';
import type { ResourceSummary } from '@/types/mq';

defineEmits<{
  (e: 'open-create'): void;
  (e: 'open-binding'): void;
  (e: 'open-dlq'): void;
  (e: 'open-reset-offset'): void;
}>();

const workbench = useWorkbenchStore();
const tab = computed(() => workbench.activeTab);
const viewTab = ref<'resources' | 'groups'>('resources');

const resourceTabLabel = computed(() => {
  const t = tab.value?.session.type;
  if (t === 'REDIS') return 'Streams / PubSub';
  if (t === 'MQTT') return 'Topic 树';
  if (t === 'RABBITMQ') return 'Queues / Exchanges';
  return 'Topics / Queues';
});

const typeOptions = computed(() => {
  const t = tab.value?.session.type;
  if (t === 'RABBITMQ') return [{ label: 'Queue', value: 'QUEUE' }, { label: 'Exchange', value: 'EXCHANGE' }];
  if (t === 'REDIS') return [{ label: 'Stream', value: 'STREAM' }, { label: 'PubSub', value: 'PUBSUB' }];
  if (t === 'ACTIVEMQ') return [{ label: 'Queue', value: 'QUEUE' }, { label: 'Topic', value: 'TOPIC' }];
  return [];
});

async function handlePurge(res: ResourceSummary) {
  if (!tab.value) return;
  if (!confirm(`确定清空 "${res.name}" 中的所有消息吗？`)) return;
  try {
    await mqApi.purgeResource(tab.value.session.sessionId, res.resourceType, res.name);
    workbench.notify('success', `已清空 ${res.name}`);
    await workbench.refreshResources();
  } catch (err: any) {
    workbench.notify('error', err.message);
  }
}

async function handleDelete(res: ResourceSummary) {
  if (!tab.value) return;
  if (!confirm(`确定永久删除资源 "${res.name}" 吗？`)) return;
  try {
    await mqApi.deleteResource(tab.value.session.sessionId, res.resourceType, res.name);
    workbench.notify('success', `已删除 ${res.name}`);
    await workbench.refreshResources();
  } catch (err: any) {
    workbench.notify('error', err.message);
  }
}
</script>
