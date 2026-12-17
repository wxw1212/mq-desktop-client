<template>
  <div v-if="modalType" class="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
    <div class="w-full max-w-xl rounded-xl bg-slate-900 border border-slate-700/80 shadow-2xl overflow-hidden text-xs">
      <div class="px-5 py-3.5 border-b border-slate-800 flex items-center justify-between">
        <h3 class="text-sm font-semibold text-slate-100">{{ title }}</h3>
        <button @click="$emit('close')" class="text-slate-400 hover:text-slate-200"><X class="w-4 h-4" /></button>
      </div>

      <div class="p-5 space-y-3 max-h-[75vh] overflow-y-auto">
        <!-- 创建资源 -->
        <template v-if="modalType === 'create'">
          <div>
            <label class="block text-slate-400 mb-1">资源类型</label>
            <select v-model="createForm.resourceType" class="input-field">
              <option v-if="workbench.hasCapability('QUEUES')" value="QUEUE">Queue</option>
              <option v-if="workbench.hasCapability('TOPICS')" value="TOPIC">Topic</option>
              <option v-if="workbench.hasCapability('EXCHANGES')" value="EXCHANGE">Exchange</option>
              <option v-if="workbench.hasCapability('STREAMS')" value="STREAM">Redis Stream</option>
            </select>
          </div>
          <div>
            <label class="block text-slate-400 mb-1">名称 *</label>
            <input v-model="createForm.name" type="text" placeholder="如 order.events" class="input-field font-mono" />
          </div>
          <div v-if="createForm.resourceType === 'TOPIC'" class="grid grid-cols-2 gap-3">
            <div>
              <label class="block text-slate-400 mb-1">Partitions / Queues</label>
              <input v-model.number="createForm.partitions" type="number" min="1" class="input-field font-mono" />
            </div>
            <div>
              <label class="block text-slate-400 mb-1">Replication Factor</label>
              <input v-model.number="createForm.replicationFactor" type="number" min="1" class="input-field font-mono" />
            </div>
          </div>
          <div v-if="createForm.resourceType === 'EXCHANGE'" class="grid grid-cols-2 gap-3">
            <div>
              <label class="block text-slate-400 mb-1">Exchange 类型</label>
              <select v-model="createForm.exchangeType" class="input-field">
                <option value="topic">topic</option>
                <option value="direct">direct</option>
                <option value="fanout">fanout</option>
                <option value="headers">headers</option>
              </select>
            </div>
          </div>
          <div v-if="createForm.resourceType === 'STREAM'">
            <label class="block text-slate-400 mb-1">消费组名称 (可选，自动 MKSTREAM)</label>
            <input v-model="createForm.groupName" type="text" placeholder="如 group-1" class="input-field font-mono" />
          </div>
        </template>

        <!-- RabbitMQ 绑定管理 -->
        <template v-else-if="modalType === 'binding'">
          <div>
            <label class="block text-slate-400 mb-1">操作类型</label>
            <select v-model="bindingForm.action" class="input-field">
              <option value="BIND">绑定 (Bind)</option>
              <option value="UNBIND">解绑 (Unbind)</option>
            </select>
          </div>
          <div>
            <label class="block text-slate-400 mb-1">源 Exchange *</label>
            <input v-model="bindingForm.sourceExchange" type="text" class="input-field font-mono" />
          </div>
          <div>
            <label class="block text-slate-400 mb-1">目标 Queue *</label>
            <input v-model="bindingForm.targetQueue" type="text" class="input-field font-mono" />
          </div>
          <div>
            <label class="block text-slate-400 mb-1">Routing Key</label>
            <input v-model="bindingForm.routingKey" type="text" placeholder="如 order.#" class="input-field font-mono" />
          </div>
        </template>

        <!-- 重置位点 -->
        <template v-else-if="modalType === 'reset-offset'">
          <div>
            <label class="block text-slate-400 mb-1">Topic / Stream *</label>
            <input v-model="resetForm.topic" type="text" class="input-field font-mono" />
          </div>
          <div>
            <label class="block text-slate-400 mb-1">Consumer Group *</label>
            <input v-model="resetForm.consumerGroup" type="text" class="input-field font-mono" />
          </div>
          <div>
            <label class="block text-slate-400 mb-1">重置策略</label>
            <select v-model="resetForm.strategy" class="input-field">
              <option value="LATEST">最新位点 (Latest / $)</option>
              <option value="EARLIEST">最早位点 (Earliest / 0-0)</option>
              <option value="TIMESTAMP">按时间戳 (Timestamp ms)</option>
              <option value="OFFSET">指定 Offset</option>
            </select>
          </div>
          <div v-if="resetForm.strategy === 'TIMESTAMP'">
            <label class="block text-slate-400 mb-1">时间戳 (毫秒)</label>
            <input v-model.number="resetForm.timestampMs" type="number" class="input-field font-mono" />
          </div>
          <div v-if="resetForm.strategy === 'OFFSET'">
            <label class="block text-slate-400 mb-1">Offset 数值</label>
            <input v-model.number="resetForm.offset" type="number" class="input-field font-mono" />
          </div>
        </template>

        <!-- 死信队列 (DLQ) 查看与重发 -->
        <template v-else-if="modalType === 'dlq'">
          <div class="flex gap-2">
            <input
              v-model="dlqForm.dlqName"
              type="text"
              placeholder="DLQ 队列名 (如 ActiveMQ.DLQ / %DLQ%group)"
              class="input-field font-mono flex-1"
            />
            <button @click="loadDlq" class="px-3 py-1.5 rounded bg-indigo-600 text-white shrink-0">拉取死信</button>
          </div>
          <div>
            <label class="block text-slate-400 mb-1">重发目标 (Topic / Queue / Exchange)</label>
            <input v-model="dlqForm.targetDestination" type="text" placeholder="重发目标地址" class="input-field font-mono" />
          </div>
          <div class="space-y-1.5 max-h-60 overflow-y-auto border border-slate-800 rounded-lg p-2 bg-slate-950">
            <div v-if="!dlqMessages.length" class="text-center text-slate-500 py-6">暂无死信消息</div>
            <div
              v-for="(m, idx) in dlqMessages"
              :key="idx"
              class="p-2 rounded bg-slate-900 border border-slate-800 flex items-center justify-between gap-2"
            >
              <div class="min-w-0 flex-1">
                <div class="font-mono text-[10px] text-slate-400 truncate">{{ m.id }}</div>
                <div class="font-mono text-[11px] text-slate-200 truncate">{{ m.payload }}</div>
              </div>
              <button
                @click="resendDlq(m)"
                class="px-2.5 py-1 rounded bg-emerald-600/20 text-emerald-300 border border-emerald-500/40 shrink-0"
              >
                重发
              </button>
            </div>
          </div>
        </template>
      </div>

      <div class="px-5 py-3 border-t border-slate-800 flex justify-end gap-2 bg-slate-950/50">
        <button @click="$emit('close')" class="px-3.5 py-1.5 rounded text-slate-400 hover:text-slate-200">关闭</button>
        <button
          v-if="modalType !== 'dlq'"
          @click="submit"
          class="px-4 py-1.5 rounded bg-indigo-600 hover:bg-indigo-500 text-white font-medium"
        >
          确认执行
        </button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue';
import { X } from 'lucide-vue-next';
import { mqApi } from '@/api/client';
import { useWorkbenchStore } from '@/stores/workbench';
import type { MqMessage } from '@/types/mq';

const props = defineProps<{
  modalType: 'create' | 'binding' | 'reset-offset' | 'dlq' | null;
}>();

const emit = defineEmits<{
  (e: 'close'): void;
}>();

const workbench = useWorkbenchStore();
const tab = computed(() => workbench.activeTab);

const title = computed(() => {
  switch (props.modalType) {
    case 'create': return '创建 MQ 资源';
    case 'binding': return 'RabbitMQ 绑定管理';
    case 'reset-offset': return '重置消费位点';
    case 'dlq': return '死信队列 (DLQ) 管理与重发';
    default: return '';
  }
});

const createForm = reactive({
  resourceType: 'QUEUE',
  name: '',
  partitions: 4,
  replicationFactor: 1,
  exchangeType: 'topic',
  groupName: ''
});

const bindingForm = reactive({
  action: 'BIND',
  sourceExchange: '',
  targetQueue: '',
  routingKey: ''
});

const resetForm = reactive({
  topic: '',
  consumerGroup: '',
  strategy: 'LATEST',
  timestampMs: Date.now(),
  offset: 0
});

const dlqForm = reactive({
  dlqName: '',
  targetDestination: ''
});
const dlqMessages = ref<MqMessage[]>([]);

watch(
  () => props.modalType,
  (val) => {
    if (!val || !tab.value) return;
    const sel = tab.value.selectedResource;
    if (val === 'create') {
      createForm.resourceType = workbench.hasCapability('QUEUES') ? 'QUEUE' : (workbench.hasCapability('STREAMS') ? 'STREAM' : 'TOPIC');
    } else if (val === 'reset-offset') {
      resetForm.topic = sel?.name || '';
      resetForm.consumerGroup = tab.value.consumerGroups[0]?.groupId || '';
    } else if (val === 'dlq') {
      dlqForm.dlqName = sel?.name || (tab.value.session.type === 'ACTIVEMQ' ? 'ActiveMQ.DLQ' : '');
      dlqMessages.value = [];
    }
  }
);

async function loadDlq() {
  if (!tab.value) return;
  try {
    dlqMessages.value = await mqApi.listDlq(tab.value.session.sessionId, {
      dlqName: dlqForm.dlqName,
      limit: 50
    });
  } catch (err: any) {
    workbench.notify('error', err.message);
  }
}

async function resendDlq(m: MqMessage) {
  if (!tab.value || !dlqForm.targetDestination.trim()) {
    workbench.notify('error', '请先填写重发目标地址');
    return;
  }
  try {
    await mqApi.resendDlq(tab.value.session.sessionId, {
      sourceDlq: dlqForm.dlqName,
      targetDestination: dlqForm.targetDestination.trim(),
      messageId: m.id,
      payload: m.payload,
      headers: m.headers
    });
    workbench.notify('success', `消息 ${m.id} 已重发`);
  } catch (err: any) {
    workbench.notify('error', err.message);
  }
}

async function submit() {
  if (!tab.value) return;
  const sid = tab.value.session.sessionId;
  try {
    if (props.modalType === 'create') {
      await mqApi.createResource(sid, createForm);
      workbench.notify('success', `已创建 ${createForm.name}`);
      await workbench.refreshResources(sid);
    } else if (props.modalType === 'binding') {
      await mqApi.manageBinding(sid, bindingForm);
      workbench.notify('success', '绑定操作成功');
    } else if (props.modalType === 'reset-offset') {
      await mqApi.resetOffset(sid, resetForm);
      workbench.notify('success', '位点重置成功');
      await workbench.refreshResources(sid);
    }
    emit('close');
  } catch (err: any) {
    workbench.notify('error', err.message);
  }
}
</script>

<style scoped>
@reference "../style.css";
.input-field {
  @apply w-full px-2.5 py-1.5 rounded-md bg-slate-950 border border-slate-800 text-xs text-slate-100 placeholder-slate-500 focus:outline-none focus:border-indigo-500;
}
</style>
