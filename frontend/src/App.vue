<template>
  <div class="h-screen w-screen flex flex-col bg-slate-950 text-slate-100 overflow-hidden">
    <!-- 顶部栏与多会话 Tab -->
    <header class="h-11 shrink-0 border-b border-slate-800 bg-slate-900/90 px-3 flex items-center gap-3 select-none">
      <div class="flex items-center gap-2 shrink-0 pr-2 border-r border-slate-800">
        <div class="w-6 h-6 rounded-md bg-indigo-600 flex items-center justify-center text-white font-bold text-xs">
          MQ
        </div>
        <span class="text-xs font-semibold tracking-wide text-slate-200">MQ Desktop Client</span>
      </div>

      <!-- 会话 Tabs -->
      <div class="flex-1 flex items-center gap-1 overflow-x-auto">
        <div
          v-for="t in workbench.tabs"
          :key="t.session.sessionId"
          @click="workbench.activeSessionId = t.session.sessionId"
          class="group flex items-center gap-2 px-3 py-1 rounded-md text-xs cursor-pointer border transition shrink-0"
          :class="
            workbench.activeSessionId === t.session.sessionId
              ? 'bg-slate-800 border-indigo-500/50 text-slate-100'
              : 'bg-slate-950/60 border-slate-800 text-slate-400 hover:text-slate-200'
          "
        >
          <span class="w-2 h-2 rounded-full" :style="{ backgroundColor: MQ_META[t.session.type].accentColor }"></span>
          <span class="font-medium">{{ t.session.connectionName }}</span>
          <button
            @click.stop="workbench.closeTab(t.session.sessionId)"
            class="opacity-60 hover:opacity-100 hover:text-rose-400"
          >
            <X class="w-3 h-3" />
          </button>
        </div>
      </div>

      <!-- 导入导出与主题切换 -->
      <div class="flex items-center gap-1.5 shrink-0">
        <button
          @click="handleImport"
          title="导入连接配置 JSON"
          class="px-2 py-1 rounded hover:bg-slate-800 text-[11px] text-slate-400 hover:text-slate-200 flex items-center gap-1"
        >
          <Upload class="w-3.5 h-3.5" /> 导入
        </button>
        <button
          @click="handleExport"
          title="导出连接配置（已脱敏）"
          class="px-2 py-1 rounded hover:bg-slate-800 text-[11px] text-slate-400 hover:text-slate-200 flex items-center gap-1"
        >
          <Download class="w-3.5 h-3.5" /> 导出
        </button>
        <button
          @click="settings.toggleQuickTheme()"
          :title="settings.resolvedTheme === 'dark' ? '切换浅色主题' : '切换深色主题'"
          class="p-1.5 rounded hover:bg-slate-800 text-slate-400 hover:text-slate-200"
        >
          <Sun v-if="settings.resolvedTheme === 'dark'" class="w-3.5 h-3.5" />
          <Moon v-else class="w-3.5 h-3.5" />
        </button>
        <button
          @click="showSettingsModal = true"
          title="设置"
          class="px-2 py-1 rounded hover:bg-slate-800 text-[11px] text-slate-400 hover:text-slate-200 flex items-center gap-1"
        >
          <Settings class="w-3.5 h-3.5" /> 设置
        </button>
      </div>
    </header>

    <!-- 主三栏工作区 -->
    <div class="flex-1 flex min-h-0">
      <ConnectionSidebar @create="openCreateConn" @edit="openEditConn" />
      <ResourceExplorer
        v-if="workbench.activeTab"
        @open-create="opsModal = 'create'"
        @open-binding="opsModal = 'binding'"
        @open-dlq="opsModal = 'dlq'"
        @open-reset-offset="opsModal = 'reset-offset'"
      />
      <MessageWorkspace />
    </div>

    <!-- 弹窗 -->
    <ConnectionModal v-if="showConnModal" :initial="editingConn" @close="showConnModal = false" />
    <OpsModals :modal-type="opsModal" @close="opsModal = null" />
    <SettingsModal v-if="showSettingsModal" @close="showSettingsModal = false" />

    <!-- 全局 Toast -->
    <div
      v-if="workbench.toastMessage"
      class="fixed bottom-4 right-4 z-50 px-4 py-2.5 rounded-lg border shadow-xl text-xs font-medium"
      :class="{
        'bg-emerald-950/90 border-emerald-500/50 text-emerald-200': workbench.toastMessage.type === 'success',
        'bg-rose-950/90 border-rose-500/50 text-rose-200': workbench.toastMessage.type === 'error',
        'bg-slate-900/95 border-slate-700 text-slate-200': workbench.toastMessage.type === 'info'
      }"
    >
      {{ workbench.toastMessage.text }}
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { Download, Moon, Settings, Sun, Upload, X } from 'lucide-vue-next';
import { mqApi } from '@/api/client';
import { useConnectionStore } from '@/stores/connections';
import { useWorkbenchStore } from '@/stores/workbench';
import { useSettingsStore } from '@/stores/settings';
import { MQ_META, type ConnectionConfig } from '@/types/mq';
import ConnectionSidebar from '@/components/ConnectionSidebar.vue';
import ConnectionModal from '@/components/ConnectionModal.vue';
import ResourceExplorer from '@/components/ResourceExplorer.vue';
import MessageWorkspace from '@/components/MessageWorkspace.vue';
import OpsModals from '@/components/OpsModals.vue';
import SettingsModal from '@/components/SettingsModal.vue';

const connStore = useConnectionStore();
const workbench = useWorkbenchStore();
const settings = useSettingsStore();

const showConnModal = ref(false);
const showSettingsModal = ref(false);
const editingConn = ref<ConnectionConfig | null>(null);
const opsModal = ref<'create' | 'binding' | 'reset-offset' | 'dlq' | null>(null);

function openCreateConn() {
  editingConn.value = null;
  showConnModal.value = true;
}

function openEditConn(conn: ConnectionConfig) {
  editingConn.value = conn;
  showConnModal.value = true;
}

async function handleExport() {
  try {
    const data = await mqApi.exportConnections(false);
    const json = JSON.stringify(data, null, 2);
    if (window.mqDesktop) {
      await window.mqDesktop.saveJsonFile('mq-connections.json', json);
    } else {
      const blob = new Blob([json], { type: 'application/json' });
      const a = document.createElement('a');
      a.href = URL.createObjectURL(blob);
      a.download = 'mq-connections.json';
      a.click();
    }
    workbench.notify('success', '连接配置已导出（已脱敏）');
  } catch (err: any) {
    workbench.notify('error', err.message);
  }
}

async function handleImport() {
  try {
    let text: string | null = null;
    if (window.mqDesktop) {
      text = await window.mqDesktop.openJsonFile();
    } else {
      text = prompt('请粘贴连接配置 JSON 数组:');
    }
    if (!text) return;
    const parsed = JSON.parse(text);
    await mqApi.importConnections(parsed);
    await connStore.fetchAll();
    workbench.notify('success', '连接配置导入成功');
  } catch (err: any) {
    workbench.notify('error', `导入失败: ${err.message}`);
  }
}

onMounted(() => {
  settings.init();
  connStore.fetchAll().catch((err) => {
    workbench.notify('error', `无法连接后端引擎: ${err.message}`);
  });
});
</script>
