<template>
  <aside class="w-72 shrink-0 border-r border-slate-800 bg-slate-900/70 flex flex-col h-full select-none">
    <div class="p-3 border-b border-slate-800 space-y-2.5">
      <div class="flex items-center justify-between">
        <span class="text-xs font-semibold uppercase tracking-wider text-slate-400">连接列表</span>
        <button
          @click="$emit('create')"
          class="inline-flex items-center gap-1 px-2.5 py-1 rounded-md bg-indigo-600 hover:bg-indigo-500 text-white text-xs font-medium transition"
        >
          <Plus class="w-3.5 h-3.5" /> 新建连接
        </button>
      </div>

      <div class="relative">
        <Search class="w-3.5 h-3.5 text-slate-500 absolute left-2.5 top-2.5" />
        <input
          v-model="connStore.searchQuery"
          type="text"
          placeholder="搜索连接名或主机..."
          class="w-full pl-8 pr-3 py-1.5 rounded-md bg-slate-950 border border-slate-800 text-xs text-slate-200 placeholder-slate-500 focus:outline-none focus:border-indigo-500"
        />
      </div>

      <div class="flex gap-1.5">
        <select
          v-model="connStore.filterType"
          class="flex-1 px-2 py-1 rounded bg-slate-950 border border-slate-800 text-[11px] text-slate-300 focus:outline-none"
        >
          <option value="ALL">全部 MQ</option>
          <option v-for="meta in Object.values(MQ_META)" :key="meta.type" :value="meta.type">
            {{ meta.label }}
          </option>
        </select>
        <select
          v-model="connStore.filterEnv"
          class="w-20 px-2 py-1 rounded bg-slate-950 border border-slate-800 text-[11px] text-slate-300 focus:outline-none"
        >
          <option value="ALL">环境</option>
          <option value="dev">DEV</option>
          <option value="test">TEST</option>
          <option value="staging">STAGE</option>
          <option value="prod">PROD</option>
        </select>
      </div>
    </div>

    <div class="flex-1 overflow-y-auto p-2 space-y-3">
      <div v-if="connStore.loading" class="text-xs text-slate-500 text-center py-6">加载中...</div>
      <div v-else-if="Object.keys(connStore.groupedConnections).length === 0" class="text-xs text-slate-500 text-center py-10 px-4">
        暂无保存的连接，点击上方「新建连接」开始配置。
      </div>

      <div v-for="(list, group) in connStore.groupedConnections" :key="group" class="space-y-1">
        <button
          @click="toggleGroup(group)"
          class="w-full flex items-center gap-1.5 px-1.5 py-1 text-[11px] font-semibold text-slate-400 hover:text-slate-200"
        >
          <ChevronRight class="w-3.5 h-3.5 transition-transform" :class="{ 'rotate-90': !collapsed[group] }" />
          <Folder class="w-3.5 h-3.5 text-slate-500" />
          <span class="truncate">{{ group }}</span>
          <span class="ml-auto text-[10px] text-slate-600">{{ list.length }}</span>
        </button>

        <div v-show="!collapsed[group]" class="space-y-1 pl-2">
          <div
            v-for="conn in list"
            :key="conn.id"
            @dblclick="connectItem(conn)"
            class="group relative rounded-lg px-2.5 py-2 border transition cursor-pointer"
            :class="isConnected(conn.id) ? 'bg-indigo-950/35 border-indigo-500/40' : 'bg-slate-950/40 border-slate-800/80 hover:border-slate-700'"
          >
            <div class="flex items-center gap-2">
              <span
                class="px-1.5 py-0.5 rounded text-[10px] font-semibold border shrink-0"
                :class="MQ_META[conn.type].badgeClass"
              >
                {{ MQ_META[conn.type].shortLabel }}
              </span>
              <span class="text-xs font-medium text-slate-200 truncate flex-1">{{ conn.name }}</span>
              <span
                class="px-1.5 py-0.5 rounded text-[9px] uppercase font-bold shrink-0"
                :class="envBadge(conn.env)"
              >
                {{ conn.env }}
              </span>
            </div>

            <div class="mt-1 flex items-center justify-between text-[11px] text-slate-500">
              <span class="truncate font-mono">{{ conn.host }}{{ conn.port ? ':' + conn.port : '' }}</span>
              <div class="flex items-center gap-1 opacity-0 group-hover:opacity-100 transition-opacity">
                <button
                  @click.stop="connectItem(conn)"
                  :title="isConnected(conn.id) ? '切换到会话' : '连接'"
                  class="p-1 rounded hover:bg-slate-800 text-emerald-400"
                >
                  <PlugZap class="w-3.5 h-3.5" />
                </button>
                <button @click.stop="$emit('edit', conn)" title="编辑" class="p-1 rounded hover:bg-slate-800 text-slate-300">
                  <Pencil class="w-3 h-3" />
                </button>
                <button @click.stop="removeItem(conn)" title="删除" class="p-1 rounded hover:bg-slate-800 text-rose-400">
                  <Trash2 class="w-3 h-3" />
                </button>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  </aside>
</template>

<script setup lang="ts">
import { reactive } from 'vue';
import { Plus, Search, ChevronRight, Folder, PlugZap, Pencil, Trash2 } from 'lucide-vue-next';
import { useConnectionStore } from '@/stores/connections';
import { useWorkbenchStore } from '@/stores/workbench';
import { MQ_META, type ConnectionConfig } from '@/types/mq';

defineEmits<{
  (e: 'create'): void;
  (e: 'edit', conn: ConnectionConfig): void;
}>();

const connStore = useConnectionStore();
const workbench = useWorkbenchStore();
const collapsed = reactive<Record<string, boolean>>({});

function toggleGroup(group: string) {
  collapsed[group] = !collapsed[group];
}

function isConnected(id?: string) {
  return !!id && workbench.tabs.some((t) => t.session.connectionId === id);
}

function envBadge(env: string) {
  switch (env) {
    case 'prod':
      return 'bg-rose-500/20 text-rose-400 border border-rose-500/40';
    case 'staging':
      return 'bg-amber-500/20 text-amber-400';
    case 'test':
      return 'bg-sky-500/20 text-sky-400';
    default:
      return 'bg-slate-800 text-slate-400';
  }
}

async function connectItem(conn: ConnectionConfig) {
  if (!conn.id) return;
  try {
    await workbench.openConnection(conn.id);
    workbench.notify('success', `已连接到 ${conn.name}`);
  } catch (err: any) {
    workbench.notify('error', `连接失败: ${err.message}`);
  }
}

async function removeItem(conn: ConnectionConfig) {
  if (!conn.id) return;
  if (!confirm(`确定删除连接 "${conn.name}" 吗？`)) return;
  await connStore.remove(conn.id);
  workbench.notify('info', `已删除连接 ${conn.name}`);
}
</script>
