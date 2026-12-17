<template>
  <main class="flex-1 flex flex-col h-full min-w-0 bg-slate-950">
    <div v-if="!tab" class="flex-1 flex flex-col items-center justify-center text-slate-500 space-y-3">
      <Layers class="w-12 h-12 text-slate-700" />
      <p class="text-sm">双击左侧连接开始管理消息队列</p>
      <p class="text-xs text-slate-600">支持 RabbitMQ · RocketMQ · Kafka · ActiveMQ · Redis · MQTT</p>
    </div>

    <template v-else>
      <!-- 顶部工作区切换条 -->
      <div class="px-4 py-2.5 border-b border-slate-800 bg-slate-900/40 flex items-center justify-between gap-3">
        <div class="flex items-center gap-2 min-w-0">
          <span class="text-xs text-slate-400">当前目标:</span>
          <span class="text-xs font-mono font-semibold text-indigo-300 truncate">
            {{ destinationName || '(请在左侧选择或手动输入)' }}
          </span>
          <span
            v-if="tab.selectedResource"
            class="px-1.5 py-0.5 rounded text-[10px] bg-slate-800 text-slate-300"
          >
            {{ tab.selectedResource.resourceType }}
          </span>
        </div>

        <div class="flex items-center gap-1.5">
          <button
            @click="mode = 'browse'"
            class="px-3 py-1 rounded-md text-xs font-medium transition"
            :class="mode === 'browse' ? 'bg-indigo-600 text-white' : 'bg-slate-900 text-slate-400 hover:text-slate-200'"
          >
            消息浏览 / 实时消费
          </button>
          <button
            @click="mode = 'publish'"
            class="px-3 py-1 rounded-md text-xs font-medium transition"
            :class="mode === 'publish' ? 'bg-indigo-600 text-white' : 'bg-slate-900 text-slate-400 hover:text-slate-200'"
          >
            发送消息
          </button>
        </div>
      </div>

      <!-- 消息浏览与实时消费模式 -->
      <div v-if="mode === 'browse'" class="flex-1 flex min-h-0">
        <div class="flex-1 flex flex-col min-w-0">
          <!-- 工具栏与过滤条件 -->
          <div class="p-3 border-b border-slate-800/80 bg-slate-900/20 space-y-2">
            <div class="flex flex-wrap items-center gap-2">
              <input
                v-model="manualDestination"
                type="text"
                :placeholder="tab.session.type === 'MQTT' ? '订阅过滤 (如 sensor/#)' : '目标 Topic / Queue / Stream'"
                class="w-56 px-2.5 py-1.5 rounded-md bg-slate-900 border border-slate-800 text-xs font-mono text-slate-100 focus:outline-none focus:border-indigo-500"
              />

              <button
                v-if="workbench.hasCapability('PEEK_MESSAGES')"
                @click="handlePeek"
                :disabled="tab.loadingMessages"
                class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-md bg-slate-800 hover:bg-slate-700 text-xs text-slate-100 transition disabled:opacity-50"
              >
                <Eye class="w-3.5 h-3.5 text-sky-400" />
                {{ tab.loadingMessages ? '拉取中...' : '窥视最新 (Peek)' }}
              </button>

              <button
                v-if="workbench.hasCapability('LIVE_CONSUME')"
                @click="toggleLive"
                class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-md text-xs font-medium transition"
                :class="
                  tab.liveRunning
                    ? 'bg-rose-600/20 text-rose-300 border border-rose-500/40 hover:bg-rose-600/30'
                    : 'bg-emerald-600/20 text-emerald-300 border border-emerald-500/40 hover:bg-emerald-600/30'
                "
              >
                <Radio class="w-3.5 h-3.5" :class="{ 'animate-pulse': tab.liveRunning }" />
                {{ tab.liveRunning ? '停止实时监听' : '开始实时监听' }}
              </button>

              <button
                @click="tab.messages = []"
                class="ml-auto px-2.5 py-1.5 rounded-md text-xs text-slate-400 hover:text-slate-200 hover:bg-slate-800"
              >
                清屏
              </button>
            </div>

            <!-- 检索栏 -->
            <div v-if="workbench.hasCapability('SEARCH_MESSAGES')" class="flex flex-wrap items-center gap-2">
              <input
                v-model="searchKeyword"
                type="text"
                placeholder="关键词过滤 Payload / Header..."
                class="flex-1 min-w-[160px] px-2.5 py-1 rounded bg-slate-900 border border-slate-800 text-xs text-slate-200 focus:outline-none focus:border-indigo-500"
              />
              <input
                v-model="searchKey"
                type="text"
                placeholder="Key / Tag"
                class="w-32 px-2.5 py-1 rounded bg-slate-900 border border-slate-800 text-xs font-mono text-slate-200 focus:outline-none"
              />
              <input
                v-model="searchMsgId"
                type="text"
                placeholder="Message ID"
                class="w-40 px-2.5 py-1 rounded bg-slate-900 border border-slate-800 text-xs font-mono text-slate-200 focus:outline-none"
              />
              <button
                @click="handleSearch"
                class="px-3 py-1 rounded bg-indigo-600/80 hover:bg-indigo-600 text-xs text-white"
              >
                检索
              </button>
            </div>
          </div>

          <!-- 消息列表表格 -->
          <div class="flex-1 overflow-y-auto">
            <table class="w-full text-left border-collapse text-xs">
              <thead class="sticky top-0 bg-slate-900/95 border-b border-slate-800 text-[11px] text-slate-400">
                <tr>
                  <th class="py-2 px-3 w-44">时间</th>
                  <th class="py-2 px-3 w-36">ID / Offset</th>
                  <th class="py-2 px-3 w-28">Key / Tag / RK</th>
                  <th class="py-2 px-3">Payload 预览</th>
                </tr>
              </thead>
              <tbody class="divide-y divide-slate-800/60">
                <tr v-if="!tab.messages.length">
                  <td colspan="4" class="py-16 text-center text-slate-500">
                    暂无消息。点击「窥视最新」或「开始实时监听」获取消息。
                  </td>
                </tr>
                <tr
                  v-for="(msg, idx) in tab.messages"
                  :key="msg.id + '-' + idx"
                  @click="tab.selectedMessage = msg"
                  class="cursor-pointer transition"
                  :class="
                    tab.selectedMessage === msg
                      ? 'bg-indigo-950/40'
                      : 'hover:bg-slate-900/60'
                  "
                >
                  <td class="py-2 px-3 font-mono text-[11px] text-slate-400 whitespace-nowrap">
                    {{ formatTime(msg.timestamp) }}
                  </td>
                  <td class="py-2 px-3 font-mono text-[11px] text-slate-300 truncate max-w-[160px]">
                    {{ msg.offset !== undefined && msg.offset !== null ? `#${msg.offset}` : msg.id }}
                    <span v-if="msg.partition !== undefined && msg.partition !== null" class="text-slate-500">
                      (P{{ msg.partition }})
                    </span>
                  </td>
                  <td class="py-2 px-3 font-mono text-[11px] text-sky-300 truncate max-w-[120px]">
                    {{ msg.key || msg.tag || msg.routingKey || '-' }}
                  </td>
                  <td class="py-2 px-3 font-mono text-[11px] text-slate-200 truncate max-w-[420px]">
                    {{ msg.payload }}
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>

        <!-- 右侧消息详情抽屉 -->
        <aside
          v-if="tab.selectedMessage"
          class="w-96 shrink-0 border-l border-slate-800 bg-slate-900/50 flex flex-col h-full overflow-hidden"
        >
          <div class="px-4 py-2.5 border-b border-slate-800 flex items-center justify-between">
            <span class="text-xs font-semibold text-slate-200">消息详情</span>
            <div class="flex items-center gap-2">
              <button @click="copyPayload(tab.selectedMessage.payload)" class="text-[11px] text-indigo-400 hover:underline">
                复制 Payload
              </button>
              <button @click="tab.selectedMessage = null" class="text-slate-400 hover:text-slate-200">
                <X class="w-4 h-4" />
              </button>
            </div>
          </div>

          <div class="flex-1 overflow-y-auto p-4 space-y-4 text-xs">
            <div class="grid grid-cols-2 gap-2 bg-slate-950/70 p-2.5 rounded-lg border border-slate-800 text-[11px]">
              <div><span class="text-slate-500">ID:</span> <span class="font-mono text-slate-200 break-all">{{ tab.selectedMessage.id }}</span></div>
              <div><span class="text-slate-500">目标:</span> <span class="font-mono text-slate-200">{{ tab.selectedMessage.destination }}</span></div>
              <div v-if="tab.selectedMessage.partition !== undefined"><span class="text-slate-500">Partition:</span> {{ tab.selectedMessage.partition }}</div>
              <div v-if="tab.selectedMessage.offset !== undefined"><span class="text-slate-500">Offset:</span> {{ tab.selectedMessage.offset }}</div>
              <div v-if="tab.selectedMessage.key"><span class="text-slate-500">Key:</span> {{ tab.selectedMessage.key }}</div>
              <div v-if="tab.selectedMessage.tag"><span class="text-slate-500">Tag:</span> {{ tab.selectedMessage.tag }}</div>
              <div v-if="tab.selectedMessage.routingKey"><span class="text-slate-500">RoutingKey:</span> {{ tab.selectedMessage.routingKey }}</div>
            </div>

            <div>
              <div class="flex items-center justify-between mb-1.5">
                <span class="text-slate-400 font-medium">Payload ({{ tab.selectedMessage.payloadFormat }})</span>
                <button @click="prettySelected = !prettySelected" class="text-[11px] text-indigo-400 hover:underline">
                  {{ prettySelected ? '原始文本' : 'JSON 格式化' }}
                </button>
              </div>
              <CodeEditor :modelValue="formattedDetailPayload" :readonly="true" minHeight="180px" />
            </div>

            <div>
              <div class="text-slate-400 font-medium mb-1.5">Headers / Properties</div>
              <div v-if="!Object.keys(tab.selectedMessage.headers || {}).length" class="text-slate-500 text-[11px]">
                无自定义 Header
              </div>
              <div v-else class="rounded-lg border border-slate-800 bg-slate-950 divide-y divide-slate-800/80">
                <div
                  v-for="(val, k) in tab.selectedMessage.headers"
                  :key="k"
                  class="px-2.5 py-1.5 flex items-start justify-between gap-2 text-[11px]"
                >
                  <span class="font-mono text-slate-400">{{ k }}</span>
                  <span class="font-mono text-slate-200 break-all text-right">{{ val }}</span>
                </div>
              </div>
            </div>
          </div>
        </aside>
      </div>

      <!-- 发送消息模式 -->
      <div v-else class="flex-1 overflow-y-auto p-5">
        <div class="max-w-3xl space-y-4 text-xs">
          <div class="grid grid-cols-2 gap-3">
            <div>
              <label class="block text-slate-400 mb-1">目标资源 (Topic / Queue / Exchange / Stream)</label>
              <input v-model="pubForm.destination" type="text" class="input-field font-mono" />
            </div>
            <div v-if="tab.session.type === 'RABBITMQ'">
              <label class="block text-slate-400 mb-1">Routing Key</label>
              <input v-model="pubForm.routingKey" type="text" placeholder="如 order.created" class="input-field font-mono" />
            </div>
            <div v-else-if="tab.session.type === 'KAFKA'">
              <label class="block text-slate-400 mb-1">Message Key (可选)</label>
              <input v-model="pubForm.key" type="text" class="input-field font-mono" />
            </div>
            <div v-else-if="tab.session.type === 'ROCKETMQ'">
              <label class="block text-slate-400 mb-1">Tag / Keys (可选)</label>
              <div class="flex gap-2">
                <input v-model="pubForm.tag" type="text" placeholder="Tag" class="input-field font-mono" />
                <input v-model="pubForm.key" type="text" placeholder="Key" class="input-field font-mono" />
              </div>
            </div>
            <div v-else-if="tab.session.type === 'MQTT'">
              <label class="block text-slate-400 mb-1">QoS & Retain</label>
              <div class="flex items-center gap-3 pt-1">
                <select v-model.number="pubForm.qos" class="input-field w-24">
                  <option :value="0">QoS 0</option>
                  <option :value="1">QoS 1</option>
                  <option :value="2">QoS 2</option>
                </select>
                <label class="inline-flex items-center gap-1.5 text-slate-300">
                  <input v-model="pubForm.retained" type="checkbox" /> Retained
                </label>
              </div>
            </div>
          </div>

          <div v-if="tab.session.type === 'ROCKETMQ'" class="w-48">
            <label class="block text-slate-400 mb-1">延迟级别 (0 = 不延迟, 1~18)</label>
            <input v-model.number="pubForm.delayLevel" type="number" min="0" max="18" class="input-field font-mono" />
          </div>

          <div>
            <div class="flex items-center justify-between mb-1.5">
              <label class="text-slate-400 font-medium">消息体 (Payload)</label>
              <button @click="formatPublishJson" class="text-[11px] text-indigo-400 hover:underline">
                格式化 JSON
              </button>
            </div>
            <CodeEditor v-model="pubForm.payload" minHeight="200px" />
          </div>

          <div>
            <div class="flex items-center justify-between mb-1.5">
              <label class="text-slate-400 font-medium">自定义 Headers / Properties</label>
              <button @click="pubHeaders.push({ k: '', v: '' })" class="text-[11px] text-indigo-400 hover:underline">
                + 添加 Header
              </button>
            </div>
            <div class="space-y-1.5">
              <div v-for="(row, i) in pubHeaders" :key="i" class="flex gap-2">
                <input v-model="row.k" placeholder="Header Key" class="input-field font-mono" />
                <input v-model="row.v" placeholder="Header Value" class="input-field font-mono" />
                <button @click="pubHeaders.splice(i, 1)" class="px-2 text-rose-400 hover:text-rose-300">×</button>
              </div>
            </div>
          </div>

          <div class="pt-2">
            <button
              @click="handlePublish"
              :disabled="publishing"
              class="inline-flex items-center gap-2 px-5 py-2 rounded-md bg-indigo-600 hover:bg-indigo-500 text-white text-xs font-medium disabled:opacity-50"
            >
              <Send class="w-3.5 h-3.5" />
              {{ publishing ? '发送中...' : '立即发送消息' }}
            </button>
          </div>
        </div>
      </div>
    </template>
  </main>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue';
import { Eye, Layers, Radio, Send, X } from 'lucide-vue-next';
import { LiveConsumeSocket, mqApi } from '@/api/client';
import { useWorkbenchStore } from '@/stores/workbench';
import { useSettingsStore } from '@/stores/settings';
import CodeEditor from '@/components/CodeEditor.vue';

const workbench = useWorkbenchStore();
const settings = useSettingsStore();
const tab = computed(() => workbench.activeTab);
const mode = ref<'browse' | 'publish'>('browse');
const manualDestination = ref('');
const searchKeyword = ref('');
const searchKey = ref('');
const searchMsgId = ref('');
const prettySelected = ref(settings.state.autoPrettyJson);
const publishing = ref(false);

const liveSocket = new LiveConsumeSocket();

const pubForm = reactive({
  destination: '',
  routingKey: '',
  key: '',
  tag: '',
  delayLevel: 0,
  qos: 1,
  retained: false,
  payload: '{\n  "event": "test",\n  "timestamp": 1700000000\n}'
});
const pubHeaders = reactive<Array<{ k: string; v: string }>>([]);

const destinationName = computed(() => manualDestination.value || tab.value?.selectedResource?.name || '');

watch(
  () => tab.value?.selectedResource,
  (res) => {
    if (res) {
      manualDestination.value = res.name;
      pubForm.destination = res.name;
    }
  }
);

const formattedDetailPayload = computed(() => {
  const raw = tab.value?.selectedMessage?.payload || '';
  if (!prettySelected.value) return raw;
  try {
    return JSON.stringify(JSON.parse(raw), null, 2);
  } catch {
    return raw;
  }
});

function formatTime(ts: number) {
  if (!ts) return '-';
  return new Date(ts).toLocaleString('zh-CN', { hour12: false });
}

function formatPublishJson() {
  try {
    pubForm.payload = JSON.stringify(JSON.parse(pubForm.payload), null, 2);
  } catch {
    workbench.notify('error', '当前内容不是合法 JSON');
  }
}

async function handlePeek() {
  if (!tab.value || !destinationName.value) {
    workbench.notify('error', '请先选择或输入目标资源');
    return;
  }
  tab.value.loadingMessages = true;
  try {
    tab.value.messages = await mqApi.peekMessages(tab.value.session.sessionId, {
      destination: destinationName.value,
      resourceType: tab.value.selectedResource?.resourceType || 'QUEUE',
      limit: settings.state.defaultPeekLimit,
      startFrom: 'LATEST'
    });
  } catch (err: any) {
    workbench.notify('error', err.message);
  } finally {
    tab.value.loadingMessages = false;
  }
}

async function handleSearch() {
  if (!tab.value || !destinationName.value) return;
  tab.value.loadingMessages = true;
  try {
    tab.value.messages = await mqApi.searchMessages(tab.value.session.sessionId, {
      destination: destinationName.value,
      resourceType: tab.value.selectedResource?.resourceType,
      keyword: searchKeyword.value,
      key: searchKey.value,
      messageId: searchMsgId.value,
      limit: settings.state.defaultPeekLimit
    });
  } catch (err: any) {
    workbench.notify('error', err.message);
  } finally {
    tab.value.loadingMessages = false;
  }
}

async function toggleLive() {
  if (!tab.value) return;
  if (tab.value.liveRunning) {
    liveSocket.stop();
    tab.value.liveRunning = false;
    return;
  }
  const dest = destinationName.value || (tab.value.session.type === 'MQTT' ? '#' : '');
  if (!dest) {
    workbench.notify('error', '请先选择或输入要监听的 Topic / Queue');
    return;
  }
  tab.value.liveRunning = true;
  await liveSocket.start(
    tab.value.session.sessionId,
    {
      destination: dest,
      resourceType: tab.value.selectedResource?.resourceType || 'TOPIC',
      subscriptionFilter: dest,
      qos: 1
    },
    {
      onMessage: (msg) => {
        if (!tab.value) return;
        tab.value.messages.unshift(msg);
        if (tab.value.messages.length > settings.state.liveBufferSize) {
          tab.value.messages.length = settings.state.liveBufferSize;
        }
      },
      onStatus: (st) => {
        if (tab.value && st === 'stopped') tab.value.liveRunning = false;
      },
      onError: (err) => {
        workbench.notify('error', `实时监听异常: ${err}`);
        if (tab.value) tab.value.liveRunning = false;
      }
    }
  );
}

async function handlePublish() {
  if (!tab.value || !pubForm.destination.trim()) {
    workbench.notify('error', '请填写目标 Topic / Queue');
    return;
  }
  publishing.value = true;
  try {
    const headers: Record<string, string> = {};
    pubHeaders.forEach((h) => {
      if (h.k.trim()) headers[h.k.trim()] = h.v;
    });
    const res = await mqApi.publishMessage(tab.value.session.sessionId, {
      destination: pubForm.destination.trim(),
      resourceType: tab.value.selectedResource?.resourceType,
      routingKey: pubForm.routingKey,
      key: pubForm.key,
      tag: pubForm.tag,
      delayLevel: pubForm.delayLevel,
      qos: pubForm.qos,
      retained: pubForm.retained,
      payload: pubForm.payload,
      headers
    });
    workbench.notify('success', `消息发送成功 (ID: ${res.messageId})`);
  } catch (err: any) {
    workbench.notify('error', `发送失败: ${err.message}`);
  } finally {
    publishing.value = false;
  }
}

async function copyPayload(text: string) {
  await navigator.clipboard.writeText(text);
  workbench.notify('success', '已复制到剪贴板');
}

onBeforeUnmount(() => {
  liveSocket.stop();
});
</script>

<style scoped>
@reference "../style.css";
.input-field {
  @apply w-full px-2.5 py-1.5 rounded-md bg-slate-900 border border-slate-800 text-xs text-slate-100 placeholder-slate-500 focus:outline-none focus:border-indigo-500;
}
</style>
